package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.ResumeJobMatchDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.ResumeJobMatchingService;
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
 * REST controller exposing resume-to-job matching endpoints.
 */
@RestController
@RequestMapping("/api/matching")
@Tag(name = "Resume Matching", description = "Deterministic case-insensitive, word-boundary Java skill matching.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ResumeJobMatchingController {

    private final ResumeJobMatchingService resumeJobMatchingService;

    /**
     * Constructs a {@code ResumeJobMatchingController} with its required matching service.
     *
     * @param resumeJobMatchingService service handling resume-to-job matching logic
     */
    public ResumeJobMatchingController(ResumeJobMatchingService resumeJobMatchingService) {
        this.resumeJobMatchingService = resumeJobMatchingService;
    }

    /**
     * Matches a persisted resume against a persisted job description.
     *
     * @param resumeId ID of the stored resume
     * @param jobId    ID of the stored job description
     * @return HTTP 200 OK containing the {@link ResumeJobMatchDTO} result
     */
    @Operation(
            summary = "Deterministic rule-based resume-job skill match",
            description = "Normalizes required skills, deduplicates entries, and matches complete word-bounded skills against extracted resume text. Requires ADMIN or RECRUITER role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Skill match score computed",
                    content = @Content(schema = @Schema(implementation = ResumeJobMatchDTO.class))),
            @ApiResponse(responseCode = "400", description = "Empty resume text or missing required skills",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires ADMIN or RECRUITER role"),
            @ApiResponse(responseCode = "404", description = "Resume or job description not found")
    })
    @PostMapping("/resume/{resumeId}/job/{jobId}")
    public ResponseEntity<ResumeJobMatchDTO> matchResumeWithJob(
            @Parameter(description = "Stored resume ID", example = "1") @PathVariable("resumeId") Long resumeId,
            @Parameter(description = "Stored job description ID", example = "2") @PathVariable("jobId") Long jobId
    ) {
        ResumeJobMatchDTO matchResult = resumeJobMatchingService.matchResumeWithJob(resumeId, jobId);
        return ResponseEntity.ok(matchResult);
    }
}
