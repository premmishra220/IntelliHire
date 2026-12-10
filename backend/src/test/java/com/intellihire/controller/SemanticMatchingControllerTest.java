package com.intellihire.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.SemanticMatchDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.SemanticMatchingService;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SemanticMatchingControllerTest {

    private SemanticMatchingService semanticMatchingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        semanticMatchingService = mock(SemanticMatchingService.class);
        SemanticMatchingController controller = new SemanticMatchingController(semanticMatchingService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void matchResumeWithJobSemantically_returnsSemanticMatchJson() throws Exception {
        SemanticMatchDTO result = new SemanticMatchDTO(
                84.5,
                List.of("Backend Intern at TechCorp using Java 21 and Spring Boot"),
                List.of("Java 21", "Spring Boot", "MySQL"),
                List.of("Docker"),
                "Candidate demonstrates strong backend alignment; Docker is not demonstrated."
        );
        when(semanticMatchingService.evaluateSemanticMatch(1L, 2L)).thenReturn(result);

        mockMvc.perform(post("/api/matching/semantic/resume/1/job/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.semanticMatchScore").value(84.5))
                .andExpect(jsonPath("$.relevantExperience[0]").value("Backend Intern at TechCorp using Java 21 and Spring Boot"))
                .andExpect(jsonPath("$.matchingStrengths[0]").value("Java 21"))
                .andExpect(jsonPath("$.skillGaps[0]").value("Docker"))
                .andExpect(jsonPath("$.explanation").value("Candidate demonstrates strong backend alignment; Docker is not demonstrated."));

        verify(semanticMatchingService).evaluateSemanticMatch(1L, 2L);
    }

    @Test
    void matchResumeWithJobSemantically_returns404WhenResumeOrJobMissing() throws Exception {
        when(semanticMatchingService.evaluateSemanticMatch(99L, 2L))
                .thenThrow(new EntityNotFoundException("Resume not found with id: 99"));

        mockMvc.perform(post("/api/matching/semantic/resume/99/job/2"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Resume not found with id: 99"));
    }

    @Test
    void matchResumeWithJobSemantically_returns400WhenIdsOrInputsInvalid() throws Exception {
        when(semanticMatchingService.evaluateSemanticMatch(0L, 2L))
                .thenThrow(new IllegalArgumentException("Resume ID must be a positive number"));

        mockMvc.perform(post("/api/matching/semantic/resume/0/job/2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Resume ID must be a positive number"));
    }

    @Test
    void matchResumeWithJobSemantically_returns500WhenAiFails() throws Exception {
        when(semanticMatchingService.evaluateSemanticMatch(1L, 2L))
                .thenThrow(new IllegalStateException("Failed to evaluate semantic match with Ollama AI: Connection refused"));

        mockMvc.perform(post("/api/matching/semantic/resume/1/job/2"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("Failed to evaluate semantic match with Ollama AI: Connection refused"));
    }
}
