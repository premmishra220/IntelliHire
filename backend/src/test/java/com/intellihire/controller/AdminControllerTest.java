package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.AdminApplicationStatsDTO;
import com.intellihire.dto.AdminDashboardDTO;
import com.intellihire.dto.AdminDashboardStatsDTO;
import com.intellihire.dto.AdminJobActivityDTO;
import com.intellihire.dto.CandidateRankingDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.UserRoleUpdateDTO;
import com.intellihire.dto.UserStatusUpdateDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Role;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.AdminService;
import com.intellihire.service.CandidateRankingService;
import jakarta.persistence.EntityNotFoundException;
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

class AdminControllerTest {

    private AdminService adminService;
    private CandidateRankingService candidateRankingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        adminService = mock(AdminService.class);
        candidateRankingService = mock(CandidateRankingService.class);
        AdminController controller = new AdminController(adminService, candidateRankingService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void dashboardEndpoints_return200() throws Exception {
        AdminDashboardStatsDTO stats = new AdminDashboardStatsDTO(
                10, 9, 1, 3, 6, 6, 3, 8, 5, 4, 1, 12, 5, 3, 2, 1, 1
        );
        UserResponseDTO user = new UserResponseDTO(
                2L, "Prem Mishra", "prem@example.com", Role.CANDIDATE, true, LocalDateTime.now()
        );
        JobApplicationResponseDTO app = new JobApplicationResponseDTO(
                30L, 40L, "Prem Mishra", "prem@example.com", 20L, "Java Engineer",
                "Acme", 70L, "cv.pdf", ApplicationStatus.APPLIED, LocalDateTime.now(), LocalDateTime.now()
        );
        JobDescriptionResponseDTO job = new JobDescriptionResponseDTO(
                20L, 10L, "Java Engineer", "Acme", "Build APIs", "Java", "2 yrs",
                "Pune", "FULL_TIME", LocalDateTime.now(), true
        );
        AdminDashboardDTO dashboard = new AdminDashboardDTO(stats, List.of(user), List.of(app), List.of(job));

        when(adminService.getDashboard()).thenReturn(dashboard);
        when(adminService.getDashboardStatistics()).thenReturn(stats);
        when(adminService.getRecentUsers(5)).thenReturn(List.of(user));
        when(adminService.getRecentApplications(5)).thenReturn(List.of(app));

        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statistics.totalUsers").value(10))
                .andExpect(jsonPath("$.recentUsers[0].email").value("prem@example.com"))
                .andExpect(jsonPath("$.recentUsers[0].password").doesNotExist());

        mockMvc.perform(get("/api/admin/dashboard/statistics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeJobs").value(4));

        mockMvc.perform(get("/api/admin/dashboard/recent-users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(2));

        mockMvc.perform(get("/api/admin/dashboard/recent-applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(30));
    }

    @Test
    void userManagementEndpoints_return200AndEnforceValidation() throws Exception {
        UserResponseDTO user = new UserResponseDTO(
                2L, "Cand User", "cand@example.com", Role.CANDIDATE, true, LocalDateTime.now()
        );
        UserResponseDTO disabledUser = new UserResponseDTO(
                2L, "Cand User", "cand@example.com", Role.CANDIDATE, false, LocalDateTime.now()
        );
        UserResponseDTO promotedUser = new UserResponseDTO(
                2L, "Cand User", "cand@example.com", Role.RECRUITER, false, LocalDateTime.now()
        );

        when(adminService.getUsers(eq("cand"), eq(Role.CANDIDATE), eq(true), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(user), 0, 10, 1, 1, true));
        when(adminService.getUserById(2L)).thenReturn(user);
        when(adminService.updateUserStatus(eq("admin@intellihire.com"), eq(2L), any(UserStatusUpdateDTO.class)))
                .thenReturn(disabledUser);
        when(adminService.updateUserStatus(eq("admin@intellihire.com"), eq(1L), any(UserStatusUpdateDTO.class)))
                .thenThrow(new IllegalArgumentException("Administrators cannot disable their own account"));
        when(adminService.updateUserRole(eq("admin@intellihire.com"), eq(2L), any(UserRoleUpdateDTO.class)))
                .thenReturn(promotedUser);

        mockMvc.perform(get("/api/admin/users")
                        .param("keyword", "cand")
                        .param("role", "CANDIDATE")
                        .param("enabled", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/admin/users/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("cand@example.com"));

        mockMvc.perform(put("/api/admin/users/2/status")
                        .principal(adminAuth("admin@intellihire.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(put("/api/admin/users/1/status")
                        .principal(adminAuth("admin@intellihire.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/users/2/role")
                        .principal(adminAuth("admin@intellihire.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"RECRUITER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECRUITER"));

        mockMvc.perform(put("/api/admin/users/2/role")
                        .principal(adminAuth("admin@intellihire.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/users").param("sortBy", "password"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void candidateRecruiterJobAndApplicationEndpoints_returnExpectedResponses() throws Exception {
        ResumeSummaryDTO resume = new ResumeSummaryDTO(
                70L, "cv.pdf", "application/pdf", 1024L, LocalDateTime.now(), true
        );
        CandidateResponseDTO candidate = new CandidateResponseDTO(
                40L, "Prem Mishra", "prem@example.com", null, "Pune", "2 yrs",
                "Java Dev", "B.Tech", LocalDateTime.now(), List.of(resume)
        );
        RecruiterResponseDTO recruiter = new RecruiterResponseDTO(
                10L, 100L, "Rec", "rec@acme.com", "Acme", null, null,
                "Tech", "Pune", "Lead", null, LocalDateTime.now(), LocalDateTime.now()
        );
        JobDescriptionResponseDTO job = new JobDescriptionResponseDTO(
                20L, 10L, "Java Engineer", "Acme", "Build APIs", "Java", "2 yrs",
                "Pune", "FULL_TIME", LocalDateTime.now(), false
        );
        AdminJobActivityDTO activity = new AdminJobActivityDTO(
                20L, "Java Engineer", "Acme", 10L, "rec@acme.com", "Pune",
                false, LocalDateTime.now(), 6, 3, 2, 0, 1, 0
        );
        JobApplicationResponseDTO application = new JobApplicationResponseDTO(
                30L, 40L, "Prem Mishra", "prem@example.com", 20L, "Java Engineer",
                "Acme", 70L, "cv.pdf", ApplicationStatus.SHORTLISTED, LocalDateTime.now(), LocalDateTime.now()
        );
        AdminApplicationStatsDTO appStats = new AdminApplicationStatsDTO(6, 3, 2, 0, 1, 0);

        when(adminService.getCandidates(eq("Prem"), eq("Pune"), eq("Java"), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(candidate), 0, 10, 1, 1, true));
        when(adminService.getCandidateById(40L)).thenReturn(candidate);
        when(adminService.getCandidateResumes(eq(40L), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(resume), 0, 10, 1, 1, true));

        when(adminService.getRecruiters(eq("Acme"), eq("Tech"), eq("Pune"), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(recruiter), 0, 10, 1, 1, true));
        when(adminService.getRecruiterById("admin@intellihire.com", 10L)).thenReturn(recruiter);
        when(adminService.getRecruiterJobs(eq(10L), eq(null), eq(false), eq(null), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(job), 0, 10, 1, 1, true));

        when(adminService.getJobs(eq(10L), eq("Java"), eq(false), eq("Pune"), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(job), 0, 10, 1, 1, true));
        when(adminService.getJobById(20L)).thenReturn(job);
        when(adminService.updateJobStatus(eq(20L), any(JobStatusUpdateDTO.class))).thenReturn(job);
        when(adminService.monitorJobActivity(eq(null), eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(activity), 0, 10, 1, 1, true));
        when(adminService.getJobActivityById(20L)).thenReturn(activity);

        when(adminService.getApplications(eq(ApplicationStatus.SHORTLISTED), eq(40L), eq(20L), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(application), 0, 10, 1, 1, true));
        when(adminService.getApplicationStatistics()).thenReturn(appStats);

        mockMvc.perform(get("/api/admin/candidates")
                        .param("keyword", "Prem")
                        .param("location", "Pune")
                        .param("skill", "Java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].resumes[0].originalFileName").value("cv.pdf"));
        mockMvc.perform(get("/api/admin/candidates/40"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Prem Mishra"));
        mockMvc.perform(get("/api/admin/candidates/40/resumes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/admin/recruiters")
                        .param("keyword", "Acme")
                        .param("industry", "Tech")
                        .param("location", "Pune"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].companyName").value("Acme"));
        mockMvc.perform(get("/api/admin/recruiters/10").principal(adminAuth("admin@intellihire.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));
        mockMvc.perform(get("/api/admin/recruiters/10/jobs").param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].active").value(false));

        mockMvc.perform(get("/api/admin/jobs")
                        .param("recruiterId", "10")
                        .param("keyword", "Java")
                        .param("active", "false")
                        .param("location", "Pune"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(20));
        mockMvc.perform(get("/api/admin/jobs/20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("Java Engineer"));
        mockMvc.perform(patch("/api/admin/jobs/20/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/admin/jobs/activity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].totalApplications").value(6));
        mockMvc.perform(get("/api/admin/jobs/20/activity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedCount").value(1));

        mockMvc.perform(get("/api/admin/applications")
                        .param("status", "SHORTLISTED")
                        .param("candidateId", "40")
                        .param("jobId", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("SHORTLISTED"));
        mockMvc.perform(get("/api/admin/applications/statistics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortlistedCount").value(2));
    }

    @Test
    void invalidIdsInvalidRolesAndSelfDemotion_return400Or404() throws Exception {
        when(adminService.getUserById(0L)).thenThrow(new IllegalArgumentException("User ID must be a positive number"));
        when(adminService.getUserById(999L)).thenThrow(new EntityNotFoundException("User not found with id: 999"));
        when(adminService.updateUserRole(eq("admin@intellihire.com"), eq(1L), any(UserRoleUpdateDTO.class)))
                .thenThrow(new IllegalArgumentException("Administrators cannot demote or change their own ADMIN role"));
        when(adminService.getCandidateResumes(eq(0L), any(Pageable.class)))
                .thenThrow(new IllegalArgumentException("Candidate ID must be a positive number"));
        when(adminService.getRecruiterJobs(eq(-1L), eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenThrow(new IllegalArgumentException("Recruiter ID must be a positive number"));
        when(adminService.updateJobStatus(eq(-1L), any(JobStatusUpdateDTO.class)))
                .thenThrow(new IllegalArgumentException("Job ID must be a positive number"));
        when(adminService.getJobActivityById(999L))
                .thenThrow(new EntityNotFoundException("Job description not found with id: 999"));

        mockMvc.perform(get("/api/admin/users/0")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/users/999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/users").param("role", "SUPERADMIN")).andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/users/2/role")
                        .principal(adminAuth("admin@intellihire.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"SUPERADMIN\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/users/1/role")
                        .principal(adminAuth("admin@intellihire.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"CANDIDATE\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/candidates/0/resumes")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/recruiters/-1/jobs")).andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/admin/jobs/-1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/jobs/999/activity")).andExpect(status().isNotFound());
    }

    @Test
    void adminJobRankingEndpoints_return200() throws Exception {
        CandidateRankingDTO dto = new CandidateRankingDTO(
                1, 100L, 40L, "Prem Mishra", 70L, 20L, "Java Engineer",
                90.0, 90.0, null, null, "3 years",
                List.of("Java", "Spring Boot"), List.of(), List.of(),
                ApplicationStatus.SHORTLISTED, LocalDateTime.now(), true,
                "RULE_BASED", "Required skills match"
        );
        when(candidateRankingService.getAdminJobCandidateRankings(
                eq(20L), eq(ApplicationStatus.SHORTLISTED), eq(null), eq(null), eq(false), any(Pageable.class)
        )).thenReturn(new PagedResponseDTO<>(List.of(dto), 0, 10, 1, 1, true));
        when(candidateRankingService.getAdminCandidateRankingForJob(20L, 40L, false)).thenReturn(dto);

        mockMvc.perform(get("/api/admin/jobs/20/rankings")
                        .param("status", "SHORTLISTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].candidateId").value(40))
                .andExpect(jsonPath("$.content[0].matchScore").value(90.0));

        mockMvc.perform(get("/api/admin/jobs/20/rankings/40"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateRank").value(1));
    }

    private Authentication adminAuth(String email) {
        return new UsernamePasswordAuthenticationToken(
                email,
                "N/A",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
    }
}
