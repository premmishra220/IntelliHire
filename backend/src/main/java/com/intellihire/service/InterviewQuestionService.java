package com.intellihire.service;

import com.intellihire.dto.AiGeneratedQuestionItemDTO;
import com.intellihire.dto.AiGeneratedQuestionsPayloadDTO;
import com.intellihire.dto.InterviewQuestionGenerateRequestDTO;
import com.intellihire.dto.InterviewQuestionItemDTO;
import com.intellihire.dto.InterviewQuestionSetResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ScopedQuestionGenerationRequestDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.InterviewGenerationSource;
import com.intellihire.entity.InterviewQuestion;
import com.intellihire.entity.InterviewQuestionSet;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.QuestionCategory;
import com.intellihire.entity.QuestionDifficulty;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.InterviewQuestionSetRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.ResumeRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service responsible for generating, validating, persisting, and securing AI-powered interview questions
 * using IntelliHire's existing Spring AI and Ollama (Llama 3.2) integration.
 */
@Service
public class InterviewQuestionService {

    public static final int DEFAULT_QUESTION_COUNT = 5;
    public static final int MIN_QUESTION_COUNT = 1;
    public static final int MAX_QUESTION_COUNT = 20;

    private static final Logger log = LoggerFactory.getLogger(InterviewQuestionService.class);
    private static final int OLLAMA_CONTEXT_WINDOW = 4096;
    private static final double GENERATION_TEMPERATURE = 0.2;

    private static final Set<String> PLACEHOLDER_VALUES = Set.of(
            "none",
            "none found",
            "n/a",
            "na",
            "not applicable",
            "nothing",
            "nil",
            "null"
    );

    private static final String SYSTEM_PROMPT = """
            You are an expert technical recruiter and structured interview designer for IntelliHire.
            Generate grounded, high-signal interview questions strictly from the provided candidate resume text and/or job description details.

            STRICT GROUNDING & ANTI-HALLUCINATION RULES:
            1. Base EVERY resume-specific question ONLY on actual skills, technologies, projects, work/internship experience, and education explicitly written in the provided resume text.
            2. Base EVERY job-specific question ONLY on the provided job title, job description, required skills, and experience requirements.
            3. NEVER invent, assume, or fabricate candidate companies, projects, skills, certifications, metrics, or work history not present in the provided input.
            4. Do NOT fabricate canned first-person candidate answers in expectedAnswerPoints; instead list objective technical concepts, architecture trade-offs, and key facts an interviewer should listen for.
            5. Every question must specify:
               - question: Clear, specific interview prompt directly tied to provided facts.
               - category: Exactly one of "Technical", "HR", "Project-Based", "Experience-Based", "Problem-Solving".
               - difficulty: Exactly one of "EASY", "MEDIUM", "HARD".
               - relatedSkill: Primary skill, technology, project topic, or competency tested.
               - rationale: Concise explanation of WHY this question was generated based on the provided resume/job inputs.
               - expectedAnswerPoints: Array of 2-4 factual evaluation bullets (plain strings, no placeholders like "N/A").
               - evaluationCriteria: Array of 2-3 objective rubric points assessors should verify (plain strings, no placeholders).
            6. Respect the requested question count and any requested difficulty or category constraints.

            STRICT JSON OUTPUT RULES:
            - Return VALID JSON ONLY matching {"questions": [...]}.
            - No Markdown code fences (no ``` or ```json).
            - No commentary outside the JSON object and no trailing commas.
            """;

    private final ChatClient chatClient;
    private final ResumeRepository resumeRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final RecruiterRepository recruiterRepository;
    private final UserRepository userRepository;
    private final InterviewQuestionSetRepository questionSetRepository;
    private final AuditService auditService;

