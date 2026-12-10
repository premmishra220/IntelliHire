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

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.JobApplicationRequestDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.JobApplicationService;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class JobApplicationControllerTest {

    private JobApplicationService jobApplicationService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jobApplicationService = mock(JobApplicationService.class);
        JobApplicationController controller = new JobApplicationController(jobApplicationService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createApplication_returns201Created() throws Exception {
        JobApplicationResponseDTO created = sampleResponse(10L, ApplicationStatus.APPLIED);
        when(jobApplicationService.createApplication(any(JobApplicationRequestDTO.class))).thenReturn(created);

        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "candidateId": 1,
                                  "jobId": 2,
                                  "resumeId": 6
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.candidateId").value(1))
                .andExpect(jsonPath("$.jobId").value(2))
                .andExpect(jsonPath("$.resumeId").value(6))
                .andExpect(jsonPath("$.status").value("APPLIED"));
    }

    @Test
    void createApplication_returns400OnInvalidPayloadOrDuplicateApplication() throws Exception {
        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "candidateId": 0,
                                  "jobId": 2
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        when(jobApplicationService.createApplication(any(JobApplicationRequestDTO.class)))
                .thenThrow(new IllegalArgumentException("Candidate with id 1 has already applied for job id 2"));

        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "candidateId": 1,
                                  "jobId": 2,
                                  "resumeId": 6
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Candidate with id 1 has already applied for job id 2"));
    }

    @Test
    void getEndpoints_returnApplicationsOr404() throws Exception {
        JobApplicationResponseDTO app = sampleResponse(10L, ApplicationStatus.APPLIED);
        when(jobApplicationService.getAllApplications()).thenReturn(List.of(app));
        when(jobApplicationService.getApplicationById(10L)).thenReturn(app);
        when(jobApplicationService.getApplicationsByCandidate(1L)).thenReturn(List.of(app));
        when(jobApplicationService.getApplicationsByJob(2L)).thenReturn(List.of(app));
        when(jobApplicationService.getApplicationById(99L))
                .thenThrow(new EntityNotFoundException("Job application not found with id: 99"));

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(10));

        mockMvc.perform(get("/api/applications/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateName").value("Prem Mishra"));

        mockMvc.perform(get("/api/applications/candidate/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateId").value(1));

        mockMvc.perform(get("/api/applications/job/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobId").value(2));

        mockMvc.perform(get("/api/applications/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateStatus_returnsUpdatedStatusOr400OnInvalidEnum() throws Exception {
        JobApplicationResponseDTO updated = sampleResponse(10L, ApplicationStatus.SHORTLISTED);
        when(jobApplicationService.updateApplicationStatus(eq(10L), any(ApplicationStatusUpdateDTO.class)))
                .thenReturn(updated);

        mockMvc.perform(put("/api/applications/10/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "SHORTLISTED"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        mockMvc.perform(put("/api/applications/10/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "UNKNOWN_STATUS"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void deleteApplication_returns204Or404() throws Exception {
        doNothing().when(jobApplicationService).deleteApplication(10L);
        doThrow(new EntityNotFoundException("Job application not found with id: 99"))
                .when(jobApplicationService).deleteApplication(99L);

        mockMvc.perform(delete("/api/applications/10"))
                .andExpect(status().isNoContent());
        verify(jobApplicationService).deleteApplication(10L);

        mockMvc.perform(delete("/api/applications/99"))
                .andExpect(status().isNotFound());
    }

    private JobApplicationResponseDTO sampleResponse(Long id, ApplicationStatus status) {
        LocalDateTime now = LocalDateTime.of(2026, 12, 10, 21, 25);
        return new JobApplicationResponseDTO(
                id,
                1L,
                "Prem Mishra",
                "prem@example.com",
                2L,
                "Java Backend Developer",
                "Google",
                6L,
                "Prem_Resume.pdf",
                status,
                now,
                now
        );
    }
}
