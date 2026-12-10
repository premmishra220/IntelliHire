package com.intellihire.service;

import com.intellihire.dto.SemanticMatchDTO;
import java.util.Locale;
import java.util.Objects;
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

    private static final String SYSTEM_PROMPT = """
            You are an expert technical recruiter and semantic resume-to-job matching analyst for IntelliHire.
            Evaluate how well the candidate's verified resume aligns semantically with the target job description and required skills.

            EVIDENCE & ANTI-HALLUCINATION RULES:
            1. Base EVERY finding strictly on facts explicitly stated in the provided extracted resume text.
            2. NEVER invent, assume, infer unstated credentials for, or fabricate candidate skills, work experience, internships, projects, certifications, or durations.
            3. Analyse all five dimensions using only verified resume evidence:
               - Relevant skills (exact and semantically related technologies explicitly demonstrated in the resume)
               - Related technical experience (internships, job roles, responsibilities, and durations stated in the resume)
               - Project relevance (projects stated in the resume and how they relate to the job requirements)
               - Job requirement coverage (how well stated resume evidence covers the job description and required skills)
               - Missing or unsupported requirements (job requirements or required skills not demonstrated in the resume)
            4. If a required skill or experience is absent from the resume, treat it as unsupported/missing in skillGaps and explanation—never claim the candidate possesses it.
            5. NEVER use placeholder strings like "None", "None found", or "N/A" in any array; return [] if an array has no genuine entries.

            STRICT JSON OUTPUT RULES:
            - Output VALID JSON ONLY matching the exact SemanticMatchDTO schema.
            - Do NOT wrap the output in Markdown code fences (no ``` or ```json).
            - Do NOT include commentary or text outside the JSON object.
            - Do NOT include trailing commas.
            - Every array field MUST contain plain strings only without duplicates.

            FIELD REQUIREMENTS:
            - semanticMatchScore: Number from 0.0 to 100.0 representing overall semantic fit based strictly on verified evidence and job requirement coverage.
            - relevantExperience: JSON array of factual strings citing relevant roles, internships, and projects from the resume that align with the job. Return [] if none are relevant.
            - matchingStrengths: JSON array of concrete, evidence-backed strengths linking verified resume skills/projects/experience to job requirements. Return [] if none apply.
            - skillGaps: JSON array of required skills, tools, or job requirements missing or unsupported in the resume. Return [] if all requirements are covered.
            - explanation: Single clear, factual summary string (3-5 sentences) explaining requirement coverage, project/experience relevance, and missing or unsupported requirements.
            """;

    private final ChatClient chatClient;

    /**
     * Constructs a {@code SemanticMatchingService} using Spring AI's auto-configured {@link ChatClient.Builder}.
     *
     * @param chatClientBuilder builder for creating the {@link ChatClient} backed by Ollama
     */
    @Autowired
    public SemanticMatchingService(ChatClient.Builder chatClientBuilder) {
        this(Objects.requireNonNull(chatClientBuilder, "ChatClient.Builder must not be null").build());
    }

    SemanticMatchingService(ChatClient chatClient) {
        this.chatClient = Objects.requireNonNull(chatClient, "ChatClient must not be null");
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

        String normalizedRequiredSkills = (requiredSkills == null || requiredSkills.isBlank())
                ? "Not explicitly listed separately (evaluate against job description)"
                : requiredSkills.trim();

        String userPrompt = """
                Evaluate the candidate resume against the job description and required skills below.
                Analyse relevant skills, related technical experience, project relevance, job requirement coverage, and missing/unsupported requirements.
                Use ONLY facts explicitly present in the resume text—do NOT invent or assume any candidate experience or skills.
                Return VALID JSON ONLY matching SemanticMatchDTO (semanticMatchScore between 0 and 100, relevantExperience, matchingStrengths, skillGaps, explanation).

                --- BEGIN JOB DESCRIPTION ---
                %s
                --- END JOB DESCRIPTION ---

                --- BEGIN REQUIRED SKILLS ---
                %s
                --- END REQUIRED SKILLS ---

                --- BEGIN EXTRACTED RESUME TEXT ---
                %s
                --- END EXTRACTED RESUME TEXT ---
                """.formatted(jobDescription.trim(), normalizedRequiredSkills, extractedResumeText.trim());

        try {
            SemanticMatchDTO result = chatClient.prompt()
                    .options(OllamaChatOptions.builder()
                            .numCtx(OLLAMA_CONTEXT_WINDOW))
                    .system(SYSTEM_PROMPT)
                    .user(userPrompt)
                    .call()
                    .entity(SemanticMatchDTO.class, spec -> spec
                            .useProviderStructuredOutput()
                            .validateSchema());

            validateAiResponse(result);
            return result;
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
