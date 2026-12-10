package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.CandidateApplicationStatsDTO;
import com.intellihire.dto.CandidateDashboardDTO;
import com.intellihire.dto.CandidateProfileRequestDTO;
import com.intellihire.dto.CandidateProfileSummaryDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.CandidateDashboardService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class CandidateDashboardControllerTest {

    private CandidateDashboardService dashboardService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        dashboardService = mock(CandidateDashboardService.class);
        CandidateDashboardController controller = new CandidateDashboardController(dashboardService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createMyProfile_returns201Or400OnValidationError() throws Exception {
        CandidateResponseDTO response = new CandidateResponseDTO(
                1L, "Prem Mishra", "prem@example.com", "+91 9876543210", "Pune", "1 year", "Java Dev", "B.Tech",
                LocalDateTime.now(), List.of()
        );
        when(dashboardService.createMyProfile(eq("prem@example.com"), any(CandidateProfileRequestDTO.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/candidates/profile")
                        .principal(candidateAuth("prem@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Prem Mishra",
                                  "phone": "+91 9876543210",
                                  "location": "Pune",
                                  "experience": "1 year",
                                  "currentDesignation": "Java Dev",
                                  "education": "B.Tech"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("prem@example.com"));

        mockMvc.perform(post("/api/candidates/profile")
                        .principal(candidateAuth("prem@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"bad\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getAndUpdateMyProfile_return200() throws Exception {
        CandidateResponseDTO response = new CandidateResponseDTO(
                1L, "Prem Mishra", "prem@example.com", null, "Pune", null, null, null, LocalDateTime.now(), List.of()
        );
        when(dashboardService.getMyProfile("prem@example.com")).thenReturn(response);
        when(dashboardService.updateMyProfile(eq("prem@example.com"), any(CandidateProfileRequestDTO.class)))
                .thenReturn(response);

        mockMvc.perform(get("/api/candidates/profile/me").principal(candidateAuth("prem@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Prem Mishra"));

        mockMvc.perform(put("/api/candidates/profile/me")
                        .principal(candidateAuth("prem@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.location").value("Pune"));
    }

    @Test
    void getDashboardAndStats_returnExpectedDtos() throws Exception {
        CandidateProfileSummaryDTO profile = new CandidateProfileSummaryDTO(
                1L, 10L, "Prem Mishra", "prem@example.com", null, "Pune", "1 year", "Java Dev", "B.Tech", LocalDateTime.now()
        );
        CandidateApplicationStatsDTO stats = new CandidateApplicationStatsDTO(4L, 2L, 1L, 1L, 0L, 0L);
        JobApplicationResponseDTO app = new JobApplicationResponseDTO(
                100L, 1L, "Prem Mishra", "prem@example.com", 2L, "Java Dev", "Google", 6L, "cv.pdf",
                ApplicationStatus.SHORTLISTED, LocalDateTime.now(), LocalDateTime.now()
        );
        ResumeSummaryDTO resume = new ResumeSummaryDTO(6L, "cv.pdf", "application/pdf", 1024L, LocalDateTime.now(), true);

        when(dashboardService.getDashboard("prem@example.com"))
                .thenReturn(new CandidateDashboardDTO(profile, stats, List.of(app), List.of(resume)));
        when(dashboardService.getMyApplicationStats("prem@example.com")).thenReturn(stats);

        mockMvc.perform(get("/api/candidates/dashboard").principal(candidateAuth("prem@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.email").value("prem@example.com"))
                .andExpect(jsonPath("$.applicationStats.totalApplications").value(4))
                .andExpect(jsonPath("$.applicationStats.shortlistedCount").value(1))
                .andExpect(jsonPath("$.recentApplications[0].jobTitle").value("Java Dev"))
                .andExpect(jsonPath("$.uploadedResumes[0].originalFileName").value("cv.pdf"));

        mockMvc.perform(get("/api/candidates/dashboard/application-stats").principal(candidateAuth("prem@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApplications").value(4))
                .andExpect(jsonPath("$.appliedCount").value(2));
    }

    @Test
    void getMyApplicationsAndResumes_returnPaginatedDtosAndValidateSortParams() throws Exception {
        JobApplicationResponseDTO app = new JobApplicationResponseDTO(
                100L, 1L, "Prem Mishra", "prem@example.com", 2L, "Java Dev", "Google", 6L, "cv.pdf",
                ApplicationStatus.APPLIED, LocalDateTime.now(), LocalDateTime.now()
        );
        ResumeSummaryDTO resume = new ResumeSummaryDTO(6L, "cv.pdf", "application/pdf", 1024L, LocalDateTime.now(), true);

        when(dashboardService.getMyApplications(eq("prem@example.com"), eq(ApplicationStatus.APPLIED), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(app), 0, 10, 1L, 1, true));
        when(dashboardService.getMyResumes(eq("prem@example.com"), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(resume), 0, 10, 1L, 1, true));

        mockMvc.perform(get("/api/candidates/dashboard/applications")
                        .principal(candidateAuth("prem@example.com"))
                        .param("status", "APPLIED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("APPLIED"));

        mockMvc.perform(get("/api/candidates/dashboard/resumes")
                        .principal(candidateAuth("prem@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].originalFileName").value("cv.pdf"));

        mockMvc.perform(get("/api/candidates/dashboard/applications")
                        .principal(candidateAuth("prem@example.com"))
                        .param("sortBy", "invalidField"))
                .andExpect(status().isBadRequest());
    }

    private Authentication candidateAuth(String email) {
        return new UsernamePasswordAuthenticationToken(
                email,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))
        );
    }
}
