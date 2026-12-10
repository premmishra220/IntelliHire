package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.SemanticMatchDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.SemanticMatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing AI-powered semantic resume-to-job matching endpoints.
 */
@RestController
@RequestMapping("/api/matching")
@Tag(name = "Semantic AI Matching", description = "Evidence-grounded Ollama semantic compatibility scoring and gap analysis.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class SemanticMatchingController {

    private final SemanticMatchingService semanticMatchingService;

    /**
     * Constructs a {@code SemanticMatchingController} with its required semantic matching service.
     *
     * @param semanticMatchingService service performing AI-powered semantic resume-to-job matching
     */
    public SemanticMatchingController(SemanticMatchingService semanticMatchingService) {
        this.semanticMatchingService = semanticMatchingService;
    }

    /**
     * Performs AI-powered semantic matching between a stored resume and a stored job description.
     *
     * @param resumeId ID of the stored resume
     * @param jobId    ID of the stored job description
     * @return HTTP 200 OK containing the {@link SemanticMatchDTO} result
     */
    @Operation(
            summary = "AI semantic resume-job compatibility analysis",
            description = "Uses Spring AI + Ollama to evaluate resume relevance, strengths, and strict job requirement gaps based solely on stored resume text. Requires ADMIN or RECRUITER role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Semantic evaluation generated",
                    content = @Content(schema = @Schema(implementation = SemanticMatchDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid ID or empty resume/job data",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires ADMIN or RECRUITER role"),
            @ApiResponse(responseCode = "404", description = "Resume or job description not found")
    })
    @PostMapping("/semantic/resume/{resumeId}/job/{jobId}")
    public ResponseEntity<SemanticMatchDTO> matchResumeWithJobSemantically(
            @Parameter(description = "Stored resume ID", example = "1") @PathVariable("resumeId") Long resumeId,
            @Parameter(description = "Stored job description ID", example = "2") @PathVariable("jobId") Long jobId
    ) {
        SemanticMatchDTO result = semanticMatchingService.evaluateSemanticMatch(resumeId, jobId);
        return ResponseEntity.ok(result);
    }
}
