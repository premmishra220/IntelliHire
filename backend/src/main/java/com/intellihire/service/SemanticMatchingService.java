package com.intellihire.service;

import com.intellihire.dto.SemanticMatchDTO;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Service responsible for AI-powered semantic resume-to-job matching using Spring AI and Ollama.
 * Kept separate from deterministic Java skill matching in {@link ResumeJobMatchingService}.
 */
@Service
public class SemanticMatchingService {

    private static final Logger log = LoggerFactory.getLogger(SemanticMatchingService.class);
    private static final int OLLAMA_CONTEXT_WINDOW = 4096;
    private static final double DETERMINISTIC_TEMPERATURE = 0.1;
    private static final String SKILL_BOUNDARY_CHAR_CLASS = "[a-z0-9_+#]";

    private static final List<String> NEGATION_MARKERS = List.of(
            "missing",
            "lack",
            "lacks",
            "lacking",
            "not demonstrated",
            "not mentioned",
            "not stated",
            "not present",
            "not found",
            "no experience",
            "no mention",
            "absent",
            "without",
            "gap",
            "gaps",
            "unavailable",
            "not covered"
    );

    private static final String SYSTEM_PROMPT = """
            You are an expert technical recruiter and semantic resume-to-job matching analyst for IntelliHire.
            Evaluate how well the candidate's verified resume aligns semantically with the target job description and required skills.

            EVIDENCE & ANTI-HALLUCINATION RULES:
            1. Base EVERY finding strictly on facts explicitly stated in the provided extracted resume text.
            2. NEVER invent, assume, infer unstated credentials for, or fabricate candidate skills, certifications, companies, job titles, internships, projects, or durations.
            3. NEVER include a missing required skill in the candidate's background, strengths, or certifications.
            4. Analyse all five dimensions using only verified resume evidence:
               - Relevant skills (exact and semantically related technologies explicitly demonstrated in the resume)
               - Related technical experience (internships, job roles, responsibilities, and durations stated in the resume)
               - Project relevance (projects stated in the resume and how they relate to the job requirements)
               - Job requirement coverage (which stated job requirements and required skills are supported by resume evidence)
               - Missing or unsupported requirements (ONLY required skills explicitly listed in the job posting that are absent from the resume)
            5. In skillGaps, list ONLY the exact missing required skill names from the provided required skills—do NOT introduce external tools or sub-technologies that were not requested.
            6. matchingStrengths and skillGaps must NEVER contradict each other.
            7. Ensure explanation is 100% consistent with semanticMatchScore, matchingStrengths, and skillGaps.
            8. NEVER use placeholder strings like "None", "None found", or "N/A" in any array; return [] if an array has no genuine entries.

            STRICT JSON OUTPUT RULES:
            - Output VALID JSON ONLY matching the exact SemanticMatchDTO schema.
            - Do NOT wrap the output in Markdown code fences (no ``` or ```json).
            - Do NOT include commentary or text outside the JSON object.
            - Do NOT include trailing commas.
            - Every array field MUST contain plain strings only without duplicates.

            FIELD REQUIREMENTS:
            - semanticMatchScore: Number from 0.0 to 100.0 representing overall semantic fit based strictly on verified evidence and job requirement coverage.
            - relevantExperience: JSON array of factual strings citing role title, organization, dates (if stated), and concrete relevant technical work or projects from the resume. Return [] if none are relevant.
            - matchingStrengths: JSON array of concrete, evidence-backed strengths linking verified resume skills/projects/experience to job requirements. Return [] if none apply.
            - skillGaps: JSON array of exact required skill names from the job posting that are missing from the resume. Return [] if all required skills are demonstrated.
            - explanation: Single clear, factual summary string (3-4 sentences) strictly consistent with semanticMatchScore, verified resume facts, and skillGaps.
            """;

    private final ChatClient chatClient;
    private final ResumeRepository resumeRepository;
    private final JobDescriptionRepository jobDescriptionRepository;

    /**
     * Constructs a {@code SemanticMatchingService} using Spring AI's auto-configured {@link ChatClient.Builder}
     * and JPA repositories for ID-based semantic matching.
     *
     * @param chatClientBuilder        builder for creating the {@link ChatClient} backed by Ollama
     * @param resumeRepository         repository used to fetch stored {@link Resume} entities
     * @param jobDescriptionRepository repository used to fetch stored {@link JobDescription} entities
     */
    @Autowired
    public SemanticMatchingService(
            ChatClient.Builder chatClientBuilder,
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository
    ) {
        this(
                Objects.requireNonNull(chatClientBuilder, "ChatClient.Builder must not be null").build(),
                resumeRepository,
                jobDescriptionRepository
        );
    }

