package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.CandidateRankingDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.CandidateRankingService;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CandidateRankingControllerTest {

    private CandidateRankingService rankingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        rankingService = mock(CandidateRankingService.class);
        CandidateRankingController controller = new CandidateRankingController(rankingService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getJobCandidateRankings_returnsPaginated200WithFilters() throws Exception {
        CandidateRankingDTO dto = new CandidateRankingDTO(
                1, 100L, 25L, "Prem Mishra", 70L, 10L, "Java Engineer",
                85.0, 80.0, null, 100.0, "3 years",
                List.of("Java", "Spring Boot"), List.of("Docker"), List.of(),
                ApplicationStatus.SHORTLISTED, LocalDateTime.now(), true,
                "RULE_BASED_AND_EXPERIENCE", "Computed from skills and experience"
        );

        when(rankingService.getJobCandidateRankings(
                eq("rec@acme.com"),
                eq(10L),
                eq(ApplicationStatus.SHORTLISTED),
                eq(25L),
                eq("Prem"),
                eq(false),
                any(Pageable.class)
        )).thenReturn(new PagedResponseDTO<>(List.of(dto), 0, 5, 1, 1, true));

        mockMvc.perform(get("/api/recruiters/jobs/10/rankings")
                        .principal(recruiterAuth("rec@acme.com"))
                        .param("status", "SHORTLISTED")
                        .param("candidateId", "25")
                        .param("keyword", "Prem")
                        .param("includeSemantic", "false")
                        .param("page", "0")
                        .param("size", "5")
                        .param("sortBy", "matchScore")
                        .param("sortDir", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].candidateRank").value(1))
                .andExpect(jsonPath("$.content[0].candidateId").value(25))
                .andExpect(jsonPath("$.content[0].matchScore").value(85.0))
                .andExpect(jsonPath("$.content[0].matchedSkills[0]").value("Java"))
                .andExpect(jsonPath("$.content[0].missingSkills[0]").value("Docker"))
                .andExpect(jsonPath("$.content[0].applicationStatus").value("SHORTLISTED"));

        verify(rankingService).getJobCandidateRankings(
                eq("rec@acme.com"),
                eq(10L),
                eq(ApplicationStatus.SHORTLISTED),
                eq(25L),
                eq("Prem"),
                eq(false),
                any(Pageable.class)
        );
    }

    @Test
    void getCandidateRankingForJob_returns200() throws Exception {
        CandidateRankingDTO dto = new CandidateRankingDTO(
                2, 101L, 30L, "Ananya", 71L, 10L, "Java Engineer",
                75.0, 75.0, null, null, null,
                List.of("Java"), List.of("Docker"), List.of(),
                ApplicationStatus.APPLIED, LocalDateTime.now(), true,
                "RULE_BASED", "Required skills match"
        );

        when(rankingService.getCandidateRankingForJob("rec@acme.com", 10L, 30L, true)).thenReturn(dto);

        mockMvc.perform(get("/api/recruiters/jobs/10/rankings/30")
                        .principal(recruiterAuth("rec@acme.com"))
                        .param("includeSemantic", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateId").value(30))
                .andExpect(jsonPath("$.candidateRank").value(2));
    }

    @Test
    void rankingEndpoints_rejectInvalidSortOrNotOwnedOrNotFound() throws Exception {
        mockMvc.perform(get("/api/recruiters/jobs/10/rankings")
                        .principal(recruiterAuth("rec@acme.com"))
                        .param("sortBy", "password"))
                .andExpect(status().isBadRequest());

        when(rankingService.getJobCandidateRankings(
                eq("rec2@beta.com"), eq(10L), eq(null), eq(null), eq(null), eq(false), any(Pageable.class)
        )).thenThrow(new AccessDeniedException("You do not have permission to access rankings for another recruiter's job"));

        mockMvc.perform(get("/api/recruiters/jobs/10/rankings")
                        .principal(recruiterAuth("rec2@beta.com")))
                .andExpect(status().isForbidden());

        when(rankingService.getCandidateRankingForJob("rec@acme.com", 10L, 999L, false))
                .thenThrow(new EntityNotFoundException("No ranking found for candidate id 999 on job id 10"));

        mockMvc.perform(get("/api/recruiters/jobs/10/rankings/999")
                        .principal(recruiterAuth("rec@acme.com")))
                .andExpect(status().isNotFound());
    }

    private Authentication recruiterAuth(String email) {
        return new UsernamePasswordAuthenticationToken(
                email,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
        );
    }
}
