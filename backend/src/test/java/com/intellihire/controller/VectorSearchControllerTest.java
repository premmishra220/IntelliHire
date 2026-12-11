package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.VectorSearchResultDTO;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.VectorSimilarityService;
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

class VectorSearchControllerTest {

    private VectorSimilarityService searchService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        searchService = mock(VectorSimilarityService.class);
        VectorSearchController controller = new VectorSearchController(searchService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void searchEndpoints_returnPaginatedTopKResultsWithoutVectors() throws Exception {
        VectorSearchResultDTO hit = new VectorSearchResultDTO(
                1, EmbeddingSourceType.RESUME, 12L, 7L, "prem_cv.pdf",
                0.9125, 0, 1, 2, "Java 21 Spring Boot REST APIs", "nomic-embed-text", LocalDateTime.now()
        );

        when(searchService.searchResumes(
                eq("rec@acme.com"), eq("Java Spring Boot"), eq(5), eq(0.4), eq(null), any(Pageable.class)
        )).thenReturn(new PagedResponseDTO<>(List.of(hit), 0, 5, 1, 1, true));

        mockMvc.perform(get("/api/search/resumes")
                        .principal(auth("rec@acme.com", "ROLE_RECRUITER"))
                        .param("query", "Java Spring Boot")
                        .param("topK", "5")
                        .param("minSimilarity", "0.4")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].rank").value(1))
                .andExpect(jsonPath("$.content[0].similarityScore").value(0.9125))
                .andExpect(jsonPath("$.content[0].embeddingVector").doesNotExist());

        when(searchService.searchJobs(
                eq("prem@example.com"), eq("Backend"), eq(10), eq(0.0), eq(false), eq(false), any(Pageable.class)
        )).thenReturn(new PagedResponseDTO<>(List.of(), 0, 10, 0, 0, true));

        mockMvc.perform(get("/api/search/jobs")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .param("query", "Backend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void validationSecurityAndOllamaErrors_mapToProperHttpStatuses() throws Exception {
        mockMvc.perform(get("/api/search/resumes")
                        .principal(auth("rec@acme.com", "ROLE_RECRUITER"))
                        .param("query", "Java")
                        .param("page", "-1"))
                .andExpect(status().isBadRequest());

        when(searchService.searchResumes(
                eq("prem@example.com"), eq("Java"), eq(10), eq(0.0), eq(99L), any(Pageable.class)
        )).thenThrow(new AccessDeniedException("You do not have permission to search another candidate's resumes"));

        mockMvc.perform(get("/api/search/resumes")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .param("query", "Java")
                        .param("candidateId", "99"))
                .andExpect(status().isForbidden());

        when(searchService.searchSimilarDocuments(
                eq("admin@intellihire.com"), eq("Java"), eq(EmbeddingSourceType.JOB),
                eq(10), eq(0.0), eq(null), eq(false), eq(false), any(Pageable.class)
        )).thenThrow(new IllegalStateException("Ollama unreachable"));

        mockMvc.perform(get("/api/search/similarity")
                        .principal(auth("admin@intellihire.com", "ROLE_ADMIN"))
                        .param("query", "Java")
                        .param("sourceType", "JOB"))
                .andExpect(status().isInternalServerError());
    }

    private Authentication auth(String email, String role) {
        return new UsernamePasswordAuthenticationToken(email, null, List.of(new SimpleGrantedAuthority(role)));
    }
}
