package com.intellihire.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.ResumeAnalysisDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.ResumeAIService;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ResumeAIControllerTest {

    private ResumeAIService resumeAIService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        resumeAIService = mock(ResumeAIService.class);
        ResumeAIController controller = new ResumeAIController(resumeAIService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void analyzeResume_returnsStructuredAnalysisJson() throws Exception {
        ResumeAnalysisDTO analysis = new ResumeAnalysisDTO(
                "Backend engineer experienced with Spring Boot and MySQL.",
                List.of("Java 21", "Spring Boot", "MySQL"),
                List.of("B.Tech in Computer Science"),
                List.of("Software Engineer (3 years)"),
                List.of("AI Recruitment Platform"),
                List.of("Clean REST API design"),
                List.of("Expand cloud deployment experience"),
                List.of("Java Backend Developer"),
                "Well-suited for mid-level Java backend roles."
        );
        when(resumeAIService.analyzeResume(1L)).thenReturn(analysis);

        mockMvc.perform(post("/api/resumes/1/analyze"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateOverview").value("Backend engineer experienced with Spring Boot and MySQL."))
                .andExpect(jsonPath("$.technicalSkills[0]").value("Java 21"))
                .andExpect(jsonPath("$.education[0]").value("B.Tech in Computer Science"))
                .andExpect(jsonPath("$.experience[0]").value("Software Engineer (3 years)"))
                .andExpect(jsonPath("$.projects[0]").value("AI Recruitment Platform"))
                .andExpect(jsonPath("$.strengths[0]").value("Clean REST API design"))
                .andExpect(jsonPath("$.improvementAreas[0]").value("Expand cloud deployment experience"))
                .andExpect(jsonPath("$.suitableJobRoles[0]").value("Java Backend Developer"))
                .andExpect(jsonPath("$.overallAssessment").value("Well-suited for mid-level Java backend roles."));

        verify(resumeAIService).analyzeResume(1L);
    }

    @Test
    void analyzeResume_returnsNotFoundWhenResumeDoesNotExist() throws Exception {
        when(resumeAIService.analyzeResume(99L))
                .thenThrow(new EntityNotFoundException("Resume not found with id: 99"));

        mockMvc.perform(post("/api/resumes/99/analyze"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Resume not found with id: 99"));
    }

    @Test
    void analyzeResume_returnsBadRequestWhenExtractedTextIsEmpty() throws Exception {
        when(resumeAIService.analyzeResume(2L))
                .thenThrow(new IllegalArgumentException("Resume with id 2 does not contain extracted text for AI analysis"));

        mockMvc.perform(post("/api/resumes/2/analyze"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Resume with id 2 does not contain extracted text for AI analysis"));
    }

    @Test
    void analyzeResume_returnsInternalServerErrorWhenAiServiceFails() throws Exception {
        when(resumeAIService.analyzeResume(3L))
                .thenThrow(new IllegalStateException("Failed to analyze resume with Ollama AI: Connection refused"));

        mockMvc.perform(post("/api/resumes/3/analyze"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("Failed to analyze resume with Ollama AI: Connection refused"));
    }
}
