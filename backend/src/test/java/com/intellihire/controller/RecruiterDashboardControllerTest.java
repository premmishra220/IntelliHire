package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterDashboardDTO;
import com.intellihire.dto.RecruiterDashboardStatsDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.JobDescription;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.RecruiterDashboardService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class RecruiterDashboardControllerTest {

    private RecruiterDashboardService dashboardService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        dashboardService = mock(RecruiterDashboardService.class);
        RecruiterDashboardController controller = new RecruiterDashboardController(dashboardService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void dashboardAndStatisticsEndpoints_return200() throws Exception {
        RecruiterResponseDTO profile = new RecruiterResponseDTO(
                1L, 10L, "Rec User", "rec@acme.com", "Acme Hiring",
                null, null, "Tech", "Pune", "Lead Recruiter", null,
                LocalDateTime.now(), LocalDateTime.now()
        );
        RecruiterDashboardStatsDTO stats = new RecruiterDashboardStatsDTO(4L, 3L, 12L, 3L, 2L, 1L, 2L);
        JobDescriptionResponseDTO job = new JobDescriptionResponseDTO(
                20L, 1L, "Java Engineer", "Acme Hiring", "Build APIs", "Java, Spring Boot",
                "2 yrs", "Pune", "FULL_TIME", LocalDateTime.now(), true
        );
        JobApplicationResponseDTO app = new JobApplicationResponseDTO(
                30L, 50L, "Prem Mishra", "prem@example.com", 20L, "Java Engineer",
                "Acme Hiring", 70L, "cv.pdf", ApplicationStatus.SHORTLISTED, LocalDateTime.now(), LocalDateTime.now()
        );
        RecruiterDashboardDTO dashboard = new RecruiterDashboardDTO(profile, stats, List.of(job), List.of(app));

        when(dashboardService.getDashboard("rec@acme.com")).thenReturn(dashboard);
        when(dashboardService.getDashboardStatistics("rec@acme.com")).thenReturn(stats);
        when(dashboardService.getRecentApplications("rec@acme.com", 5)).thenReturn(List.of(app));

        mockMvc.perform(get("/api/recruiters/dashboard").principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.companyName").value("Acme Hiring"))
                .andExpect(jsonPath("$.statistics.totalJobs").value(4))
                .andExpect(jsonPath("$.statistics.activeJobs").value(3))
                .andExpect(jsonPath("$.recentJobs[0].active").value(true))
                .andExpect(jsonPath("$.recentApplications[0].status").value("SHORTLISTED"));

        mockMvc.perform(get("/api/recruiters/dashboard/statistics").principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewCount").value(2));

        mockMvc.perform(get("/api/recruiters/dashboard/recent-applications").principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(30));
    }

    @Test
    void dashboardJobsAndApplications_returnPaginated200AndRejectBadSortParams() throws Exception {
        JobDescriptionResponseDTO job = new JobDescriptionResponseDTO(
                20L, 1L, "Java Engineer", "Acme Hiring", "Build APIs", "Java",
                "2 yrs", "Pune", "FULL_TIME", LocalDateTime.now(), true
        );
        JobApplicationResponseDTO app = new JobApplicationResponseDTO(
                30L, 50L, "Prem Mishra", "prem@example.com", 20L, "Java Engineer",
                "Acme Hiring", 70L, "cv.pdf", ApplicationStatus.INTERVIEW, LocalDateTime.now(), LocalDateTime.now()
        );

        when(dashboardService.getDashboardJobs(
                eq("rec@acme.com"), eq("Java"), eq(true), eq("Pune"), any(Pageable.class)
        )).thenReturn(new PagedResponseDTO<>(List.of(job), 0, 10, 1, 1, true));

        when(dashboardService.getDashboardApplications(
                eq("rec@acme.com"), eq(ApplicationStatus.INTERVIEW), eq(20L), any(Pageable.class)
        )).thenReturn(new PagedResponseDTO<>(List.of(app), 0, 10, 1, 1, true));

        mockMvc.perform(get("/api/recruiters/dashboard/jobs")
                        .principal(recruiterAuth("rec@acme.com"))
                        .param("keyword", "Java")
                        .param("active", "true")
                        .param("location", "Pune"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].jobTitle").value("Java Engineer"));

        mockMvc.perform(get("/api/recruiters/dashboard/applications")
                        .principal(recruiterAuth("rec@acme.com"))
                        .param("status", "INTERVIEW")
                        .param("jobId", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("INTERVIEW"));

        mockMvc.perform(get("/api/recruiters/dashboard/jobs")
                        .principal(recruiterAuth("rec@acme.com"))
                        .param("sortBy", "invalidField"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/recruiters/dashboard/applications")
                        .principal(recruiterAuth("rec@acme.com"))
                        .param("sortDir", "sideways"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void recruiterJobCrudAndStatusToggle_returnExpectedResponses() throws Exception {
        JobDescriptionResponseDTO activeJob = new JobDescriptionResponseDTO(
                20L, 1L, "Java Engineer", "Acme Hiring", "Build APIs", "Java",
                "2 yrs", "Pune", "FULL_TIME", LocalDateTime.now(), true
        );
        JobDescriptionResponseDTO inactiveJob = new JobDescriptionResponseDTO(
                20L, 1L, "Java Engineer", "Acme Hiring", "Build APIs", "Java",
                "2 yrs", "Pune", "FULL_TIME", LocalDateTime.now(), false
        );

        when(dashboardService.createMyJob(eq("rec@acme.com"), any(JobDescription.class))).thenReturn(activeJob);
        when(dashboardService.getMyJobById("rec@acme.com", 20L)).thenReturn(activeJob);
        when(dashboardService.updateMyJob(eq("rec@acme.com"), eq(20L), any(JobDescription.class))).thenReturn(activeJob);
        when(dashboardService.updateMyJobStatus(eq("rec@acme.com"), eq(20L), any(JobStatusUpdateDTO.class)))
                .thenReturn(inactiveJob);
        doNothing().when(dashboardService).deleteMyJob("rec@acme.com", 20L);

        mockMvc.perform(post("/api/recruiters/jobs")
                        .principal(recruiterAuth("rec@acme.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Java Engineer",
                                  "jobDescription": "Build APIs",
                                  "requiredSkills": "Java"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/recruiters/jobs/20").principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20));

        mockMvc.perform(put("/api/recruiters/jobs/20")
                        .principal(recruiterAuth("rec@acme.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Java Engineer",
                                  "jobDescription": "Updated APIs"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20));

        mockMvc.perform(patch("/api/recruiters/jobs/20/status")
                        .principal(recruiterAuth("rec@acme.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(put("/api/recruiters/jobs/20/status")
                        .principal(recruiterAuth("rec@acme.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/recruiters/jobs/20").principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isNoContent());
        verify(dashboardService).deleteMyJob("rec@acme.com", 20L);
    }

    @Test
    void recruiterApplicationCandidateAndStatusEndpoints_enforceValidationAndErrors() throws Exception {
        CandidateResponseDTO candidate = new CandidateResponseDTO(
                50L, "Prem Mishra", "prem@example.com", null, "Pune", "2 yrs", "Java Dev", "B.Tech",
                LocalDateTime.now(), List.of(new ResumeSummaryDTO(70L, "cv.pdf", "application/pdf", 1024L, LocalDateTime.now(), true))
        );
        JobApplicationResponseDTO updatedApp = new JobApplicationResponseDTO(
                30L, 50L, "Prem Mishra", "prem@example.com", 20L, "Java Engineer",
                "Acme Hiring", 70L, "cv.pdf", ApplicationStatus.SHORTLISTED, LocalDateTime.now(), LocalDateTime.now()
        );

        when(dashboardService.getApplicantCandidateDetails("rec@acme.com", 30L)).thenReturn(candidate);
        when(dashboardService.updateApplicationStatus(eq("rec@acme.com"), eq(30L), any(ApplicationStatusUpdateDTO.class)))
                .thenReturn(updatedApp);
        when(dashboardService.getApplicantCandidateDetails("rec@acme.com", 99L))
                .thenThrow(new AccessDeniedException("Forbidden"));

        mockMvc.perform(get("/api/recruiters/applications/30/candidate").principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Prem Mishra"))
                .andExpect(jsonPath("$.resumes[0].originalFileName").value("cv.pdf"));

        mockMvc.perform(put("/api/recruiters/applications/30/status")
                        .principal(recruiterAuth("rec@acme.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        mockMvc.perform(patch("/api/recruiters/applications/30/status")
                        .principal(recruiterAuth("rec@acme.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/recruiters/applications/99/candidate").principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isForbidden());
    }

    private Authentication recruiterAuth(String email) {
        return new UsernamePasswordAuthenticationToken(
                email,
                "N/A",
                List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
        );
    }
}
