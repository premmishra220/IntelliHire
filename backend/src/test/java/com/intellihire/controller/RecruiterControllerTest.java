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

import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterRequestDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.RecruiterService;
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

class RecruiterControllerTest {

    private RecruiterService recruiterService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        recruiterService = mock(RecruiterService.class);
        RecruiterController controller = new RecruiterController(recruiterService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createProfile_returns201Or400OnInvalidInput() throws Exception {
        RecruiterResponseDTO response = sampleProfile(1L, "riya@company.com", "Acme AI");
        when(recruiterService.createProfile(eq("riya@company.com"), any(RecruiterRequestDTO.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/recruiters/profile")
                        .principal(recruiterAuth("riya@company.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Acme AI",
                                  "companyWebsite": "https://acme.ai",
                                  "industry": "Software",
                                  "companyLocation": "Pune",
                                  "recruiterDesignation": "Talent Lead",
                                  "contactInfo": "hr@acme.ai"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.companyName").value("Acme AI"));

        mockMvc.perform(post("/api/recruiters/profile")
                        .principal(recruiterAuth("riya@company.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "",
                                  "companyWebsite": "not-a-url"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getAndUpdateMyProfile_andGetById_workWithOwnershipChecks() throws Exception {
        RecruiterResponseDTO profile = sampleProfile(1L, "riya@company.com", "Acme AI");
        when(recruiterService.getMyProfile("riya@company.com")).thenReturn(profile);
        when(recruiterService.updateMyProfile(eq("riya@company.com"), any(RecruiterRequestDTO.class))).thenReturn(profile);
        when(recruiterService.getRecruiterById(1L, "riya@company.com", false)).thenReturn(profile);
        when(recruiterService.getRecruiterById(2L, "riya@company.com", false))
                .thenThrow(new AccessDeniedException("You do not have permission to access another recruiter's profile"));

        mockMvc.perform(get("/api/recruiters/profile/me").principal(recruiterAuth("riya@company.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("riya@company.com"));

        mockMvc.perform(put("/api/recruiters/profile/me")
                        .principal(recruiterAuth("riya@company.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Acme AI\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Acme AI"));

        mockMvc.perform(get("/api/recruiters/1").principal(recruiterAuth("riya@company.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        mockMvc.perform(get("/api/recruiters/2").principal(recruiterAuth("riya@company.com")))
                .andExpect(status().isForbidden());
    }

    @Test
    void getMyJobsAndMyApplications_returnPaginatedResponses() throws Exception {
        JobDescriptionResponseDTO jobDto = new JobDescriptionResponseDTO(
                5L, 1L, "Java Engineer", "Acme AI", "Build APIs", "Java, Spring Boot", "2 yrs", "Pune", "Full Time", LocalDateTime.now()
        );
        JobApplicationResponseDTO appDto = new JobApplicationResponseDTO(
                9L, 3L, "Prem Mishra", "prem@example.com", 5L, "Java Engineer", "Acme AI", 6L, "cv.pdf",
                ApplicationStatus.APPLIED, LocalDateTime.now(), LocalDateTime.now()
        );

        when(recruiterService.getMyJobs(eq("riya@company.com"), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(jobDto), 0, 10, 1L, 1, true));
        when(recruiterService.getMyApplications(eq("riya@company.com"), eq(ApplicationStatus.APPLIED), any(Pageable.class)))
                .thenReturn(new PagedResponseDTO<>(List.of(appDto), 0, 10, 1L, 1, true));

        mockMvc.perform(get("/api/recruiters/profile/me/jobs")
                        .principal(recruiterAuth("riya@company.com"))
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].jobTitle").value("Java Engineer"))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/recruiters/profile/me/applications")
                        .principal(recruiterAuth("riya@company.com"))
                        .param("status", "APPLIED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("APPLIED"));

        mockMvc.perform(get("/api/recruiters/profile/me/jobs")
                        .principal(recruiterAuth("riya@company.com"))
                        .param("sortBy", "invalidField"))
                .andExpect(status().isBadRequest());
    }

    private Authentication recruiterAuth(String email) {
        return new UsernamePasswordAuthenticationToken(
                email,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
        );
    }

    private RecruiterResponseDTO sampleProfile(Long id, String email, String companyName) {
        LocalDateTime now = LocalDateTime.now();
        return new RecruiterResponseDTO(
                id,
                10L,
                "Riya Verma",
                email,
                companyName,
                "https://acme.ai",
                "AI hiring platform",
                "Software",
                "Pune",
                "Talent Lead",
                "hr@acme.ai",
                now,
                now
        );
    }
}
