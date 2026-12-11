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

import com.intellihire.dto.ResumeAnalysisDTO;
import com.intellihire.entity.Resume;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class ResumeAIServiceTest {

    private ResumeRepository resumeRepository;
    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec callResponseSpec;
    private ResumeAIService resumeAIService;

    @BeforeEach
    void setUp() {
        resumeRepository = mock(ResumeRepository.class);
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        resumeAIService = new ResumeAIService(resumeRepository, chatClient);

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.options(any(ChatOptions.Builder.class))).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyzeResume_returnsStructuredAnalysisAndEnablesSchemaValidation() {
        Resume resume = new Resume(
                "Candidate Name",
                "candidate@example.com",
                "resume.pdf",
                "uuid.pdf",
                "application/pdf",
                1024L
        );
        resume.setId(1L);
        resume.setExtractedText("5 years of Java, Spring Boot, MySQL, and REST API experience.");

        ResumeAnalysisDTO expected = new ResumeAnalysisDTO(
                "Experienced Java backend engineer.",
                List.of("Java", "Spring Boot", "MySQL"),
                List.of("B.S. in Computer Science"),
                List.of("Backend Engineer (5 years)"),
                List.of("Recruitment API Platform"),
                List.of("Strong Spring Boot and relational database background"),
                List.of("Add quantified impact metrics"),
                List.of("Senior Java Developer", "Backend Engineer"),
                "Strong fit for backend Java roles."
        );

        when(resumeRepository.findById(1L)).thenReturn(Optional.of(resume));
        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class))).thenReturn(expected);

        ResumeAnalysisDTO actual = resumeAIService.analyzeResume(1L);

        assertThat(actual).isEqualTo(expected);
        verify(resumeRepository).findById(1L);

        ArgumentCaptor<Consumer<ChatClient.EntityParamSpec>> specCaptor = ArgumentCaptor.forClass(Consumer.class);
        verify(callResponseSpec).entity(eq(ResumeAnalysisDTO.class), specCaptor.capture());

        ChatClient.EntityParamSpec entityParamSpec = mock(ChatClient.EntityParamSpec.class);
        when(entityParamSpec.useProviderStructuredOutput()).thenReturn(entityParamSpec);
        when(entityParamSpec.validateSchema()).thenReturn(entityParamSpec);
        specCaptor.getValue().accept(entityParamSpec);
        verify(entityParamSpec).useProviderStructuredOutput();
        verify(entityParamSpec).validateSchema();

        ArgumentCaptor<String> systemPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).system(systemPromptCaptor.capture());
        assertThat(systemPromptCaptor.getValue())
                .contains("Output VALID JSON ONLY")
                .contains("Do NOT wrap the output in Markdown code fences")
                .contains("Do NOT include trailing commas")
                .contains("Every array field MUST contain plain strings only")
                .contains("NEVER use placeholder strings like \"None found\"")
                .contains("Return [] if no genuine improvement area is identified")
                .contains("Extract ALL education records")
                .contains("Extract ALL internship and work experience records")
                .contains("not demonstrated in the resume")
                .contains("Ensure improvementAreas and overallAssessment are strictly consistent")
                .contains("Strictly separate VERIFIED FACTS");

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPromptCaptor.capture());
        assertThat(userPromptCaptor.getValue())
                .contains(resume.getExtractedText())
                .contains("VALID JSON ONLY");
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyzeResume_buildsChatClientFromBuilder() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(chatClient);
        ResumeAIService serviceFromBuilder = new ResumeAIService(resumeRepository, builder);

        Resume resume = new Resume("A", "a@example.com", "r.pdf", "u.pdf", "application/pdf", 100L);
        resume.setId(2L);
        resume.setExtractedText("Java 21 and Spring AI");
        ResumeAnalysisDTO expected = new ResumeAnalysisDTO(
                "Overview", List.of("Java 21"), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of("Java Developer"), "Good fit"
        );
        when(resumeRepository.findById(2L)).thenReturn(Optional.of(resume));
        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class))).thenReturn(expected);

        assertThat(serviceFromBuilder.analyzeResume(2L)).isEqualTo(expected);
        verify(builder).build();
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyzeResume_forwardsCompleteMultiSectionResumeIncludingDatesTechEducationAndCertifications() {
        String multiSectionResume = """
                SUMMARY
                Final-year Computer Science student focused on Java and Spring Boot backend development.

                INTERNSHIP
                Backend Developer Intern at TechCorp | May 2025 - Aug 2025
                Built REST APIs using Java 21, Spring Boot, and MySQL.

                PROJECTS
                IntelliHire - Built PDF/DOCX parsing pipeline with Apache PDFBox, Apache POI, and Spring AI.

                EDUCATION
                B.Tech in Computer Science, ABC University (2022 - 2026), CGPA: 8.7/10

                CERTIFICATIONS
                Oracle Certified Associate, Java SE Programmer (2025)
                """;

        Resume resume = new Resume("Candidate", "c@example.com", "cv.pdf", "u.pdf", "application/pdf", 2048L);
        resume.setId(5L);
        resume.setExtractedText(multiSectionResume);

        ResumeAnalysisDTO expected = new ResumeAnalysisDTO(
                "Final-year CS student with Spring Boot internship and Java certification.",
                List.of("Java 21", "Spring Boot", "MySQL", "Apache PDFBox", "Apache POI", "Spring AI"),
                List.of("B.Tech in Computer Science, ABC University (2022 - 2026), CGPA: 8.7/10",
                        "Oracle Certified Associate, Java SE Programmer (2025)"),
                List.of("Backend Developer Intern at TechCorp (May 2025 - Aug 2025) using Java 21, Spring Boot, MySQL"),
                List.of("IntelliHire: built PDF/DOCX parsing pipeline using Apache PDFBox, Apache POI, and Spring AI"),
                List.of("Verified Java SE certification", "Hands-on Spring Boot internship experience"),
                List.of("Add quantified API latency or throughput metrics",
                        "Include automated test coverage details",
                        "Provide public GitHub repository links"),
                List.of("Junior Java Backend Developer", "Spring Boot Developer Intern"),
                "Solid entry-level backend candidate with internship, project, and certification evidence."
        );

        when(resumeRepository.findById(5L)).thenReturn(Optional.of(resume));
        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class))).thenReturn(expected);

        ResumeAnalysisDTO actual = resumeAIService.analyzeResume(5L);

        assertThat(actual).isEqualTo(expected);

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPromptCaptor.capture());
        assertThat(userPromptCaptor.getValue())
                .contains("May 2025 - Aug 2025")
                .contains("Apache PDFBox")
                .contains("ABC University (2022 - 2026)")
                .contains("Oracle Certified Associate, Java SE Programmer (2025)");
    }

    @Test
    void beanOutputConverter_parsesValidStructuredJsonIntoResumeAnalysisDTO() {
        BeanOutputConverter<ResumeAnalysisDTO> converter = new BeanOutputConverter<>(ResumeAnalysisDTO.class);
        String validJson = """
                {
                  "candidateOverview": "Java backend developer with Spring Boot experience.",
                  "technicalSkills": ["Java 21", "Spring Boot", "MySQL"],
                  "education": ["B.Tech in Computer Science"],
                  "experience": ["Backend Intern (May 2025 - Aug 2025)"],
                  "projects": ["IntelliHire AI recruitment platform"],
                  "strengths": ["Clean REST API architecture"],
                  "improvementAreas": ["Add performance benchmarks", "Include CI/CD workflow", "Add unit test coverage"],
                  "suitableJobRoles": ["Junior Java Developer", "Spring Boot Backend Engineer"],
                  "overallAssessment": "Strong entry-level backend fit ready for technical interviews."
                }
                """;

        ResumeAnalysisDTO parsed = converter.convert(validJson);

        assertThat(parsed).isNotNull();
        assertThat(parsed.candidateOverview()).isEqualTo("Java backend developer with Spring Boot experience.");
        assertThat(parsed.technicalSkills()).containsExactly("Java 21", "Spring Boot", "MySQL");
        assertThat(parsed.education()).containsExactly("B.Tech in Computer Science");
        assertThat(parsed.experience()).containsExactly("Backend Intern (May 2025 - Aug 2025)");
        assertThat(parsed.projects()).containsExactly("IntelliHire AI recruitment platform");
        assertThat(parsed.strengths()).containsExactly("Clean REST API architecture");
        assertThat(parsed.improvementAreas()).hasSize(3);
        assertThat(parsed.suitableJobRoles()).containsExactly("Junior Java Developer", "Spring Boot Backend Engineer");
        assertThat(parsed.overallAssessment()).contains("Strong entry-level backend fit");
    }

    @Test
    void resumeAnalysisDTO_stripsNoneFoundAndDuplicatePlaceholders() {
        BeanOutputConverter<ResumeAnalysisDTO> converter = new BeanOutputConverter<>(ResumeAnalysisDTO.class);
        String jsonWithPlaceholders = """
                {
                  "candidateOverview": "  Backend engineer with Java and Spring Boot internship experience.  ",
                  "technicalSkills": ["Java", "Spring Boot", "java", "MySQL"],
                  "education": ["B.Tech Computer Science (2022-2026)"],
                  "experience": ["Backend Intern at TechCorp (May 2025 - Aug 2025): Built REST APIs with Spring Boot and MySQL."],
                  "projects": ["IntelliHire: Built resume parser with Apache PDFBox and Apache POI."],
                  "strengths": ["Hands-on Spring Boot API development"],
                  "improvementAreas": ["None found", "None found.", "None", "N/A"],
                  "suitableJobRoles": ["Junior Java Backend Developer"],
                  "overallAssessment": "Verified Facts: Built Spring Boot APIs during TechCorp internship. AI Assessment: Strong junior backend readiness."
                }
                """;

        ResumeAnalysisDTO parsed = converter.convert(jsonWithPlaceholders);

        assertThat(parsed.technicalSkills()).containsExactly("Java", "Spring Boot", "MySQL");
        assertThat(parsed.improvementAreas()).isEmpty();
        assertThat(parsed.candidateOverview()).isEqualTo("Backend engineer with Java and Spring Boot internship experience.");
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyzeResume_preservesAllMultipleInternshipsAndEducationRecords() {
        String fullResume = """
                INTERNSHIPS
                1. Java Backend Intern at AlphaTech (Jan 2025 - Apr 2025): Built Spring Boot REST APIs and MySQL schemas.
                2. Software Engineering Intern at BetaLabs (Jun 2024 - Aug 2024): Implemented JUnit tests and Git workflows.

                EDUCATION
                B.Tech in Computer Science, State University (2021 - 2025), CGPA: 8.8
                Class XII (Higher Secondary), Central School (2021), 92%
                Class X (Secondary), Central School (2019), 94%
                """;

        Resume resume = new Resume("Candidate", "c@example.com", "cv.pdf", "u.pdf", "application/pdf", 2048L);
        resume.setId(7L);
        resume.setExtractedText(fullResume);

        ResumeAnalysisDTO expected = new ResumeAnalysisDTO(
                "CS graduate with two backend/software engineering internships.",
                List.of("Java", "Spring Boot", "MySQL", "JUnit", "Git"),
                List.of(
                        "B.Tech in Computer Science, State University (2021 - 2025), CGPA: 8.8",
                        "Class XII (Higher Secondary), Central School (2021), 92%",
                        "Class X (Secondary), Central School (2019), 94%"
                ),
                List.of(
                        "Java Backend Intern at AlphaTech (Jan 2025 - Apr 2025): Built Spring Boot REST APIs and MySQL schemas.",
                        "Software Engineering Intern at BetaLabs (Jun 2024 - Aug 2024): Implemented JUnit tests and Git workflows."
                ),
                List.of(),
                List.of("Completed two progressive internships with Spring Boot, MySQL, and JUnit experience"),
                List.of("Cloud and DevOps deployment experience is not demonstrated in the resume"),
                List.of("Junior Java Backend Developer", "Software Engineer (Entry-Level)"),
                "Verified Facts: Candidate completed internships at AlphaTech and BetaLabs and holds B.Tech, Class XII, and Class X records. AI Assessment: Strong entry-level Java fit; cloud/DevOps is not demonstrated in the resume."
        );

        when(resumeRepository.findById(7L)).thenReturn(Optional.of(resume));
        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class))).thenReturn(expected);

        ResumeAnalysisDTO actual = resumeAIService.analyzeResume(7L);

        assertThat(actual.education()).hasSize(3);
        assertThat(actual.experience()).hasSize(2);
        assertThat(actual.improvementAreas())
                .containsExactly("Cloud and DevOps deployment experience is not demonstrated in the resume");

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPromptCaptor.capture());
        assertThat(userPromptCaptor.getValue())
                .contains("AlphaTech")
                .contains("BetaLabs")
                .contains("Class XII")
                .contains("Class X");
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyzeResume_handlesMissingExperienceAndMissingEducationWithoutInventingRecords() {
        String projectsOnlyResume = """
                SKILLS
                Java, Spring Boot, PostgreSQL

                PROJECTS
                TaskTracker: Built a RESTful task management backend with Spring Boot and PostgreSQL.
                """;

        Resume resume = new Resume("Candidate", "c@example.com", "cv.pdf", "u.pdf", "application/pdf", 512L);
        resume.setId(8L);
        resume.setExtractedText(projectsOnlyResume);

        ResumeAnalysisDTO expected = new ResumeAnalysisDTO(
                "Self-taught or project-focused Java developer with Spring Boot and PostgreSQL skills.",
                List.of("Java", "Spring Boot", "PostgreSQL"),
                List.of(),
                List.of(),
                List.of("TaskTracker: Built a RESTful task management backend with Spring Boot and PostgreSQL."),
                List.of("Demonstrated backend project implementation with Spring Boot and PostgreSQL"),
                List.of(
                        "Formal work or internship experience is not demonstrated in the resume",
                        "Education background is not included in the resume",
                        "Cloud and DevOps tooling is not demonstrated in the resume"
                ),
                List.of("Entry-Level Java Backend Developer", "Backend Developer Intern"),
                "Verified Facts: Resume demonstrates Java, Spring Boot, and PostgreSQL via TaskTracker, with no stated work experience or education records. AI Assessment: Suitable for internships or entry-level backend screening once background details are verified."
        );

        when(resumeRepository.findById(8L)).thenReturn(Optional.of(resume));
        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class))).thenReturn(expected);

        ResumeAnalysisDTO actual = resumeAIService.analyzeResume(8L);

        assertThat(actual.experience()).isEmpty();
        assertThat(actual.education()).isEmpty();
        assertThat(actual.projects()).hasSize(1);
        assertThat(actual.improvementAreas())
                .anySatisfy(area -> assertThat(area).contains("not demonstrated in the resume"));
        assertThat(actual.overallAssessment()).contains("no stated work experience or education records");
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyzeResume_handlesMalformedJsonGracefully() {
        BeanOutputConverter<ResumeAnalysisDTO> converter = new BeanOutputConverter<>(ResumeAnalysisDTO.class);
        String malformedJson = """
                {
                  "candidateOverview": "Overview",
                  "technicalSkills": ["Java", "Spring Boot"
                }
                """;

        RuntimeException conversionException;
        try {
            converter.convert(malformedJson);
            throw new AssertionError("Expected malformed JSON to fail conversion");
        } catch (RuntimeException ex) {
            conversionException = ex;
        }

        Resume resume = new Resume("A", "a@example.com", "r.pdf", "u.pdf", "application/pdf", 100L);
        resume.setId(6L);
        resume.setExtractedText("Sample resume text");
        when(resumeRepository.findById(6L)).thenReturn(Optional.of(resume));
        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class)))
                .thenThrow(conversionException);

        assertThatThrownBy(() -> resumeAIService.analyzeResume(6L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("malformed JSON");
    }

    @Test
    void analyzeResume_throwsEntityNotFoundWhenResumeMissing() {
        when(resumeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resumeAIService.analyzeResume(99L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("99");

        verifyNoInteractions(chatClient);
    }

    @Test
    void analyzeResume_throwsIllegalArgumentWhenExtractedTextMissing() {
        Resume resume = new Resume("A", "a@example.com", "r.pdf", "u.pdf", "application/pdf", 100L);
        resume.setId(3L);
        resume.setExtractedText("   ");
        when(resumeRepository.findById(3L)).thenReturn(Optional.of(resume));

        assertThatThrownBy(() -> resumeAIService.analyzeResume(3L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("extracted text");

        verifyNoInteractions(chatClient);
    }

    @Test
    void analyzeResume_throwsIllegalArgumentWhenIdInvalid() {
        assertThatThrownBy(() -> resumeAIService.analyzeResume(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
        assertThatThrownBy(() -> resumeAIService.analyzeResume(0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");

        verifyNoInteractions(resumeRepository);
        verifyNoInteractions(chatClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyzeResume_throwsIllegalStateWhenAiCallFailsOrReturnsNull() {
        Resume resume = new Resume("A", "a@example.com", "r.pdf", "u.pdf", "application/pdf", 100L);
        resume.setId(4L);
        resume.setExtractedText("Sample resume text");
        when(resumeRepository.findById(4L)).thenReturn(Optional.of(resume));
        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class))).thenReturn(null);

        assertThatThrownBy(() -> resumeAIService.analyzeResume(4L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("empty");

        when(callResponseSpec.entity(eq(ResumeAnalysisDTO.class), any(Consumer.class)))
                .thenThrow(new RuntimeException("Connection refused"));
        assertThatThrownBy(() -> resumeAIService.analyzeResume(4L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Ollama AI");
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void analyzeResume_blocksCandidateAccessingAnotherCandidatesResume() {
        Resume otherResume = new Resume("Owner", "owner@example.com", "r.pdf", "u.pdf", "application/pdf", 100L);
        otherResume.setId(55L);
        otherResume.setExtractedText("Java Spring Boot");
        when(resumeRepository.findById(55L)).thenReturn(Optional.of(otherResume));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "intruder@example.com", null, List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))
        ));

        assertThatThrownBy(() -> resumeAIService.analyzeResume(55L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("permission");

        verifyNoInteractions(chatClient);
    }
}
