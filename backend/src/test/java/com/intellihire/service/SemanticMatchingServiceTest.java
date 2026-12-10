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
import java.util.List;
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
    private SemanticMatchingService semanticMatchingService;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        semanticMatchingService = new SemanticMatchingService(chatClient);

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
                List.of("Docker containerization is not demonstrated in the resume"),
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
        assertThat(actual.skillGaps()).containsExactly("Docker containerization is not demonstrated in the resume");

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
        SemanticMatchingService serviceFromBuilder = new SemanticMatchingService(builder);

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
}
