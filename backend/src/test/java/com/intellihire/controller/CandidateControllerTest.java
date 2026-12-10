package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.CandidateRequestDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.CandidateService;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class CandidateControllerTest {

    private CandidateService candidateService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        candidateService = mock(CandidateService.class);
        CandidateController controller = new CandidateController(candidateService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createCandidate_returns201Created() throws Exception {
        CandidateResponseDTO response = sampleResponse(1L, "Prem Mishra", "prem@example.com", List.of());
        when(candidateService.createCandidate(any(CandidateRequestDTO.class))).thenReturn(response);

        mockMvc.perform(post("/api/candidates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Prem Mishra",
                                  "email": "prem@example.com",
                                  "phone": "+91 9876543210",
                                  "location": "Pune",
                                  "experience": "Fresher",
                                  "currentDesignation": "Full Stack Intern",
                                  "education": "B.Tech CSE"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.fullName").value("Prem Mishra"))
                .andExpect(jsonPath("$.email").value("prem@example.com"));
    }

    @Test
    void createCandidate_returns400WhenPayloadInvalid() throws Exception {
        mockMvc.perform(post("/api/candidates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "   ",
                                  "email": "not-an-email",
                                  "phone": "abc"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void getAllAndGetById_returnCandidateDtos() throws Exception {
        CandidateResponseDTO c1 = sampleResponse(1L, "Prem Mishra", "prem@example.com", List.of());
        when(candidateService.getAllCandidates()).thenReturn(List.of(c1));
        when(candidateService.getCandidateById(1L)).thenReturn(c1);
        when(candidateService.getCandidateById(99L))
                .thenThrow(new EntityNotFoundException("Candidate not found with id: 99"));

        mockMvc.perform(get("/api/candidates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Prem Mishra"));

        mockMvc.perform(get("/api/candidates/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        mockMvc.perform(get("/api/candidates/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateAndDeleteCandidate_returnExpectedResponses() throws Exception {
        CandidateResponseDTO updated = sampleResponse(1L, "Prem K Mishra", "prem@example.com", List.of());
        when(candidateService.updateCandidate(eq(1L), any(CandidateRequestDTO.class))).thenReturn(updated);
        doNothing().when(candidateService).deleteCandidate(1L);
        doThrow(new EntityNotFoundException("Candidate not found with id: 99"))
                .when(candidateService).deleteCandidate(99L);

        mockMvc.perform(put("/api/candidates/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Prem K Mishra",
                                  "email": "prem@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Prem K Mishra"));

        mockMvc.perform(delete("/api/candidates/1"))
                .andExpect(status().isNoContent());
        verify(candidateService).deleteCandidate(1L);

        mockMvc.perform(delete("/api/candidates/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchEndpoints_returnMatchingCandidates() throws Exception {
        CandidateResponseDTO c1 = sampleResponse(1L, "Prem Mishra", "prem@example.com", List.of());
        when(candidateService.searchByName("Prem")).thenReturn(List.of(c1));
        when(candidateService.searchByEmail("prem@example.com")).thenReturn(c1);
        when(candidateService.searchBySkill("Java")).thenReturn(List.of(c1));

        mockMvc.perform(get("/api/candidates/search/name").param("keyword", "Prem"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName").value("Prem Mishra"));

        mockMvc.perform(get("/api/candidates/search/email").param("email", "prem@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("prem@example.com"));

        mockMvc.perform(get("/api/candidates/search/skill").param("keyword", "Java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1));
    }

    @Test
    void linkListAndUnlinkCandidateResumes_returnExpectedStatuses() throws Exception {
        ResumeSummaryDTO summary = new ResumeSummaryDTO(
                6L, "Prem_Resume.pdf", "application/pdf", 2048L, LocalDateTime.of(2026, 12, 10, 20, 0), true
        );
        CandidateResponseDTO linked = sampleResponse(1L, "Prem Mishra", "prem@example.com", List.of(summary));

        when(candidateService.linkResumeToCandidate(1L, 6L)).thenReturn(linked);
        when(candidateService.getResumesForCandidate(1L)).thenReturn(List.of(summary));
        doNothing().when(candidateService).unlinkResumeFromCandidate(1L, 6L);

        mockMvc.perform(post("/api/candidates/1/resumes/6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumes[0].id").value(6))
                .andExpect(jsonPath("$.resumes[0].originalFileName").value("Prem_Resume.pdf"));

        mockMvc.perform(get("/api/candidates/1/resumes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].originalFileName").value("Prem_Resume.pdf"));

        mockMvc.perform(delete("/api/candidates/1/resumes/6"))
                .andExpect(status().isNoContent());
        verify(candidateService).unlinkResumeFromCandidate(1L, 6L);
    }

    private CandidateResponseDTO sampleResponse(
            Long id,
            String fullName,
            String email,
            List<ResumeSummaryDTO> resumes
    ) {
        return new CandidateResponseDTO(
                id,
                fullName,
                email,
                "+91 9876543210",
                "Pune",
                "Fresher",
                "Backend Developer",
                "B.Tech CSE",
                LocalDateTime.of(2026, 12, 10, 21, 0),
                resumes
        );
    }
}
