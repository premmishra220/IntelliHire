package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.InterviewQuestionGenerateRequestDTO;
import com.intellihire.dto.InterviewQuestionItemDTO;
import com.intellihire.dto.InterviewQuestionSetResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ScopedQuestionGenerationRequestDTO;
import com.intellihire.entity.InterviewGenerationSource;
import com.intellihire.entity.QuestionCategory;
import com.intellihire.entity.QuestionDifficulty;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.InterviewQuestionService;
import jakarta.persistence.EntityNotFoundException;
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

class InterviewQuestionControllerTest {

    private InterviewQuestionService interviewQuestionService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        interviewQuestionService = mock(InterviewQuestionService.class);
        InterviewQuestionController controller = new InterviewQuestionController(interviewQuestionService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void generateResumeAndJobAndCombinedEndpoints_return201() throws Exception {
        InterviewQuestionItemDTO item = new InterviewQuestionItemDTO(
                10L, 1, "How did you configure Spring Security JWT filters?",
                QuestionCategory.TECHNICAL, QuestionDifficulty.MEDIUM, "Spring Security",
                "Tests stated JWT authentication implementation.",
                List.of("OncePerRequestFilter execution", "Stateless session configuration"),
                List.of("Accuracy of filter ordering")
        );
        InterviewQuestionSetResponseDTO response = new InterviewQuestionSetResponseDTO(
                50L, InterviewGenerationSource.RESUME, 12L, null, "Resume-Based Interview Prep",
                QuestionDifficulty.MEDIUM, 1, 1, LocalDateTime.now(), List.of(item)
        );

        when(interviewQuestionService.generateQuestions(
                eq("prem@example.com"), any(InterviewQuestionGenerateRequestDTO.class)
        )).thenReturn(response);
        when(interviewQuestionService.generateResumeQuestions(
                eq("prem@example.com"), eq(12L), any(ScopedQuestionGenerationRequestDTO.class)
        )).thenReturn(response);

        mockMvc.perform(post("/api/interview/questions/generate")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resumeId": 12,
                                  "questionCount": 1,
                                  "difficulty": "MEDIUM",
                                  "categories": ["Technical"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50))
                .andExpect(jsonPath("$.questions[0].category").value("Technical"))
                .andExpect(jsonPath("$.questions[0].difficulty").value("MEDIUM"));

        mockMvc.perform(post("/api/interview/questions/generate/resume/12")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionCount\":1,\"difficulty\":\"MEDIUM\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceType").value("RESUME"));
    }

    @Test
    void invalidDifficultyCountSortAndAccessErrors_returnProperHttpStatuses() throws Exception {
        // Invalid difficulty -> 400
        mockMvc.perform(post("/api/interview/questions/generate")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":12,\"questionCount\":5,\"difficulty\":\"EXPERT\"}"))
                .andExpect(status().isBadRequest());

        // Invalid questionCount (> 20) -> 400
        mockMvc.perform(post("/api/interview/questions/generate")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":12,\"questionCount\":25}"))
                .andExpect(status().isBadRequest());

        // Invalid sortBy -> 400
        mockMvc.perform(get("/api/interview/questions")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE"))
                        .param("sortBy", "secret"))
                .andExpect(status().isBadRequest());

        // Non-owning recruiter -> 403
        when(interviewQuestionService.generateJobQuestions(
                eq("rec2@beta.com"), eq(40L), any(ScopedQuestionGenerationRequestDTO.class)
        )).thenThrow(new AccessDeniedException("You do not have permission to access another recruiter's job"));

        mockMvc.perform(post("/api/interview/questions/generate/job/40")
                        .principal(auth("rec2@beta.com", "ROLE_RECRUITER")))
                .andExpect(status().isForbidden());

        // Missing question set ID -> 404
        when(interviewQuestionService.getQuestionSetById("prem@example.com", 999L))
                .thenThrow(new EntityNotFoundException("Interview question set not found with id: 999"));

        mockMvc.perform(get("/api/interview/questions/999")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE")))
                .andExpect(status().isNotFound());
    }

    @Test
    void getHistory_returnsEmptyPaginatedResult() throws Exception {
        when(interviewQuestionService.getQuestionHistory(
                eq("prem@example.com"), eq(null), eq(null), eq(null), eq(null), any(Pageable.class)
        )).thenReturn(new PagedResponseDTO<>(List.of(), 0, 10, 0, 0, true));

        mockMvc.perform(get("/api/interview/questions")
                        .principal(auth("prem@example.com", "ROLE_CANDIDATE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    private Authentication auth(String email, String role) {
        return new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority(role))
        );
    }
}
