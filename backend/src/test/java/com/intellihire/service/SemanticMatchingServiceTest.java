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

import com.intellihire.dto.SemanticMatchDTO;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.converter.BeanOutputConverter;

class SemanticMatchingServiceTest {

    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec callResponseSpec;
    private ResumeRepository resumeRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private SemanticMatchingService semanticMatchingService;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        resumeRepository = mock(ResumeRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        semanticMatchingService = new SemanticMatchingService(
                chatClient,
                resumeRepository,
                jobDescriptionRepository
        );

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.options(any(ChatOptions.Builder.class))).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_returnsStructuredOutputAndEnforcesAntiHallucinationPrompt() {
        String resumeText = """
                Backend Developer Intern at TechCorp (May 2025 - Aug 2025).
                Built RESTful APIs using Java 21, Spring Boot, and PostgreSQL.
                Project: IntelliHire resume analyzer using Apache PDFBox and Spring AI.
                """;
        String jobDescription = "Build scalable microservices with Java, Spring Boot, PostgreSQL, and Docker.";
        String requiredSkills = "Java, Spring Boot, PostgreSQL, Docker";

        SemanticMatchDTO expected = new SemanticMatchDTO(
                78.5,
                List.of("Backend Developer Intern at TechCorp (May 2025 - Aug 2025) building Spring Boot REST APIs"),
                List.of("Hands-on Java 21, Spring Boot, and PostgreSQL backend development",
                        "Relevant AI recruitment project experience with IntelliHire"),
                List.of("Docker"),
                "Candidate demonstrates strong Java, Spring Boot, and PostgreSQL alignment across internship and project work; Docker is not demonstrated."
        );

        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenReturn(expected);

        SemanticMatchDTO actual = semanticMatchingService.evaluateSemanticMatch(
                resumeText,
                jobDescription,
                requiredSkills
        );

        assertThat(actual).isEqualTo(expected);
        assertThat(actual.semanticMatchScore()).isEqualTo(78.5);
        assertThat(actual.relevantExperience()).hasSize(1);
        assertThat(actual.matchingStrengths()).hasSize(2);
        assertThat(actual.skillGaps()).containsExactly("Docker");

        ArgumentCaptor<Consumer<ChatClient.EntityParamSpec>> specCaptor = ArgumentCaptor.forClass(Consumer.class);
        verify(callResponseSpec).entity(eq(SemanticMatchDTO.class), specCaptor.capture());

        ChatClient.EntityParamSpec entityParamSpec = mock(ChatClient.EntityParamSpec.class);
        when(entityParamSpec.useProviderStructuredOutput()).thenReturn(entityParamSpec);
        when(entityParamSpec.validateSchema()).thenReturn(entityParamSpec);
        specCaptor.getValue().accept(entityParamSpec);
        verify(entityParamSpec).useProviderStructuredOutput();
        verify(entityParamSpec).validateSchema();

        ArgumentCaptor<String> systemPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).system(systemPromptCaptor.capture());
        assertThat(systemPromptCaptor.getValue())
                .contains("Relevant skills")
                .contains("Related technical experience")
                .contains("Project relevance")
                .contains("Job requirement coverage")
                .contains("Missing or unsupported requirements")
                .contains("NEVER invent, assume");

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPromptCaptor.capture());
        assertThat(userPromptCaptor.getValue())
                .contains("TechCorp")
                .contains("Build scalable microservices")
                .contains("Java, Spring Boot, PostgreSQL, Docker");
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_buildsChatClientFromBuilder() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(chatClient);
        SemanticMatchingService serviceFromBuilder = new SemanticMatchingService(
                builder,
                resumeRepository,
                jobDescriptionRepository
        );

        SemanticMatchDTO expected = new SemanticMatchDTO(
                85.0,
                List.of("Java backend internship"),
                List.of("Java and Spring Boot APIs"),
                List.of(),
                "Strong semantic alignment with backend Java requirements."
        );
        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenReturn(expected);

        SemanticMatchDTO actual = serviceFromBuilder.evaluateSemanticMatch(
                "Java and Spring Boot internship",
                "Looking for a Java Spring Boot developer",
                "Java, Spring Boot"
        );

        assertThat(actual).isEqualTo(expected);
        verify(builder).build();
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_handlesBlankRequiredSkillsGracefully() {
        SemanticMatchDTO expected = new SemanticMatchDTO(
                70.0,
                List.of("Spring Boot API project"),
                List.of("Backend REST API development"),
                List.of("Cloud deployment not demonstrated"),
                "Candidate aligns with backend development responsibilities described in the job posting."
        );
        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenReturn(expected);

        SemanticMatchDTO actual = semanticMatchingService.evaluateSemanticMatch(
                "Built Spring Boot REST APIs",
                "Develop backend services",
                "   "
        );

        assertThat(actual).isEqualTo(expected);
        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPromptCaptor.capture());
        assertThat(userPromptCaptor.getValue()).contains("Not explicitly listed separately");
    }

    @Test
    void beanOutputConverter_parsesAndSanitizesSemanticMatchDTO() {
        BeanOutputConverter<SemanticMatchDTO> converter = new BeanOutputConverter<>(SemanticMatchDTO.class);
        String json = """
                {
                  "semanticMatchScore": 82.345,
                  "relevantExperience": ["Java Intern", "java intern", "None found"],
                  "matchingStrengths": ["  Spring Boot APIs  ", "N/A"],
                  "skillGaps": ["Kubernetes", "kubernetes"],
                  "explanation": "  Strong backend alignment; Kubernetes not demonstrated.  "
                }
                """;

        SemanticMatchDTO parsed = converter.convert(json);

        assertThat(parsed).isNotNull();
        assertThat(parsed.semanticMatchScore()).isEqualTo(82.35);
        assertThat(parsed.relevantExperience()).containsExactly("Java Intern");
        assertThat(parsed.matchingStrengths()).containsExactly("Spring Boot APIs");
        assertThat(parsed.skillGaps()).containsExactly("Kubernetes");
        assertThat(parsed.explanation()).isEqualTo("Strong backend alignment; Kubernetes not demonstrated.");
    }

    @Test
    void evaluateSemanticMatch_rejectsMissingOrBlankInputs() {
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch("  ", "Job desc", "Java"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("resume text");
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch("Java developer", null, "Java"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Job description");

        verifyNoInteractions(chatClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_rejectsNullOrInvalidAiOutput() {
        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenReturn(null);
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch("Resume", "Job", "Java"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("empty");

        SemanticMatchDTO outOfRange = new SemanticMatchDTO(
                120.0,
                List.of(),
                List.of(),
                List.of(),
                "Explanation"
        );
        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenReturn(outOfRange);
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch("Resume", "Job", "Java"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("semanticMatchScore");

        SemanticMatchDTO blankExplanation = new SemanticMatchDTO(
                60.0,
                List.of("Java project"),
                List.of(),
                List.of(),
                "   "
        );
        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenReturn(blankExplanation);
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch("Resume", "Job", "Java"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("explanation");
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_handlesMalformedJsonAndRuntimeErrorsSafely() {
        BeanOutputConverter<SemanticMatchDTO> converter = new BeanOutputConverter<>(SemanticMatchDTO.class);
        RuntimeException jsonFailure;
        try {
            converter.convert("{\"semanticMatchScore\": 75, \"relevantExperience\": [\"Java\"");
            throw new AssertionError("Expected malformed JSON to fail conversion");
        } catch (RuntimeException ex) {
            jsonFailure = ex;
        }

        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenThrow(jsonFailure);
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch("Resume", "Job", "Java"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("malformed JSON");

        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class)))
                .thenThrow(new RuntimeException("Connection refused"));
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch("Resume", "Job", "Java"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Ollama AI");
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatchByIds_fetchesEntitiesAndDelegatesToSemanticMatching() {
        Resume resume = new Resume(
                "Prem Mishra",
                "prem@example.com",
                "resume.pdf",
                "stored.pdf",
                "application/pdf",
                1024L
        );
        resume.setId(1L);
        resume.setExtractedText("Built REST APIs in Java 21 and Spring Boot with MySQL.");

        JobDescription job = new JobDescription(
                "Java Backend Developer",
                "IntelliHire",
                "Develop Spring Boot backend services and integrate databases.",
                "Java 21, Spring Boot, MySQL, Docker",
                "1-3 years",
                "Remote",
                "Full-time"
        );
        job.setId(2L);

        SemanticMatchDTO expected = new SemanticMatchDTO(
                80.0,
                List.of("Built REST APIs in Java 21 and Spring Boot"),
                List.of("Java 21", "Spring Boot", "MySQL"),
                List.of("Docker"),
                "Strong Java and Spring Boot alignment; Docker is not demonstrated."
        );

        when(resumeRepository.findById(1L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(job));
        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class))).thenReturn(expected);

        SemanticMatchDTO actual = semanticMatchingService.evaluateSemanticMatch(1L, 2L);

        assertThat(actual).isEqualTo(expected);
        verify(resumeRepository).findById(1L);
        verify(jobDescriptionRepository).findById(2L);
        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPromptCaptor.capture());
        assertThat(userPromptCaptor.getValue())
                .contains("Built REST APIs in Java 21 and Spring Boot with MySQL.")
                .contains("Develop Spring Boot backend services and integrate databases.")
                .contains("Java 21, Spring Boot, MySQL, Docker");
    }

    @Test
    void evaluateSemanticMatchByIds_validatesIdsAndMissingEntitiesAndEmptyText() {
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch(null, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Resume ID");
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch(1L, 0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Job ID");
        verifyNoInteractions(resumeRepository, jobDescriptionRepository, chatClient);

        when(resumeRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch(99L, 1L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("99");

        Resume resume = new Resume("A", "a@example.com", "r.pdf", "u.pdf", "application/pdf", 100L);
        resume.setId(3L);
        resume.setExtractedText("   ");
        JobDescription job = new JobDescription("Dev", "Co", "Desc", "Java", "1 yr", "Remote", "Full-time");
        job.setId(4L);

        when(resumeRepository.findById(3L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(4L)).thenReturn(Optional.of(job));
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch(3L, 4L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("extracted text");

        when(jobDescriptionRepository.findById(88L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> semanticMatchingService.evaluateSemanticMatch(3L, 88L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("88");

        verifyNoInteractions(chatClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_removesHallucinatedSkillGapsAndHallucinatedStrengths() {
        String resumeText = "Full Stack Developer Intern at Indux Technology. Built REST APIs with Java, Spring Boot, and MySQL.";
        String jobDescription = "Looking for a Java developer with Spring Boot, MySQL and AWS knowledge.";
        String requiredSkills = "Java, Spring Boot, MySQL, AWS";

        SemanticMatchDTO hallucinatedResponse = new SemanticMatchDTO(
                80.0,
                List.of("Full Stack Developer Intern at Indux Technology", "Migrated workloads to AWS Lambda"),
                List.of(
                        "Strong Spring Boot and MySQL REST API experience",
                        "Experienced with Java, Spring Boot, MySQL, and AWS"
                ),
                List.of("AWS", "CloudFormation", "Elastic Beanstalk", "Kubernetes"),
                "Semantic match score is 80.00%. Verified resume evidence demonstrates Java, Spring Boot, and MySQL, while AWS is not demonstrated in the resume."
        );

        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class)))
                .thenReturn(hallucinatedResponse);

        SemanticMatchDTO result = semanticMatchingService.evaluateSemanticMatch(
                resumeText,
                jobDescription,
                requiredSkills
        );

        assertThat(result.skillGaps()).containsExactly("AWS");
        assertThat(result.matchingStrengths())
                .containsExactly("Strong Spring Boot and MySQL REST API experience");
        assertThat(result.relevantExperience())
                .containsExactly("Full Stack Developer Intern at Indux Technology");
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_reconcilesContradictoryExplanationsAndCappedPerfectScore() {
        String resumeText = "Backend developer with Java, Spring Boot, and MySQL project experience.";
        String jobDescription = "Java Backend Developer requiring Java, Spring Boot, MySQL, and AWS.";
        String requiredSkills = "Java, Spring Boot, MySQL, AWS";

        SemanticMatchDTO contradictoryResponse = new SemanticMatchDTO(
                100.0,
                List.of("Built Java and Spring Boot backend APIs"),
                List.of("Hands-on Java, Spring Boot, and MySQL backend development"),
                List.of("AWS", "CloudFormation"),
                "The candidate has a strong background in Java, Spring Boot, MySQL, and AWS. "
                        + "However, AWS experience is limited to a certification and CloudFormation is missing."
        );

        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class)))
                .thenReturn(contradictoryResponse);

        SemanticMatchDTO result = semanticMatchingService.evaluateSemanticMatch(
                resumeText,
                jobDescription,
                requiredSkills
        );

        assertThat(result.semanticMatchScore()).isEqualTo(95.0);
        assertThat(result.skillGaps()).containsExactly("AWS");
        assertThat(result.explanation())
                .contains("95.00%")
                .contains("Java, Spring Boot, MySQL")
                .contains("AWS")
                .contains("not demonstrated in the resume")
                .doesNotContain("CloudFormation")
                .doesNotContain("certification");
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluateSemanticMatch_enforcesMissingSkillsWithBoundaryAccuracy() {
        String resumeText = "Frontend engineer using JavaScript, TypeScript, and MySQL.";
        String jobDescription = "Backend role requiring Java, Spring Boot, and MySQL.";
        String requiredSkills = "Java, Spring Boot, MySQL";

        SemanticMatchDTO inaccurateGapsResponse = new SemanticMatchDTO(
                45.0,
                List.of("Worked with MySQL schemas"),
                List.of("MySQL database design"),
                List.of("MySQL"),
                "Candidate knows MySQL but lacks Java and Spring Boot."
        );

        when(callResponseSpec.entity(eq(SemanticMatchDTO.class), any(Consumer.class)))
                .thenReturn(inaccurateGapsResponse);

        SemanticMatchDTO result = semanticMatchingService.evaluateSemanticMatch(
                resumeText,
                jobDescription,
                requiredSkills
        );

        assertThat(result.skillGaps()).containsExactly("Java", "Spring Boot");
        assertThat(result.explanation()).contains("Java").contains("Spring Boot");
    }
}
