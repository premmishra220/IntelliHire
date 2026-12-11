package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.dto.AiGeneratedQuestionItemDTO;
import com.intellihire.dto.AiGeneratedQuestionsPayloadDTO;
import com.intellihire.dto.InterviewQuestionGenerateRequestDTO;
import com.intellihire.dto.InterviewQuestionSetResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ScopedQuestionGenerationRequestDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.InterviewGenerationSource;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClient.Builder;
import org.springframework.ai.chat.client.ChatClient.CallResponseSpec;
import org.springframework.ai.chat.client.ChatClient.ChatClientRequestSpec;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.client.ResourceAccessException;

class InterviewQuestionServiceTest {

    private ChatClient chatClient;
    private ChatClientRequestSpec requestSpec;
    private CallResponseSpec callResponseSpec;
    private ResumeRepository resumeRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private RecruiterRepository recruiterRepository;
    private UserRepository userRepository;
    private InterviewQuestionSetRepository questionSetRepository;
    private AuditService auditService;
    private InterviewQuestionService service;

    private User cand1User;
    private User cand2User;
    private User rec1User;
    private User rec2User;
    private User adminUser;
    private Resume cand1Resume;
    private Resume cand2Resume;
    private Recruiter rec1Profile;
    private Recruiter rec2Profile;
    private JobDescription rec1Job;
    private JobDescription rec2Job;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClientRequestSpec.class);
        callResponseSpec = mock(CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.options(any(ChatOptions.Builder.class))).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);

        resumeRepository = mock(ResumeRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        recruiterRepository = mock(RecruiterRepository.class);
        userRepository = mock(UserRepository.class);
        questionSetRepository = mock(InterviewQuestionSetRepository.class);
        auditService = mock(AuditService.class);

        when(questionSetRepository.save(any(InterviewQuestionSet.class))).thenAnswer(inv -> {
            InterviewQuestionSet saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(500L);
            }
            if (saved.getCreatedAt() == null) {
                saved.setCreatedAt(LocalDateTime.now());
            }
            return saved;
        });

        Builder builder = mock(Builder.class);
        when(builder.build()).thenReturn(chatClient);
        service = new InterviewQuestionService(
                builder,
                resumeRepository,
                jobDescriptionRepository,
                recruiterRepository,
                userRepository,
                questionSetRepository,
                auditService
        );

        cand1User = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        cand1User.setId(1L);
        cand2User = new User("Other Cand", "other@example.com", "hash", Role.CANDIDATE);
        cand2User.setId(2L);
        rec1User = new User("Owner Recruiter", "rec1@acme.com", "hash", Role.RECRUITER);
        rec1User.setId(3L);
        rec2User = new User("Other Recruiter", "rec2@beta.com", "hash", Role.RECRUITER);
        rec2User.setId(4L);
        adminUser = new User("Admin", "admin@intellihire.com", "hash", Role.ADMIN);
        adminUser.setId(5L);

        Candidate cand1 = new Candidate("Prem Mishra", "prem@example.com", null, "Pune", "2 years", "Java Dev", "B.Tech");
        cand1.setId(10L);
        cand1.setUser(cand1User);

        Candidate cand2 = new Candidate("Other Cand", "other@example.com", null, "Delhi", "1 year", "Dev", "B.Tech");
        cand2.setId(11L);
        cand2.setUser(cand2User);

        cand1Resume = new Resume("Prem Mishra", "prem@example.com", "prem_cv.pdf", "s1.pdf", "application/pdf", 1024L);
        cand1Resume.setId(20L);
        cand1Resume.setCandidate(cand1);
        cand1Resume.setExtractedText("Skills: Java 21, Spring Boot, MySQL. Built TaskTracker API project.");

        cand2Resume = new Resume("Other Cand", "other@example.com", "other_cv.pdf", "s2.pdf", "application/pdf", 1024L);
        cand2Resume.setId(21L);
        cand2Resume.setCandidate(cand2);
        cand2Resume.setExtractedText("Skills: Python and Django.");

        rec1Profile = new Recruiter(rec1User, "Acme", null, null, "Tech", "Pune", "Lead", null);
        rec1Profile.setId(30L);
        rec2Profile = new Recruiter(rec2User, "Beta", null, null, "Tech", "Mumbai", "HR", null);
        rec2Profile.setId(31L);

        rec1Job = new JobDescription("Java Backend Engineer", "Acme", "Build Spring Boot APIs.", "Java, Spring Boot, MySQL", "2-4 years", "Pune", "FULL_TIME");
        rec1Job.setId(40L);
        rec1Job.setRecruiter(rec1Profile);

        rec2Job = new JobDescription("Beta Job", "Beta", "Build microservices.", "Go, Kubernetes", "3+ years", "Mumbai", "FULL_TIME");
        rec2Job.setId(41L);
        rec2Job.setRecruiter(rec2Profile);

        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(cand1User));
        when(userRepository.findByEmailIgnoreCase("other@example.com")).thenReturn(Optional.of(cand2User));
        when(userRepository.findByEmailIgnoreCase("rec1@acme.com")).thenReturn(Optional.of(rec1User));
        when(userRepository.findByEmailIgnoreCase("rec2@beta.com")).thenReturn(Optional.of(rec2User));
        when(userRepository.findByEmailIgnoreCase("admin@intellihire.com")).thenReturn(Optional.of(adminUser));

        when(resumeRepository.findById(20L)).thenReturn(Optional.of(cand1Resume));
        when(resumeRepository.findById(21L)).thenReturn(Optional.of(cand2Resume));
        when(recruiterRepository.findByUserEmailIgnoreCase("rec1@acme.com")).thenReturn(Optional.of(rec1Profile));
        when(recruiterRepository.findByUserEmailIgnoreCase("rec2@beta.com")).thenReturn(Optional.of(rec2Profile));
        when(jobDescriptionRepository.findById(40L)).thenReturn(Optional.of(rec1Job));
        when(jobDescriptionRepository.findById(41L)).thenReturn(Optional.of(rec2Job));
    }

    @Test
    @SuppressWarnings("unchecked")
    void generateResumeQuestions_succeedsForOwningCandidateAndRecordsAudit() {
        AiGeneratedQuestionsPayloadDTO aiPayload = new AiGeneratedQuestionsPayloadDTO(List.of(
                new AiGeneratedQuestionItemDTO(
                        "How did you handle database transactions in your TaskTracker project using Spring Boot?",
                        "Project-Based",
                        "MEDIUM",
                        "Spring Boot & MySQL",
                        "Directly examines the TaskTracker API project listed in the candidate's resume.",
                        List.of("Use of @Transactional boundaries", "MySQL connection pooling and isolation levels"),
                        List.of("Depth of architectural explanation", "Understanding of ACID semantics")
                ),
                new AiGeneratedQuestionItemDTO(
                        "What Java 21 features can improve readability or concurrency in backend services?",
                        "Technical",
                        "MEDIUM",
                        "Java 21",
                        "Grounded in the candidate's listed Java 21 skill.",
                        List.of("Records and sealed classes", "Pattern matching and virtual threads"),
                        List.of("Accuracy of Java 21 concepts", "Appropriate trade-off awareness")
                )
        ));
        when(callResponseSpec.entity(eq(AiGeneratedQuestionsPayloadDTO.class), any(Consumer.class)))
                .thenReturn(aiPayload);

        ScopedQuestionGenerationRequestDTO options = new ScopedQuestionGenerationRequestDTO(
                2,
                QuestionDifficulty.MEDIUM,
                List.of(QuestionCategory.PROJECT_BASED, QuestionCategory.TECHNICAL)
        );
        InterviewQuestionSetResponseDTO result = service.generateResumeQuestions("prem@example.com", 20L, options);

        assertThat(result.id()).isEqualTo(500L);
        assertThat(result.sourceType()).isEqualTo(InterviewGenerationSource.RESUME);
        assertThat(result.resumeId()).isEqualTo(20L);
        assertThat(result.jobId()).isNull();
        assertThat(result.generatedCount()).isEqualTo(2);
        assertThat(result.questions()).hasSize(2);
        assertThat(result.questions().get(0).category()).isEqualTo(QuestionCategory.PROJECT_BASED);
        assertThat(result.questions().get(0).difficulty()).isEqualTo(QuestionDifficulty.MEDIUM);
        assertThat(result.questions().get(0).expectedAnswerPoints()).hasSize(2);

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(promptCaptor.capture());
        assertThat(promptCaptor.getValue()).contains("TaskTracker API project");
        verify(auditService).recordWithFallbackEmail(
                eq("prem@example.com"),
                eq(AuditAction.INTERVIEW_QUESTIONS_GENERATED),
                eq("InterviewQuestionSet"),
                eq(500L),
                anyString()
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void generateJobQuestions_succeedsForOwningRecruiter() {
        AiGeneratedQuestionsPayloadDTO aiPayload = new AiGeneratedQuestionsPayloadDTO(List.of(
                new AiGeneratedQuestionItemDTO(
                        "How would you design indexing strategies in MySQL for high-read REST endpoints?",
                        "Problem-Solving",
                        "HARD",
                        "MySQL",
                        "Assesses database optimization skills required by the Java Backend Engineer role.",
                        List.of("Composite index column ordering", "EXPLAIN plan inspection and avoiding full table scans"),
                        List.of("Clear query optimization rationale", "Awareness of write amplification")
                )
        ));
        when(callResponseSpec.entity(eq(AiGeneratedQuestionsPayloadDTO.class), any(Consumer.class)))
                .thenReturn(aiPayload);

        ScopedQuestionGenerationRequestDTO options = new ScopedQuestionGenerationRequestDTO(
                1, QuestionDifficulty.HARD, List.of(QuestionCategory.PROBLEM_SOLVING)
        );
        InterviewQuestionSetResponseDTO result = service.generateJobQuestions("rec1@acme.com", 40L, options);

        assertThat(result.sourceType()).isEqualTo(InterviewGenerationSource.JOB);
        assertThat(result.jobId()).isEqualTo(40L);
        assertThat(result.targetRoleOrTitle()).isEqualTo("Java Backend Engineer");
        assertThat(result.questions()).hasSize(1);
        assertThat(result.questions().get(0).category()).isEqualTo(QuestionCategory.PROBLEM_SOLVING);
        assertThat(result.questions().get(0).difficulty()).isEqualTo(QuestionDifficulty.HARD);
    }

    @Test
    void validationFailures_rejectInvalidIdsEmptyResumeAndInvalidCounts() {
        when(resumeRepository.findById(999L)).thenReturn(Optional.empty());
        when(jobDescriptionRepository.findById(999L)).thenReturn(Optional.empty());

        cand1Resume.setExtractedText("   ");

        assertThatThrownBy(() -> service.generateResumeQuestions("prem@example.com", -1L, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.generateResumeQuestions("prem@example.com", 999L, null))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.generateJobQuestions("rec1@acme.com", 0L, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.generateJobQuestions("rec1@acme.com", 999L, null))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.generateResumeQuestions("prem@example.com", 20L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not contain extracted text");
        assertThatThrownBy(() -> service.generateQuestions(
                "prem@example.com",
                new InterviewQuestionGenerateRequestDTO(null, null, 5, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.generateResumeQuestions(
                "prem@example.com", 20L, new ScopedQuestionGenerationRequestDTO(25, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between 1 and 20");

        verifyNoInteractions(chatClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aiErrors_handleOllamaUnavailableMalformedJsonAndInvalidAiOutput() {
        when(callResponseSpec.entity(eq(AiGeneratedQuestionsPayloadDTO.class), any(Consumer.class)))
                .thenThrow(new ResourceAccessException("Connection refused to localhost:11434"));

        assertThatThrownBy(() -> service.generateResumeQuestions(
                "prem@example.com", 20L, new ScopedQuestionGenerationRequestDTO(1, null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Ollama AI service is unavailable");

        when(callResponseSpec.entity(eq(AiGeneratedQuestionsPayloadDTO.class), any(Consumer.class)))
                .thenThrow(new RuntimeException("JSON parse error: Unexpected close marker"));

        assertThatThrownBy(() -> service.generateResumeQuestions(
                "prem@example.com", 20L, new ScopedQuestionGenerationRequestDTO(1, null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("malformed JSON");

        // Fewer questions returned than requested (requested 3, got 1)
        when(callResponseSpec.entity(eq(AiGeneratedQuestionsPayloadDTO.class), any(Consumer.class)))
                .thenReturn(new AiGeneratedQuestionsPayloadDTO(List.of(
                        new AiGeneratedQuestionItemDTO(
                                "Valid single question?", "Technical", "EASY", "Java", "Rationale",
                                List.of("Point 1"), List.of("Criterion 1")
                        )
                )));

        assertThatThrownBy(() -> service.generateResumeQuestions(
                "prem@example.com", 20L, new ScopedQuestionGenerationRequestDTO(3, null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expected 3");

        // Invalid difficulty or missing expectedAnswerPoints in AI payload
        when(callResponseSpec.entity(eq(AiGeneratedQuestionsPayloadDTO.class), any(Consumer.class)))
                .thenReturn(new AiGeneratedQuestionsPayloadDTO(List.of(
                        new AiGeneratedQuestionItemDTO(
                                "Valid question?", "Technical", "NIGHTMARE", "Java", "Rationale",
                                List.of("Point 1"), List.of("Criterion 1")
                        )
                )));

        assertThatThrownBy(() -> service.generateResumeQuestions(
                "prem@example.com", 20L, new ScopedQuestionGenerationRequestDTO(1, null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid question difficulty");
    }

    @Test
    void roleOwnershipSecurity_blocksUnauthorizedCandidateAndRecruiterCrossAccess() {
        assertThatThrownBy(() -> service.generateResumeQuestions("prem@example.com", 21L, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.generateJobQuestions("prem@example.com", 40L, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.generateJobQuestions("rec2@beta.com", 40L, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.generateResumeQuestions("rec1@acme.com", 20L, null))
                .isInstanceOf(AccessDeniedException.class);

        InterviewQuestionSet jobSet = new InterviewQuestionSet(
                rec1User, InterviewGenerationSource.JOB, null, rec1Job, QuestionDifficulty.MEDIUM, 1, 1, "Java Backend Engineer"
        );
        jobSet.setId(90L);
        when(questionSetRepository.findDetailedById(90L)).thenReturn(Optional.of(jobSet));

        assertThatThrownBy(() -> service.getQuestionSetById("rec2@beta.com", 90L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getQuestionSetById("prem@example.com", 90L))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(service.getQuestionSetById("admin@intellihire.com", 90L).id()).isEqualTo(90L);
    }

    @Test
    void getQuestionHistory_returnsEmptyPageCleanlyWhenNoHistoryExists() {
        when(questionSetRepository.searchCandidateQuestionSets(
                eq(1L), eq("prem@example.com"), eq(null), eq(null), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        PagedResponseDTO<InterviewQuestionSetResponseDTO> empty = service.getQuestionHistory(
                "prem@example.com", null, null, null, null, PageRequest.of(0, 10)
        );

        assertThat(empty.getContent()).isEmpty();
        assertThat(empty.getTotalElements()).isZero();
        assertThat(empty.isLast()).isTrue();
    }
}
