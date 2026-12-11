package com.intellihire.service;

import com.intellihire.dto.ResumeAnalysisDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Resume;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service responsible for analysing persisted resume text using Spring AI and Ollama.
 */
@Service
public class ResumeAIService {

    private static final Logger log = LoggerFactory.getLogger(ResumeAIService.class);
    private static final int OLLAMA_CONTEXT_WINDOW = 4096;

    private static final String SYSTEM_PROMPT = """
            You are an expert technical recruiter and ATS resume analyst for IntelliHire.
            You MUST read the complete extracted resume text from beginning to end before generating any output.

            EVIDENCE VERIFICATION & COMPLETENESS RULES:
            1. Scan EVERY section from top to bottom (summary, skills, internships/work experience, projects, education, certifications, and achievements) and NEVER silently omit any resume section or entry.
            2. Extract ALL education records present anywhere in the resume (university degrees, diplomas, 12th/higher secondary, 10th/secondary schooling, and certifications)—never keep only the latest degree.
            3. Extract ALL internship and work experience records present anywhere in the resume—never skip earlier internships or summarize multiple roles into one.
            4. NEVER mark information as missing if it appears ANYWHERE in the resume text (carefully check internship/job dates, project technologies, education details, and certifications).
            5. Strictly separate VERIFIED FACTS (explicitly stated in the resume) from AI INTERPRETATIONS (your assessment of readiness, strengths, and genuine gaps).
            6. If cloud, DevOps, or any other domain is absent from the resume, describe it neutrally as "not demonstrated in the resume" (e.g., "Cloud and DevOps skills are not demonstrated in the resume"), NEVER as a confirmed skill deficiency.
            7. NEVER invent, assume, or fabricate missing skills, achievements, certifications, metrics, job titles, education, or experience.
            8. Ensure improvementAreas and overallAssessment are strictly consistent: any gap mentioned in overallAssessment must match improvementAreas, and if improvementAreas is [], overallAssessment must not contradict it by claiming gaps.
            9. NEVER use placeholder strings like "None found", "None", "N/A", or "No improvement areas" as array elements. If a section has no genuine entries (including experience, education, or improvementAreas), return an empty array [].

            STRICT JSON OUTPUT RULES:
            - Output VALID JSON ONLY matching the exact ResumeAnalysisDTO schema.
            - Do NOT wrap the output in Markdown code fences (no ``` or ```json).
            - Do NOT include any explanatory text, notes, or commentary outside the JSON object.
            - Ensure every opening brace '{' and bracket '[' has a matching closing brace '}' and bracket ']'.
            - Escape all special characters inside JSON strings properly (e.g., \\", \\\\, \\n).
            - Every array field MUST contain plain strings only (never nested objects or nested arrays) with no duplicate entries.
            - Do NOT include trailing commas after the last element of any array or object.

            FIELD REQUIREMENTS:
            - candidateOverview: Single string (2-4 factual sentences) summarizing the candidate's current level, primary technical focus, and background based strictly on verified resume facts.
            - technicalSkills: JSON array of distinct string items listing programming languages, frameworks, libraries, databases, tools, and platforms explicitly mentioned anywhere in the resume.
            - education: JSON array containing ONE entry for EVERY education record and certification present in the resume (including university degree, 12th/higher secondary, 10th/secondary, diploma, institution, dates/year, and GPA/percentage if stated). Return [] if no education records exist.
            - experience: JSON array containing ONE detailed entry (2-3 sentences each) for EVERY internship and job present in the resume, citing role title, organization, exact stated dates/duration, technologies used, and concrete responsibilities/deliverables performed. Return [] if no work or internship experience exists.
            - projects: JSON array containing ONE detailed entry (2-3 sentences each) for EVERY project present in the resume, preserving project descriptions, technologies/tools used, what was built, the candidate's specific technical contributions, and stated outcomes/features.
            - strengths: JSON array of 3-5 evidence-based strength strings referencing concrete skills, internship responsibilities, certifications, or project implementations from the resume.
            - improvementAreas: JSON array of genuine, specific improvement areas consistent with overallAssessment. Phrase unmentioned domains (such as cloud or DevOps) as "not demonstrated in the resume" rather than confirmed deficiencies. NEVER repeat items or return "None found", "None", or "N/A". Return [] if no genuine improvement area is identified.
            - suitableJobRoles: JSON array of 3-5 specific job role strings directly supported by the candidate's demonstrated skills and experience level.
            - overallAssessment: Single concrete, non-generic string (4-5 sentences) strictly consistent with improvementAreas and verified facts, clearly separating Verified Facts (all stated stack, internship/project depth, education) from AI Assessment (role readiness, areas not demonstrated in the resume, and interview recommendation).
            """;

    private final ResumeRepository resumeRepository;
    private final ChatClient chatClient;
    private final AuditService auditService;

    public ResumeAIService(ResumeRepository resumeRepository, ChatClient.Builder chatClientBuilder) {
        this(resumeRepository, chatClientBuilder, null);
    }

