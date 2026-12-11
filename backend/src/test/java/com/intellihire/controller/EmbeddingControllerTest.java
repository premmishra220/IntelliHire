package com.intellihire.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.EmbeddingSyncStatusDTO;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.EmbeddingService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class EmbeddingControllerTest {

    private EmbeddingService embeddingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        embeddingService = mock(EmbeddingService.class);
        EmbeddingController controller = new EmbeddingController(embeddingService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void syncAndStatusEndpoints_returnMetadataWithoutVectors() throws Exception {
        EmbeddingSyncStatusDTO resumeStatus = new EmbeddingSyncStatusDTO(
                EmbeddingSourceType.RESUME, 12L, 7L, true, 2, 768,
                "nomic-embed-text", "abc123", LocalDateTime.now()
        );
        EmbeddingSyncStatusDTO jobStatus = new EmbeddingSyncStatusDTO(
                EmbeddingSourceType.JOB, 5L, null, true, 1, 768,
                "nomic-embed-text", "def456", LocalDateTime.now()
        );

        when(embeddingService.syncResumeEmbeddingsById("prem@example.com", 12L)).thenReturn(resumeStatus);
        when(embeddingService.syncJobEmbeddingsById("rec@acme.com", 5L)).thenReturn(jobStatus);
        when(embeddingService.getEmbeddingStatus("rec@acme.com", EmbeddingSourceType.JOB, 5L)).thenReturn(jobStatus);

        mockMvc.perform(post("/api/embeddings/resumes/12/sync")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceType").value("RESUME"))
                .andExpect(jsonPath("$.chunkCount").value(2))
                .andExpect(jsonPath("$.dimensions").value(768))
                .andExpect(jsonPath("$.embeddingVector").doesNotExist());

        mockMvc.perform(post("/api/embeddings/jobs/5/sync")
                        .principal(auth("rec@acme.com", "ROLE_RECRUITER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceType").value("JOB"))
                .andExpect(jsonPath("$.embedded").value(true));

        mockMvc.perform(get("/api/embeddings/status")
                        .param("sourceType", "JOB")
                        .param("sourceId", "5")
                        .principal(auth("rec@acme.com", "ROLE_RECRUITER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelName").value("nomic-embed-text"));
    }

    @Test
    void unauthorizedAndModelFailure_returnProperErrorCodes() throws Exception {
        when(embeddingService.syncJobEmbeddingsById("prem@example.com", 5L))
                .thenThrow(new AccessDeniedException("You do not have permission to access job embeddings"));

        mockMvc.perform(post("/api/embeddings/jobs/5/sync")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE")))
                .andExpect(status().isForbidden());

        when(embeddingService.syncResumeEmbeddingsById("prem@example.com", 12L))
                .thenThrow(new IllegalStateException("Failed to generate embeddings with Ollama model 'nomic-embed-text'"));

        mockMvc.perform(post("/api/embeddings/resumes/12/sync")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE")))
                .andExpect(status().isInternalServerError());
    }

    private Authentication auth(String email, String role) {
        return new UsernamePasswordAuthenticationToken(email, null, List.of(new SimpleGrantedAuthority(role)));
    }
}
