package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.InterviewQuestionGenerateRequestDTO;
import com.intellihire.dto.InterviewQuestionSetResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ScopedQuestionGenerationRequestDTO;
import com.intellihire.entity.InterviewGenerationSource;
import com.intellihire.entity.QuestionCategory;
import com.intellihire.entity.QuestionDifficulty;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.InterviewQuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing AI-powered interview question generation and history endpoints.
 */
@RestController
@RequestMapping("/api/interview/questions")
@Tag(
        name = "AI Interview Questions",
        description = "Grounded Ollama (Llama 3.2) interview question generation for resumes and job postings with persistent rubric history."
)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class InterviewQuestionController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "createdAt", "generatedCount", "requestedCount", "sourceType"
    );

    private final InterviewQuestionService interviewQuestionService;

    public InterviewQuestionController(InterviewQuestionService interviewQuestionService) {
        this.interviewQuestionService = interviewQuestionService;
    }

    /**
     * Generates interview questions from a stored resume, a job description, or both.
     */
    @Operation(
            summary = "Generate interview questions (flexible resume/job input)",
            description = "Uses Spring AI + Ollama (Llama 3.2) to generate grounded interview questions with category, difficulty, rationale, expected answer points, and evaluation criteria. "
                    + "Candidates may generate only from their own resumes; recruiters only for their own jobs; admins for any valid IDs."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Interview questions generated and persisted",
                    content = @Content(schema = @Schema(implementation = InterviewQuestionSetResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid IDs, question count, difficulty, category, or empty resume/job content",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized role or resource ownership mismatch"),
            @ApiResponse(responseCode = "404", description = "Resume, job description, or user not found"),
            @ApiResponse(responseCode = "500", description = "Ollama unavailable or returned malformed/invalid AI output",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/generate")
    public ResponseEntity<InterviewQuestionSetResponseDTO> generateQuestions(
            @Valid @RequestBody InterviewQuestionGenerateRequestDTO request,
            Authentication authentication
    ) {
        InterviewQuestionSetResponseDTO created = interviewQuestionService.generateQuestions(
                authentication.getName(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Generates interview questions grounded strictly in the specified candidate resume.
     */
    @Operation(
            summary = "Generate resume-based interview questions",
            description = "Generates questions grounded in the candidate's actual technical skills, projects, work experience, education, and technologies. "
                    + "Accessible to the owning CANDIDATE or ADMIN."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Resume-based questions generated",
                    content = @Content(schema = @Schema(implementation = InterviewQuestionSetResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid resume ID, empty resume content, or invalid options"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Access denied for non-owner candidate or recruiter"),
            @ApiResponse(responseCode = "404", description = "Resume not found")
    })
    @PostMapping("/generate/resume/{resumeId}")
    public ResponseEntity<InterviewQuestionSetResponseDTO> generateResumeQuestions(
            @Parameter(description = "Stored resume ID", example = "12") @PathVariable("resumeId") Long resumeId,
            @RequestParam(value = "questionCount", required = false) Integer questionCount,
            @RequestParam(value = "difficulty", required = false) QuestionDifficulty difficulty,
            @RequestParam(value = "categories", required = false) List<String> categories,
            @Valid @RequestBody(required = false) ScopedQuestionGenerationRequestDTO body,
            Authentication authentication
    ) {
        ScopedQuestionGenerationRequestDTO effectiveOptions = mergeScopedOptions(body, questionCount, difficulty, categories);
        InterviewQuestionSetResponseDTO created = interviewQuestionService.generateResumeQuestions(
                authentication.getName(),
                resumeId,
                effectiveOptions
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Generates interview questions grounded strictly in the specified job description.
     */
    @Operation(
            summary = "Generate job-based interview questions",
            description = "Generates questions grounded in the job title, job description, required skills, and experience requirements. "
                    + "Accessible to the owning RECRUITER or ADMIN."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Job-based questions generated",
                    content = @Content(schema = @Schema(implementation = InterviewQuestionSetResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid job ID, empty job details, or invalid options"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Candidates and non-owning recruiters receive 403"),
            @ApiResponse(responseCode = "404", description = "Job description not found")
    })
    @PostMapping("/generate/job/{jobId}")
    public ResponseEntity<InterviewQuestionSetResponseDTO> generateJobQuestions(
            @Parameter(description = "Stored job description ID", example = "5") @PathVariable("jobId") Long jobId,
            @RequestParam(value = "questionCount", required = false) Integer questionCount,
            @RequestParam(value = "difficulty", required = false) QuestionDifficulty difficulty,
            @RequestParam(value = "categories", required = false) List<String> categories,
            @Valid @RequestBody(required = false) ScopedQuestionGenerationRequestDTO body,
            Authentication authentication
    ) {
        ScopedQuestionGenerationRequestDTO effectiveOptions = mergeScopedOptions(body, questionCount, difficulty, categories);
        InterviewQuestionSetResponseDTO created = interviewQuestionService.generateJobQuestions(
                authentication.getName(),
                jobId,
                effectiveOptions
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Retrieves a persisted interview question set by ID after verifying role ownership.
     */
    @Operation(
            summary = "Get interview question set by ID",
            description = "Returns a previously generated interview question set with all questions and rubric metadata. Candidates only see their own resume sets; recruiters only see sets for their own jobs."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Question set retrieved",
                    content = @Content(schema = @Schema(implementation = InterviewQuestionSetResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid question set ID"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized access to another user's question set"),
            @ApiResponse(responseCode = "404", description = "Question set not found")
    })
    @GetMapping("/{id}")
    public ResponseEntity<InterviewQuestionSetResponseDTO> getQuestionSetById(
            @Parameter(description = "Persisted interview question set ID", example = "15") @PathVariable("id") Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(interviewQuestionService.getQuestionSetById(authentication.getName(), id));
    }

    /**
     * Lists paginated interview question sets visible to the authenticated user.
     */
    @Operation(
            summary = "List persisted interview question sets",
            description = "Returns paginated interview question generation history scoped to the caller (candidate's own resume sets, recruiter's own job sets, or all sets for ADMIN)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated question sets retrieved"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination, sort, or filter parameters"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized scope or filter access")
    })
    @GetMapping
    public ResponseEntity<PagedResponseDTO<InterviewQuestionSetResponseDTO>> getQuestionHistory(
            @Parameter(description = "Optional filter by source type (RESUME, JOB, RESUME_AND_JOB)")
            @RequestParam(value = "sourceType", required = false) InterviewGenerationSource sourceType,
            @Parameter(description = "Optional filter by resume ID")
            @RequestParam(value = "resumeId", required = false) Long resumeId,
            @Parameter(description = "Optional filter by job ID")
            @RequestParam(value = "jobId", required = false) Long jobId,
            @Parameter(description = "Optional filter by difficulty (EASY, MEDIUM, HARD)")
            @RequestParam(value = "difficulty", required = false) QuestionDifficulty difficulty,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(interviewQuestionService.getQuestionHistory(
                authentication.getName(),
                sourceType,
                resumeId,
                jobId,
                difficulty,
                pageable
        ));
    }

    private ScopedQuestionGenerationRequestDTO mergeScopedOptions(
            ScopedQuestionGenerationRequestDTO body,
            Integer questionCount,
            QuestionDifficulty difficulty,
            List<String> rawCategories
    ) {
        if (body != null) {
            return body;
        }
        List<QuestionCategory> parsedCategories = null;
        if (rawCategories != null && !rawCategories.isEmpty()) {
            parsedCategories = rawCategories.stream()
                    .map(QuestionCategory::fromValue)
                    .toList();
        }
        return new ScopedQuestionGenerationRequestDTO(questionCount, difficulty, parsedCategories);
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be 0 or greater");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new IllegalArgumentException("Unsupported sort field: " + sortBy);
        }
        Sort.Direction direction;
        if ("asc".equalsIgnoreCase(sortDir)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equalsIgnoreCase(sortDir)) {
            direction = Sort.Direction.DESC;
        } else {
            throw new IllegalArgumentException("Sort direction must be 'asc' or 'desc'");
        }
        return PageRequest.of(page, size, Sort.by(direction, sortBy));
    }
}
