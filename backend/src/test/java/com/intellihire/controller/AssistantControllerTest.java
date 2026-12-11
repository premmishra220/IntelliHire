package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.AssistantChatRequestDTO;
import com.intellihire.dto.AssistantChatResponseDTO;
import com.intellihire.dto.AssistantHealthResponseDTO;
import com.intellihire.dto.AssistantSearchRequestDTO;
import com.intellihire.dto.AssistantSearchResponseDTO;
import com.intellihire.dto.AssistantSourceDTO;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.RagAssistantService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class AssistantControllerTest {

    private RagAssistantService ragAssistantService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ragAssistantService = mock(RagAssistantService.class);
        AssistantController controller = new AssistantController(ragAssistantService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void chatSearchAndHealthEndpoints_return200() throws Exception {
        AssistantSourceDTO src = new AssistantSourceDTO(
                EmbeddingSourceType.RESUME, 12L, 7L, "prem_cv.pdf", 0, 0.89, "Java 21 Spring Boot microservices"
        );
        AssistantChatResponseDTO chatResponse = new AssistantChatResponseDTO(
                "Based on [RESUME #12], the candidate demonstrates Java 21 and Spring Boot.",
                List.of(src),
                "llama3.2:3b",
                1,
                true,
                "conv-123"
        );
        AssistantSearchResponseDTO searchResponse = new AssistantSearchResponseDTO(
                "Java Spring Boot", 1, List.of(src)
        );
        AssistantHealthResponseDTO healthResponse = new AssistantHealthResponseDTO(
                "UP", "llama3.2:3b", "nomic-embed-text", 10L, 6L, 4L, true
        );

        when(ragAssistantService.chat(eq("rec@acme.com"), any(AssistantChatRequestDTO.class)))
                .thenReturn(chatResponse);
        when(ragAssistantService.search(eq("rec@acme.com"), any(AssistantSearchRequestDTO.class)))
                .thenReturn(searchResponse);
        when(ragAssistantService.getHealth()).thenReturn(healthResponse);

        mockMvc.perform(post("/api/assistant/chat")
                        .principal(auth("rec@acme.com", "ROLE_RECRUITER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Find candidates suitable for Java Spring Boot\",\"topK\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(chatResponse.answer()))
                .andExpect(jsonPath("$.model").value("llama3.2:3b"))
                .andExpect(jsonPath("$.retrievedChunks").value(1))
                .andExpect(jsonPath("$.sources[0].sourceId").value(12))
                .andExpect(jsonPath("$.sources[0].embeddingVector").doesNotExist());

        mockMvc.perform(post("/api/assistant/search")
                        .principal(auth("rec@acme.com", "ROLE_RECRUITER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Java Spring Boot\",\"topK\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retrievedChunks").value(1))
                .andExpect(jsonPath("$.sources[0].title").value("prem_cv.pdf"));

        mockMvc.perform(get("/api/assistant/health")
                        .principal(auth("rec@acme.com", "ROLE_RECRUITER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.chatModel").value("llama3.2:3b"))
                .andExpect(jsonPath("$.embeddingModel").value("nomic-embed-text"));
    }

    @Test
    void validationSecurityAndAiErrors_mapToProperHttpStatuses() throws Exception {
        // Blank question -> 400
        mockMvc.perform(post("/api/assistant/chat")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"   \",\"topK\":5}"))
                .andExpect(status().isBadRequest());

        // Invalid topK (> 20) -> 400
        mockMvc.perform(post("/api/assistant/chat")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Find Java\",\"topK\":25}"))
                .andExpect(status().isBadRequest());

        // AccessDenied -> 403
        when(ragAssistantService.chat(eq("prem@example.com"), any(AssistantChatRequestDTO.class)))
                .thenThrow(new AccessDeniedException("Candidates cannot access another candidate's resume"));
        mockMvc.perform(post("/api/assistant/chat")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Summarize\",\"resumeId\":99,\"topK\":5}"))
                .andExpect(status().isForbidden());

        // Ollama unavailable -> 500
        when(ragAssistantService.chat(eq("admin@intellihire.com"), any(AssistantChatRequestDTO.class)))
                .thenThrow(new IllegalStateException("Ollama AI service is unavailable"));
        mockMvc.perform(post("/api/assistant/chat")
                        .principal(auth("admin@intellihire.com", "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Find Java\",\"topK\":5}"))
                .andExpect(status().isInternalServerError());
    }

    private Authentication auth(String email, String role) {
        return new UsernamePasswordAuthenticationToken(email, null, List.of(new SimpleGrantedAuthority(role)));
    }
}