    @Autowired
    public InterviewQuestionService(
            ChatClient.Builder chatClientBuilder,
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository,
            RecruiterRepository recruiterRepository,
            UserRepository userRepository,
            InterviewQuestionSetRepository questionSetRepository,
            AuditService auditService
    ) {
        this(
                Objects.requireNonNull(chatClientBuilder, "ChatClient.Builder must not be null").build(),
                resumeRepository,
                jobDescriptionRepository,
                recruiterRepository,
                userRepository,
                questionSetRepository,
                auditService
        );
    }

    InterviewQuestionService(
            ChatClient chatClient,
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository,
            RecruiterRepository recruiterRepository,
            UserRepository userRepository,
            InterviewQuestionSetRepository questionSetRepository,
            AuditService auditService
    ) {
        this.chatClient = Objects.requireNonNull(chatClient, "ChatClient must not be null");
        this.resumeRepository = Objects.requireNonNull(resumeRepository, "ResumeRepository must not be null");
        this.jobDescriptionRepository = Objects.requireNonNull(jobDescriptionRepository, "JobDescriptionRepository must not be null");
        this.recruiterRepository = Objects.requireNonNull(recruiterRepository, "RecruiterRepository must not be null");
        this.userRepository = Objects.requireNonNull(userRepository, "UserRepository must not be null");
        this.questionSetRepository = Objects.requireNonNull(questionSetRepository, "InterviewQuestionSetRepository must not be null");
        this.auditService = auditService;
    }

    /**
     * Generates interview questions from a stored resume, a job description, or both,
     * validates AI output, persists the history, and returns the structured set.
     */
    public InterviewQuestionSetResponseDTO generateQuestions(
            String authenticatedEmail,
            InterviewQuestionGenerateRequestDTO request
    ) {
        if (request == null) {
            throw new IllegalArgumentException("Question generation request must not be null");
        }
        return generateAndPersist(
                authenticatedEmail,
                request.getResumeId(),
                request.getJobId(),
                request.getQuestionCount(),
                request.getDifficulty(),
                request.getCategories()
        );
    }

    /**
     * Generates interview questions tailored strictly to a candidate's stored resume.
     */
    public InterviewQuestionSetResponseDTO generateResumeQuestions(
            String authenticatedEmail,
            Long resumeId,
            ScopedQuestionGenerationRequestDTO options
    ) {
        requirePositiveId(resumeId, "Resume ID");
        return generateAndPersist(
                authenticatedEmail,
                resumeId,
                null,
                options != null ? options.getQuestionCount() : null,
                options != null ? options.getDifficulty() : null,
                options != null ? options.getCategories() : null
        );
    }

    /**
     * Generates interview questions tailored strictly to a recruiter's job description.
     */
    public InterviewQuestionSetResponseDTO generateJobQuestions(
            String authenticatedEmail,
            Long jobId,
            ScopedQuestionGenerationRequestDTO options
    ) {
        requirePositiveId(jobId, "Job ID");
        return generateAndPersist(
                authenticatedEmail,
                null,
                jobId,
                options != null ? options.getQuestionCount() : null,
                options != null ? options.getDifficulty() : null,
                options != null ? options.getCategories() : null
        );
    }

    /**
     * Retrieves a persisted interview question set by ID after verifying caller role and ownership.
     */
    @Transactional(readOnly = true)
    public InterviewQuestionSetResponseDTO getQuestionSetById(String authenticatedEmail, Long id) {
        Long validId = requirePositiveId(id, "Interview question set ID");
        User caller = getAuthenticatedUser(authenticatedEmail);

        InterviewQuestionSet questionSet = questionSetRepository.findDetailedById(validId)
                .orElseThrow(() -> new EntityNotFoundException("Interview question set not found with id: " + validId));

        enforceSetReadAccess(caller, questionSet);
        return toResponseDTO(questionSet);
    }