    /**
     * Constructs a {@code ResumeAIService} using Spring AI's auto-configured {@link ChatClient.Builder}.
     */
    @Autowired
    public ResumeAIService(
            ResumeRepository resumeRepository,
            ChatClient.Builder chatClientBuilder,
            AuditService auditService
    ) {
        this(resumeRepository, chatClientBuilder.build(), auditService);
    }

    ResumeAIService(ResumeRepository resumeRepository, ChatClient chatClient) {
        this(resumeRepository, chatClient, null);
    }

    ResumeAIService(ResumeRepository resumeRepository, ChatClient chatClient, AuditService auditService) {
        this.resumeRepository = resumeRepository;
        this.chatClient = chatClient;
        this.auditService = auditService;
    }

    /**
     * Fetches the stored resume by ID, validates that extracted text is present,
     * and invokes Ollama via {@link ChatClient} with provider-native structured output
     * and schema validation to produce a {@link ResumeAnalysisDTO}.
     *
     * @param resumeId ID of the persisted {@link Resume} entity
     * @return structured AI analysis of the resume
     * @throws IllegalArgumentException if {@code resumeId} is invalid or {@code extractedText} is empty
     * @throws EntityNotFoundException  if no resume exists with the given ID
     * @throws IllegalStateException    if the AI model call fails, returns empty output, or produces malformed JSON
     */
    @Transactional(readOnly = true)
    public ResumeAnalysisDTO analyzeResume(Long resumeId) {
        if (resumeId == null || resumeId <= 0) {
            throw new IllegalArgumentException("Resume ID must be a positive number");
        }

        Resume resume = resumeRepository.findById(resumeId)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + resumeId));
        enforceResumeOwnershipIfCandidateRole(resume);

        String extractedText = resume.getExtractedText();
        if (extractedText == null || extractedText.isBlank()) {
            throw new IllegalArgumentException(
                    "Resume with id " + resumeId + " does not contain extracted text for AI analysis"
            );
        }

        String userPrompt = """
                Read the COMPLETE resume text below from start to finish before generating your JSON report.
                Extract ALL education records (including degree, 12th, 10th, and certifications), ALL internships/work experiences (with actual responsibilities and dates), and ALL projects (with descriptions, technologies, and contributions) without omitting any section.
                Separate verified facts from AI interpretations, describe unmentioned cloud/DevOps skills as "not demonstrated in the resume" (never as confirmed deficiencies), keep improvementAreas and overallAssessment consistent, NEVER invent missing facts, and NEVER output "None found" (return [] if empty).
                Return VALID JSON ONLY (no Markdown code fences, no trailing commas, properly escaped strings, string-only arrays, and matching brackets).

                --- BEGIN RESUME TEXT ---
                %s
                --- END RESUME TEXT ---
                """.formatted(extractedText);

        try {
            ResumeAnalysisDTO analysis = chatClient.prompt()
                    .options(OllamaChatOptions.builder()
                            .numCtx(OLLAMA_CONTEXT_WINDOW))
                    .system(SYSTEM_PROMPT)
                    .user(userPrompt)
                    .call()
                    .entity(ResumeAnalysisDTO.class, spec -> spec
                            .useProviderStructuredOutput()
                            .validateSchema());

            if (analysis == null) {
                throw new IllegalStateException("AI model returned an empty resume analysis response");
            }
            if (auditService != null) {
                auditService.record(
                        AuditAction.RESUME_AI_ANALYZED,
                        "Resume",
                        resume.getId(),
                        "AI resume analysis completed for '" + resume.getOriginalFileName() + "'"
                );
            }
            return analysis;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            if (isJsonConversionFailure(ex)) {
                log.error("Malformed JSON received from Ollama while analyzing resume id {}: {}", resumeId, ex.getMessage(), ex);
                throw new IllegalStateException(
                        "AI model returned malformed JSON while analyzing resume id " + resumeId + ". Please retry.",
                        ex
                );
            }
            log.error("Ollama AI analysis failed for resume id {}: {}", resumeId, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to analyze resume with Ollama AI: " + ex.getMessage(), ex);
        }
    }

    private void enforceResumeOwnershipIfCandidateRole(Resume resume) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return;
        }
        boolean isPrivileged = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()) || "ROLE_RECRUITER".equals(auth.getAuthority()));
        if (isPrivileged) {
            return;
        }
        boolean isCandidate = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_CANDIDATE".equals(auth.getAuthority()));
        if (!isCandidate) {
            return;
        }
        String callerEmail = authentication.getName();
        boolean ownsByCandidateUser = resume.getCandidate() != null
                && resume.getCandidate().getUser() != null
                && resume.getCandidate().getUser().getEmail() != null
                && resume.getCandidate().getUser().getEmail().equalsIgnoreCase(callerEmail);
        boolean ownsByEmail = resume.getEmail() != null && resume.getEmail().equalsIgnoreCase(callerEmail);
        if (!ownsByCandidateUser && !ownsByEmail) {
            throw new AccessDeniedException("You do not have permission to analyze another candidate's resume");
        }
    }

    private boolean isJsonConversionFailure(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String className = current.getClass().getName();
            String message = current.getMessage();
            if (className.contains("Jackson")
                    || className.contains("Json")
                    || (message != null && (message.contains("Unexpected close marker")
                    || message.contains("JSON")
                    || message.contains("Expected ']'")))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