    SemanticMatchingService(ChatClient chatClient) {
        this(chatClient, null, null);
    }

    SemanticMatchingService(
            ChatClient chatClient,
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository
    ) {
        this.chatClient = Objects.requireNonNull(chatClient, "ChatClient must not be null");
        this.resumeRepository = resumeRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
    }

    /**
     * Fetches a stored resume and job description by ID and evaluates semantic alignment
     * via the configured Ollama chat model.
     *
     * @param resumeId ID of the persisted {@link Resume}
     * @param jobId    ID of the persisted {@link JobDescription}
     * @return validated {@link SemanticMatchDTO} containing score, relevant experience, strengths, gaps, and explanation
     * @throws IllegalArgumentException if IDs are invalid, extracted resume text is empty, or job description text is blank
     * @throws EntityNotFoundException  if no resume or job description exists for the given IDs
     * @throws IllegalStateException    if Ollama fails, returns empty/invalid output, or produces malformed JSON
     */
    public SemanticMatchDTO evaluateSemanticMatch(Long resumeId, Long jobId) {
        if (resumeId == null || resumeId <= 0) {
            throw new IllegalArgumentException("Resume ID must be a positive number");
        }
        if (jobId == null || jobId <= 0) {
            throw new IllegalArgumentException("Job ID must be a positive number");
        }
        if (resumeRepository == null || jobDescriptionRepository == null) {
            throw new IllegalStateException("Repositories are not configured for ID-based semantic matching");
        }

        Resume resume = resumeRepository.findById(resumeId)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + resumeId));

        JobDescription jobDescription = jobDescriptionRepository.findById(jobId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + jobId));

        String extractedText = resume.getExtractedText();
        if (extractedText == null || extractedText.isBlank()) {
            throw new IllegalArgumentException(
                    "Resume with id " + resumeId + " does not contain extracted text for semantic matching"
            );
        }

        String descriptionText = jobDescription.getJobDescription();
        if (descriptionText == null || descriptionText.isBlank()) {
            throw new IllegalArgumentException(
                    "Job description with id " + jobId + " does not contain description text for semantic matching"
            );
        }

        return evaluateSemanticMatch(extractedText, descriptionText, jobDescription.getRequiredSkills());
    }

    /**
     * Evaluates semantic alignment between extracted resume text, a job description, and required skills
     * via the configured Ollama chat model.
     *
     * @param extractedResumeText full text extracted from the candidate's resume
     * @param jobDescription      target job description text
     * @param requiredSkills      target job required skills (optional if covered in job description)
     * @return validated {@link SemanticMatchDTO} containing score, relevant experience, strengths, gaps, and explanation
     * @throws IllegalArgumentException if {@code extractedResumeText} or {@code jobDescription} is {@code null} or blank
     * @throws IllegalStateException    if Ollama fails, returns empty/invalid output, or produces malformed JSON
     */
    public SemanticMatchDTO evaluateSemanticMatch(
            String extractedResumeText,
            String jobDescription,
            String requiredSkills
    ) {
        if (extractedResumeText == null || extractedResumeText.isBlank()) {
            throw new IllegalArgumentException("Extracted resume text must not be null or blank for semantic matching");
        }
        if (jobDescription == null || jobDescription.isBlank()) {
            throw new IllegalArgumentException("Job description must not be null or blank for semantic matching");
        }

        String normalizedResumeText = normalizeForComparison(extractedResumeText);
        List<String> parsedRequiredSkills = parseRequiredSkills(requiredSkills);
        List<String> verifiedPresentSkills = new ArrayList<>();
        List<String> verifiedMissingSkills = new ArrayList<>();
        for (String skill : parsedRequiredSkills) {
            if (containsCompleteSkill(normalizedResumeText, normalizeForComparison(skill))) {
                verifiedPresentSkills.add(skill);
            } else {
                verifiedMissingSkills.add(skill);
            }
        }

        String normalizedRequiredSkills = parsedRequiredSkills.isEmpty()
                ? "Not explicitly listed separately (evaluate against job description)"
                : String.join(", ", parsedRequiredSkills);

        String verifiedGroundTruth = parsedRequiredSkills.isEmpty()
                ? "No separate requiredSkills list provided; rely strictly on explicit evidence in the resume text."
                : """
                  Required skills explicitly found in resume text: %s
                  Required skills NOT found in resume text (only report these in skillGaps): %s
                  """.formatted(
                        verifiedPresentSkills.isEmpty() ? "None" : String.join(", ", verifiedPresentSkills),
                        verifiedMissingSkills.isEmpty() ? "None" : String.join(", ", verifiedMissingSkills)
                ).trim();

        String userPrompt = """
                Evaluate the candidate resume against the job description and required skills below.
                Analyse relevant skills, related technical experience, project relevance, job requirement coverage, and missing/unsupported requirements.
                Use ONLY facts explicitly present in the resume text—do NOT invent or assume any candidate experience, certifications, or skills.
                Return VALID JSON ONLY matching SemanticMatchDTO (semanticMatchScore between 0 and 100, relevantExperience, matchingStrengths, skillGaps, explanation).

                --- VERIFIED SKILL CHECK (GROUND TRUTH) ---
                %s
                --- END VERIFIED SKILL CHECK ---

                --- BEGIN JOB DESCRIPTION ---
                %s
                --- END JOB DESCRIPTION ---

                --- BEGIN REQUIRED SKILLS ---
                %s
                --- END REQUIRED SKILLS ---

                --- BEGIN EXTRACTED RESUME TEXT ---
                %s
                --- END EXTRACTED RESUME TEXT ---
                """.formatted(
                verifiedGroundTruth,
                jobDescription.trim(),
                normalizedRequiredSkills,
                extractedResumeText.trim()
        );

        try {
            SemanticMatchDTO rawResult = chatClient.prompt()
                    .options(OllamaChatOptions.builder()
                            .numCtx(OLLAMA_CONTEXT_WINDOW)
                            .temperature(DETERMINISTIC_TEMPERATURE))
                    .system(SYSTEM_PROMPT)
                    .user(userPrompt)
                    .call()
                    .entity(SemanticMatchDTO.class, spec -> spec
                            .useProviderStructuredOutput()
                            .validateSchema());

            validateAiResponse(rawResult);
            return reconcileWithGroundTruth(
                    rawResult,
                    normalizedResumeText,
                    parsedRequiredSkills,
                    verifiedPresentSkills,
                    verifiedMissingSkills
            );
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            if (isJsonConversionFailure(ex)) {
                log.error("Malformed JSON received from Ollama during semantic matching: {}", ex.getMessage(), ex);
                throw new IllegalStateException(
                        "AI model returned malformed JSON while evaluating semantic match. Please retry.",
                        ex
                );
            }
            log.error("Ollama semantic matching failed: {}", ex.getMessage(), ex);
            throw new IllegalStateException("Failed to evaluate semantic match with Ollama AI: " + ex.getMessage(), ex);
        }
    }

    private SemanticMatchDTO reconcileWithGroundTruth(
            SemanticMatchDTO rawResult,
            String normalizedResumeText,
            List<String> parsedRequiredSkills,
            List<String> verifiedPresentSkills,
            List<String> verifiedMissingSkills
    ) {
        List<String> reconciledSkillGaps = reconcileSkillGaps(
                rawResult.skillGaps(),
                normalizedResumeText,
                parsedRequiredSkills,
                verifiedMissingSkills
        );

        List<String> droppedHallucinatedGaps = findDroppedGaps(rawResult.skillGaps(), reconciledSkillGaps);

        List<String> unverifiedSkills = parsedRequiredSkills.isEmpty()
                ? reconciledSkillGaps
                : verifiedMissingSkills;

        List<String> reconciledStrengths = filterEntriesClaimingMissingSkills(
                rawResult.matchingStrengths(),
                unverifiedSkills,
                reconciledSkillGaps
        );
        List<String> reconciledExperience = filterEntriesClaimingMissingSkills(
                rawResult.relevantExperience(),
                unverifiedSkills,
                reconciledSkillGaps
        );

        double reconciledScore = reconcileScore(rawResult.semanticMatchScore(), reconciledSkillGaps);
        String reconciledExplanation = reconcileExplanation(
                rawResult.explanation(),
                reconciledScore,
                parsedRequiredSkills,
                verifiedPresentSkills,
                reconciledExperience,
                reconciledStrengths,
                reconciledSkillGaps,
                unverifiedSkills,
                droppedHallucinatedGaps
        );

        return new SemanticMatchDTO(
                reconciledScore,
                reconciledExperience,
                reconciledStrengths,
                reconciledSkillGaps,
                reconciledExplanation
        );
    }

    private List<String> reconcileSkillGaps(
            List<String> aiSkillGaps,
            String normalizedResumeText,
            List<String> parsedRequiredSkills,
            List<String> verifiedMissingSkills
    ) {
        if (!parsedRequiredSkills.isEmpty()) {
            return List.copyOf(verifiedMissingSkills);
        }
        List<String> filteredGaps = new ArrayList<>();
        for (String gap : aiSkillGaps) {
            String normalizedGap = normalizeForComparison(gap);
            if (!normalizedGap.isEmpty() && !containsCompleteSkill(normalizedResumeText, normalizedGap)) {
                filteredGaps.add(gap);
            }
        }
        return List.copyOf(filteredGaps);
    }

    private List<String> findDroppedGaps(List<String> originalGaps, List<String> reconciledGaps) {
        List<String> normalizedReconciled = reconciledGaps.stream()
                .map(this::normalizeForComparison)
                .toList();
        List<String> dropped = new ArrayList<>();
        for (String gap : originalGaps) {
            String normalizedGap = normalizeForComparison(gap);
            if (!normalizedGap.isEmpty() && !normalizedReconciled.contains(normalizedGap)) {
                dropped.add(gap);
            }
        }
        return dropped;
    }

    private List<String> filterEntriesClaimingMissingSkills(
            List<String> entries,
            List<String> unverifiedSkills,
            List<String> reconciledSkillGaps
    ) {
        if (entries.isEmpty()) {
            return entries;
        }
        List<String> filtered = new ArrayList<>();
        for (String entry : entries) {
            String normalizedEntry = normalizeForComparison(entry);
            boolean mentionsUnverifiedSkill = unverifiedSkills.stream()
                    .map(this::normalizeForComparison)
                    .anyMatch(skill -> containsCompleteSkill(normalizedEntry, skill));
            boolean contradictsGap = reconciledSkillGaps.stream()
                    .map(this::normalizeForComparison)
                    .anyMatch(gap -> containsCompleteSkill(normalizedEntry, gap));
            if (!mentionsUnverifiedSkill && !contradictsGap) {
                filtered.add(entry);
            }
        }
        return List.copyOf(filtered);
    }

    private double reconcileScore(double aiScore, List<String> reconciledSkillGaps) {
        if (!reconciledSkillGaps.isEmpty() && aiScore >= 100.0) {
            return 95.0;
        }
        return aiScore;
    }

    private String reconcileExplanation(
            String aiExplanation,
            double score,
            List<String> parsedRequiredSkills,
            List<String> verifiedPresentSkills,
            List<String> relevantExperience,
            List<String> matchingStrengths,
            List<String> skillGaps,
            List<String> unverifiedSkills,
            List<String> droppedHallucinatedGaps
    ) {
        if (!hasContradictionOrHallucination(
                aiExplanation,
                score,
                parsedRequiredSkills,
                skillGaps,
                unverifiedSkills,
                droppedHallucinatedGaps
        )) {
            return aiExplanation;
        }

        StringBuilder rebuilt = new StringBuilder();
        rebuilt.append(String.format(Locale.ROOT, "Semantic match score is %.2f%%.", score));

        if (!verifiedPresentSkills.isEmpty()) {
            rebuilt.append(" Verified resume evidence demonstrates ")
                    .append(String.join(", ", verifiedPresentSkills))
                    .append(".");
        } else if (!matchingStrengths.isEmpty() || !relevantExperience.isEmpty()) {
            rebuilt.append(" Verified resume experience and projects show partial alignment with the role.");
        }

        if (!matchingStrengths.isEmpty()) {
            rebuilt.append(" Key strengths include ")
                    .append(matchingStrengths.get(0).replaceAll("\\.+$", ""))
                    .append(".");
        }

        if (skillGaps.isEmpty()) {
            rebuilt.append(" All listed required skills are demonstrated in the resume.");
        } else {
            rebuilt.append(" Missing required ")
                    .append(skillGaps.size() == 1 ? "skill not demonstrated in the resume: " : "skills not demonstrated in the resume: ")
                    .append(String.join(", ", skillGaps))
                    .append(".");
        }

        return rebuilt.toString();
    }

    private boolean hasContradictionOrHallucination(
            String explanation,
            double score,
            List<String> parsedRequiredSkills,
            List<String> skillGaps,
            List<String> unverifiedSkills,
            List<String> droppedHallucinatedGaps
    ) {
        String normalizedExplanation = normalizeForComparison(explanation);

        for (String droppedGap : droppedHallucinatedGaps) {
            String normalizedGap = normalizeForComparison(droppedGap);
            if (!normalizedGap.isEmpty()
                    && containsCompleteSkill(normalizedExplanation, normalizedGap)
                    && !containsCompleteSkillList(skillGaps, normalizedGap)) {
                return true;
            }
        }

        if (!skillGaps.isEmpty()
                && (normalizedExplanation.contains("no skill gaps")
                || normalizedExplanation.contains("all required skills are met")
                || normalizedExplanation.contains("all requirements are covered"))) {
            return true;
        }

        if (skillGaps.isEmpty()
                && (normalizedExplanation.contains("missing required")
                || normalizedExplanation.contains("lacks required"))) {
            return true;
        }

        if (score < 40.0
                && (normalizedExplanation.contains("strong fit")
                || normalizedExplanation.contains("strong match")
                || normalizedExplanation.contains("excellent fit"))) {
            return true;
        }

        if (score >= 75.0
                && (normalizedExplanation.contains("poor fit")
                || normalizedExplanation.contains("weak match")
                || normalizedExplanation.contains("not suitable"))) {
            return true;
        }

        String[] sentences = explanation.split("(?<=[.!?])\\s+");
        for (String missingSkill : unverifiedSkills) {
            String normalizedMissing = normalizeForComparison(missingSkill);
            if (normalizedMissing.isEmpty()) {
                continue;
            }
            for (String sentence : sentences) {
                String normalizedSentence = normalizeForComparison(sentence);
                if (!containsCompleteSkill(normalizedSentence, normalizedMissing)) {
                    continue;
                }
                boolean hasNegation = NEGATION_MARKERS.stream().anyMatch(normalizedSentence::contains);
                boolean claimsCertificationOrBackground = normalizedSentence.contains("certification")
                        || normalizedSentence.contains("certified")
                        || normalizedSentence.contains("strong background")
                        || normalizedSentence.contains("expertise in")
                        || normalizedSentence.contains("proficient in");
                if (!hasNegation || claimsCertificationOrBackground) {
                    return true;
                }
            }
        }

        if (!parsedRequiredSkills.isEmpty() && !skillGaps.isEmpty()) {
            boolean mentionsAnyGap = skillGaps.stream()
                    .map(this::normalizeForComparison)
                    .anyMatch(gap -> containsCompleteSkill(normalizedExplanation, gap));
            if (!mentionsAnyGap) {
                return true;
            }
        }

        return false;
    }

    private boolean containsCompleteSkillList(List<String> skills, String normalizedTarget) {
        return skills.stream()
                .map(this::normalizeForComparison)
                .anyMatch(skill -> skill.equals(normalizedTarget));
    }

    private List<String> parseRequiredSkills(String requiredSkills) {
        if (requiredSkills == null || requiredSkills.isBlank()) {
            return List.of();
        }
        Map<String, String> uniqueSkills = new LinkedHashMap<>();
        String[] tokens = requiredSkills.split("[,;\\r\\n]+");
        for (String token : tokens) {
            String readable = token.trim().replaceAll("\\s+", " ");
            if (!readable.isEmpty()) {
                uniqueSkills.putIfAbsent(readable.toLowerCase(Locale.ROOT), readable);
            }
        }
        return List.copyOf(uniqueSkills.values());
    }

    private String normalizeForComparison(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private boolean containsCompleteSkill(String normalizedText, String normalizedSkill) {
        if (normalizedText.isEmpty() || normalizedSkill.isEmpty()) {
            return false;
        }
        String regex = "(?<!" + SKILL_BOUNDARY_CHAR_CLASS + ")"
                + Pattern.quote(normalizedSkill)
                + "(?!" + SKILL_BOUNDARY_CHAR_CLASS + ")";
        return Pattern.compile(regex).matcher(normalizedText).find();
    }

    private void validateAiResponse(SemanticMatchDTO result) {
        if (result == null) {
            throw new IllegalStateException("AI model returned an empty semantic matching response");
        }
        Double score = result.semanticMatchScore();
        if (score == null || Double.isNaN(score) || Double.isInfinite(score) || score < 0.0 || score > 100.0) {
            throw new IllegalStateException(
                    "AI model returned an invalid semanticMatchScore (expected 0 to 100): " + score
            );
        }
        if (result.explanation() == null || result.explanation().isBlank()) {
            throw new IllegalStateException("AI model returned an empty semantic matching explanation");
        }
    }

    private boolean isJsonConversionFailure(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String className = current.getClass().getName().toLowerCase(Locale.ROOT);
            String message = current.getMessage() == null ? "" : current.getMessage().toLowerCase(Locale.ROOT);
            if (className.contains("jackson")
                    || className.contains("json")
                    || message.contains("close marker")
                    || message.contains("unexpected end-of-input")
                    || message.contains("json")
                    || message.contains("expected ']'")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