    /**
     * Lists paginated persisted interview question sets scoped strictly to the caller's role and ownership.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<InterviewQuestionSetResponseDTO> getQuestionHistory(
            String authenticatedEmail,
            InterviewGenerationSource sourceType,
            Long resumeId,
            Long jobId,
            QuestionDifficulty difficulty,
            Pageable pageable
    ) {
        if (resumeId != null) {
            requirePositiveId(resumeId, "Resume ID");
        }
        if (jobId != null) {
            requirePositiveId(jobId, "Job ID");
        }

        User caller = getAuthenticatedUser(authenticatedEmail);
        Pageable effectivePageable = pageable != null
                ? pageable
                : PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<InterviewQuestionSet> page = switch (caller.getRole()) {
            case ADMIN -> questionSetRepository.searchAdminQuestionSets(
                    sourceType, resumeId, jobId, difficulty, effectivePageable
            );
            case RECRUITER -> {
                Recruiter recruiter = getRecruiterForUser(caller);
                if (jobId != null) {
                    JobDescription requestedJob = getJobOrThrow(jobId);
                    enforceRecruiterJobOwnership(recruiter, requestedJob);
                }
                yield questionSetRepository.searchRecruiterQuestionSets(
                        recruiter.getId(), sourceType, resumeId, jobId, difficulty, effectivePageable
                );
            }
            case CANDIDATE -> {
                if (jobId != null || (sourceType != null && sourceType != InterviewGenerationSource.RESUME)) {
                    throw new AccessDeniedException(
                            "Candidates can only access their own resume-based interview questions"
                    );
                }
                if (resumeId != null) {
                    Resume requestedResume = getResumeOrThrow(resumeId);
                    enforceCandidateResumeOwnership(caller, requestedResume);
                }
                yield questionSetRepository.searchCandidateQuestionSets(
                        caller.getId(), caller.getEmail(), resumeId, difficulty, effectivePageable
                );
            }
        };

        List<InterviewQuestionSetResponseDTO> content = page.getContent().stream()
                .map(this::toResponseDTO)
                .toList();

        return new PagedResponseDTO<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }

    private InterviewQuestionSetResponseDTO generateAndPersist(
            String authenticatedEmail,
            Long resumeId,
            Long jobId,
            Integer requestedCountRaw,
            QuestionDifficulty requestedDifficulty,
            List<QuestionCategory> requestedCategoriesRaw
    ) {
        if (resumeId == null && jobId == null) {
            throw new IllegalArgumentException("At least one of resumeId or jobId must be provided");
        }
        if (resumeId != null) {
            requirePositiveId(resumeId, "Resume ID");
        }
        if (jobId != null) {
            requirePositiveId(jobId, "Job ID");
        }

        int questionCount = resolveQuestionCount(requestedCountRaw);
        List<QuestionCategory> categories = normalizeCategories(requestedCategoriesRaw);
        User caller = getAuthenticatedUser(authenticatedEmail);

        Resume resume = resumeId != null ? getResumeOrThrow(resumeId) : null;
        JobDescription job = jobId != null ? getJobOrThrow(jobId) : null;

        enforceGenerationAccess(caller, resume, job);

        if (resume != null && (resume.getExtractedText() == null || resume.getExtractedText().isBlank())) {
            throw new IllegalArgumentException(
                    "Resume with id " + resume.getId() + " does not contain extracted text for interview question generation"
            );
        }
        if (job != null && isBlank(job.getJobDescription()) && isBlank(job.getRequiredSkills())) {
            throw new IllegalArgumentException(
                    "Job description with id " + job.getId() + " does not contain description or required skills for interview question generation"
            );
        }

        InterviewGenerationSource sourceType = resolveSourceType(resume, job);
        String userPrompt = buildUserPrompt(resume, job, questionCount, requestedDifficulty, categories);

        AiGeneratedQuestionsPayloadDTO rawPayload = invokeOllama(userPrompt);
        List<ValidatedQuestion> validatedQuestions = validateAndNormalizePayload(
                rawPayload,
                questionCount,
                requestedDifficulty,
                categories
        );

        String targetLabel = buildTargetLabel(resume, job, sourceType);
        InterviewQuestionSet questionSet = new InterviewQuestionSet(
                caller,
                sourceType,
                resume,
                job,
                requestedDifficulty,
                questionCount,
                validatedQuestions.size(),
                targetLabel
        );

        for (int i = 0; i < validatedQuestions.size(); i++) {
            ValidatedQuestion item = validatedQuestions.get(i);
            questionSet.addQuestion(new InterviewQuestion(
                    i + 1,
                    item.question(),
                    item.category(),
                    item.difficulty(),
                    item.relatedSkill(),
                    item.whyGenerated(),
                    item.expectedAnswerPoints(),
                    item.evaluationCriteria()
            ));
        }

        InterviewQuestionSet saved = questionSetRepository.save(questionSet);

        if (auditService != null) {
            auditService.recordWithFallbackEmail(
                    caller.getEmail(),
                    AuditAction.INTERVIEW_QUESTIONS_GENERATED,
                    "InterviewQuestionSet",
                    saved.getId(),
                    "Generated " + saved.getGeneratedCount() + " interview questions (" + sourceType + ")"
            );
        }

        return toResponseDTO(saved);
    }

    private AiGeneratedQuestionsPayloadDTO invokeOllama(String userPrompt) {
        try {
            AiGeneratedQuestionsPayloadDTO payload = chatClient.prompt()
                    .options(OllamaChatOptions.builder()
                            .numCtx(OLLAMA_CONTEXT_WINDOW)
                            .temperature(GENERATION_TEMPERATURE))
                    .system(SYSTEM_PROMPT)
                    .user(userPrompt)
                    .call()
                    .entity(AiGeneratedQuestionsPayloadDTO.class, spec -> spec
                            .useProviderStructuredOutput()
                            .validateSchema());

            if (payload == null) {
                throw new IllegalStateException("AI model returned an empty interview questions response");
            }
            return payload;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            if (isJsonConversionFailure(ex)) {
                log.error("Malformed JSON received from Ollama during interview question generation: {}", ex.getMessage(), ex);
                throw new IllegalStateException(
                        "AI model returned malformed JSON while generating interview questions. Please retry.",
                        ex
                );
            }
            log.error("Ollama interview question generation failed: {}", ex.getMessage(), ex);
            throw new IllegalStateException(
                    "Ollama AI service is unavailable or failed to generate interview questions: " + ex.getMessage(),
                    ex
            );
        }
    }

    private List<ValidatedQuestion> validateAndNormalizePayload(
            AiGeneratedQuestionsPayloadDTO payload,
            int requestedCount,
            QuestionDifficulty requestedDifficulty,
            List<QuestionCategory> requestedCategories
    ) {
        if (payload == null || payload.questions() == null || payload.questions().isEmpty()) {
            throw new IllegalStateException("AI model returned zero interview questions");
        }

        Set<QuestionCategory> allowedCategories = requestedCategories.isEmpty()
                ? Set.of(QuestionCategory.values())
                : new LinkedHashSet<>(requestedCategories);

        List<ValidatedQuestion> normalized = new ArrayList<>();
        Set<String> seenQuestions = new LinkedHashSet<>();

        for (AiGeneratedQuestionItemDTO item : payload.questions()) {
            if (item == null) {
                continue;
            }
            String questionText = trimToNull(item.question());
            String rationale = trimToNull(item.rationale());
            if (questionText == null || rationale == null || isPlaceholder(questionText) || isPlaceholder(rationale)) {
                continue;
            }

            QuestionCategory category = parseAiCategory(item.category());
            if (requestedCategories.size() == 1 && category != requestedCategories.get(0)) {
                throw new IllegalStateException(
                        "AI model returned category '" + category.getLabel()
                                + "' instead of requested category '" + requestedCategories.get(0).getLabel() + "'"
                );
            }
            if (!allowedCategories.contains(category)) {
                throw new IllegalStateException(
                        "AI model returned unrequested category '" + category.getLabel() + "'"
                );
            }

            QuestionDifficulty difficulty = parseAiDifficulty(item.difficulty());
            if (requestedDifficulty != null && difficulty != requestedDifficulty) {
                throw new IllegalStateException(
                        "AI model returned difficulty '" + difficulty
                                + "' instead of requested difficulty '" + requestedDifficulty + "'"
                );
            }

            List<String> expectedPoints = sanitizeBulletList(item.expectedAnswerPoints());
            List<String> criteria = sanitizeBulletList(item.evaluationCriteria());
            if (expectedPoints.isEmpty() || criteria.isEmpty()) {
                throw new IllegalStateException(
                        "AI model returned an interview question without factual expectedAnswerPoints or evaluationCriteria"
                );
            }

            String relatedSkill = trimToNull(item.relatedSkill());
            if (relatedSkill == null || isPlaceholder(relatedSkill)) {
                relatedSkill = category.getLabel();
            }

            String dedupKey = questionText.toLowerCase(Locale.ROOT);
            if (seenQuestions.add(dedupKey)) {
                normalized.add(new ValidatedQuestion(
                        questionText,
                        category,
                        difficulty,
                        truncate(relatedSkill, 150),
                        rationale,
                        expectedPoints,
                        criteria
                ));
            }
        }

        if (normalized.size() < requestedCount) {
            throw new IllegalStateException(
                    "AI model returned " + normalized.size()
                            + " valid unique interview questions, expected " + requestedCount
            );
        }

        return List.copyOf(normalized.subList(0, requestedCount));
    }

    private QuestionCategory parseAiCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("AI model returned an interview question with missing category");
        }
        try {
            return QuestionCategory.fromValue(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("AI model returned invalid question category: " + raw, ex);
        }
    }

    private QuestionDifficulty parseAiDifficulty(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("AI model returned an interview question with missing difficulty");
        }
        try {
            return QuestionDifficulty.fromValue(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("AI model returned invalid question difficulty: " + raw, ex);
        }
    }

    private String buildUserPrompt(
            Resume resume,
            JobDescription job,
            int questionCount,
            QuestionDifficulty difficulty,
            List<QuestionCategory> categories
    ) {
        String difficultyRule = difficulty != null
                ? "ALL questions MUST have difficulty exactly \"" + difficulty.name() + "\"."
                : "Vary difficulty appropriately across EASY, MEDIUM, and HARD based on candidate/job seniority.";

        String categoryRule = categories.isEmpty()
                ? "Cover an appropriate mix across: Technical, HR, Project-Based, Experience-Based, Problem-Solving."
                : "Select categories ONLY from: " + categories.stream()
                        .map(QuestionCategory::getLabel)
                        .collect(Collectors.joining(", ")) + ".";

        StringBuilder prompt = new StringBuilder();
        prompt.append("Generate EXACTLY ").append(questionCount).append(" grounded interview questions.\n");
        prompt.append(difficultyRule).append("\n");
        prompt.append(categoryRule).append("\n");
        prompt.append("Ground EVERY question strictly in the factual inputs below. Do NOT invent unstated skills, companies, projects, or education.\n\n");

        if (job != null) {
            prompt.append("--- BEGIN JOB DETAILS ---\n");
            prompt.append("Job Title: ").append(nullSafe(job.getJobTitle())).append("\n");
            if (!isBlank(job.getCompanyName())) {
                prompt.append("Company: ").append(job.getCompanyName().trim()).append("\n");
            }
            if (!isBlank(job.getExperienceRequired())) {
                prompt.append("Experience Required: ").append(job.getExperienceRequired().trim()).append("\n");
            }
            if (!isBlank(job.getRequiredSkills())) {
                prompt.append("Required Skills: ").append(job.getRequiredSkills().trim()).append("\n");
            }
            prompt.append("Job Description:\n").append(nullSafe(job.getJobDescription())).append("\n");
            prompt.append("--- END JOB DETAILS ---\n\n");
        }

        if (resume != null) {
            prompt.append("--- BEGIN CANDIDATE RESUME TEXT ---\n");
            prompt.append(resume.getExtractedText().trim()).append("\n");
            prompt.append("--- END CANDIDATE RESUME TEXT ---\n");
        }

        return prompt.toString();
    }

    private void enforceGenerationAccess(User caller, Resume resume, JobDescription job) {
        if (caller.getRole() == Role.ADMIN) {
            return;
        }
        if (caller.getRole() == Role.CANDIDATE) {
            if (job != null) {
                throw new AccessDeniedException(
                        "Candidates can only generate interview questions from their own resumes"
                );
            }
            enforceCandidateResumeOwnership(caller, resume);
            return;
        }
        if (caller.getRole() == Role.RECRUITER) {
            if (job == null) {
                throw new AccessDeniedException(
                        "Recruiters can only generate interview questions for their own job postings"
                );
            }
            Recruiter recruiter = getRecruiterForUser(caller);
            enforceRecruiterJobOwnership(recruiter, job);
            return;
        }
        throw new AccessDeniedException("Unsupported role for interview question generation");
    }

    private void enforceSetReadAccess(User caller, InterviewQuestionSet questionSet) {
        if (caller.getRole() == Role.ADMIN) {
            return;
        }
        if (caller.getRole() == Role.CANDIDATE) {
            if (questionSet.getSourceType() != InterviewGenerationSource.RESUME) {
                throw new AccessDeniedException(
                        "Candidates can only access their own resume-based interview questions"
                );
            }
            boolean createdByCaller = questionSet.getUser() != null
                    && questionSet.getUser().getId().equals(caller.getId());
            boolean ownsLinkedResume = questionSet.getResume() != null
                    && isResumeOwnedByCandidateUser(caller, questionSet.getResume());
            if (!createdByCaller && !ownsLinkedResume) {
                throw new AccessDeniedException(
                        "You do not have permission to access another candidate's interview questions"
                );
            }
            return;
        }
        if (caller.getRole() == Role.RECRUITER) {
            Recruiter recruiter = getRecruiterForUser(caller);
            JobDescription job = questionSet.getJobDescription();
            if (job == null || job.getRecruiter() == null || !job.getRecruiter().getId().equals(recruiter.getId())) {
                throw new AccessDeniedException(
                        "You do not have permission to access interview questions outside your own job postings"
                );
            }
            return;
        }
        throw new AccessDeniedException("Unsupported role for reading interview questions");
    }

    private void enforceCandidateResumeOwnership(User caller, Resume resume) {
        if (!isResumeOwnedByCandidateUser(caller, resume)) {
            throw new AccessDeniedException("You do not have permission to access another candidate's resume");
        }
    }

    private boolean isResumeOwnedByCandidateUser(User caller, Resume resume) {
        Candidate candidate = resume.getCandidate();
        boolean ownsByCandidateUser = candidate != null
                && candidate.getUser() != null
                && candidate.getUser().getId().equals(caller.getId());
        boolean ownsByResumeEmail = resume.getEmail() != null
                && caller.getEmail() != null
                && resume.getEmail().equalsIgnoreCase(caller.getEmail());
        return ownsByCandidateUser || ownsByResumeEmail;
    }

    private void enforceRecruiterJobOwnership(Recruiter recruiter, JobDescription job) {
        if (job.getRecruiter() == null || !job.getRecruiter().getId().equals(recruiter.getId())) {
            throw new AccessDeniedException("You do not have permission to access another recruiter's job");
        }
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        String normalized = trimToNull(authenticatedEmail);
        if (normalized == null) {
            throw new IllegalArgumentException("Authenticated user email must not be null or blank");
        }
        return userRepository.findByEmailIgnoreCase(normalized.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new EntityNotFoundException("User not found for email: " + normalized));
    }

    private Recruiter getRecruiterForUser(User caller) {
        return recruiterRepository.findByUserEmailIgnoreCase(caller.getEmail())
                .orElseThrow(() -> new EntityNotFoundException("Recruiter profile not found for user: " + caller.getEmail()));
    }

    private Resume getResumeOrThrow(Long resumeId) {
        return resumeRepository.findById(resumeId)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + resumeId));
    }

    private JobDescription getJobOrThrow(Long jobId) {
        return jobDescriptionRepository.findById(jobId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + jobId));
    }

    private int resolveQuestionCount(Integer rawCount) {
        if (rawCount == null) {
            return DEFAULT_QUESTION_COUNT;
        }
        if (rawCount < MIN_QUESTION_COUNT || rawCount > MAX_QUESTION_COUNT) {
            throw new IllegalArgumentException(
                    "Question count must be between " + MIN_QUESTION_COUNT + " and " + MAX_QUESTION_COUNT
            );
        }
        return rawCount;
    }

    private List<QuestionCategory> normalizeCategories(List<QuestionCategory> categories) {
        if (categories == null || categories.isEmpty()) {
            return List.of();
        }
        return List.copyOf(new LinkedHashSet<>(categories));
    }

    private InterviewGenerationSource resolveSourceType(Resume resume, JobDescription job) {
        if (resume != null && job != null) {
            return InterviewGenerationSource.RESUME_AND_JOB;
        }
        return resume != null ? InterviewGenerationSource.RESUME : InterviewGenerationSource.JOB;
    }

    private String buildTargetLabel(Resume resume, JobDescription job, InterviewGenerationSource sourceType) {
        if (job != null && !isBlank(job.getJobTitle())) {
            return truncate(job.getJobTitle().trim(), 150);
        }
        if (sourceType == InterviewGenerationSource.RESUME && resume != null) {
            return "Resume-Based Interview Prep";
        }
        return "Interview Preparation";
    }

    private InterviewQuestionSetResponseDTO toResponseDTO(InterviewQuestionSet entity) {
        List<InterviewQuestionItemDTO> items = entity.getQuestions().stream()
                .map(q -> new InterviewQuestionItemDTO(
                        q.getId(),
                        q.getQuestionOrder(),
                        q.getQuestionText(),
                        q.getCategory(),
                        q.getDifficulty(),
                        q.getRelatedSkill(),
                        q.getWhyGenerated(),
                        List.copyOf(q.getExpectedAnswerPoints()),
                        List.copyOf(q.getEvaluationCriteria())
                ))
                .toList();

        return new InterviewQuestionSetResponseDTO(
                entity.getId(),
                entity.getSourceType(),
                entity.getResume() != null ? entity.getResume().getId() : null,
                entity.getJobDescription() != null ? entity.getJobDescription().getId() : null,
                entity.getTargetRoleOrTitle(),
                entity.getDifficultyFilter(),
                entity.getRequestedCount(),
                entity.getGeneratedCount(),
                entity.getCreatedAt(),
                items
        );
    }

    private List<String> sanitizeBulletList(List<String> values) {
        if (values == null) {
            return List.of();
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (String raw : values) {
            String trimmed = trimToNull(raw);
            if (trimmed != null && !isPlaceholder(trimmed)) {
                unique.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
            }
        }
        return List.copyOf(unique.values());
    }

    private boolean isPlaceholder(String value) {
        String normalized = value.replaceAll("[.!]+$", "").trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() || PLACEHOLDER_VALUES.contains(normalized);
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

    private Long requirePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(label + " must be a positive number");
        }
        return id;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String nullSafe(String value) {
        return value == null ? "" : value.trim();
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }

    private record ValidatedQuestion(
            String question,
            QuestionCategory category,
            QuestionDifficulty difficulty,
            String relatedSkill,
            String whyGenerated,
            List<String> expectedAnswerPoints,
            List<String> evaluationCriteria
    ) {
    }
}
