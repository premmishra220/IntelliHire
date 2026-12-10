package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.ResumeAnalysisDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.ResumeAIService;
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
 * REST controller exposing AI-powered resume analysis endpoints.
 */
@RestController
@RequestMapping("/api/resumes")
@Tag(name = "AI Resume Analysis", description = "Ollama LLM structured resume summarization, skills extraction, and recommendations.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ResumeAIController {

    private final ResumeAIService resumeAIService;

    /**
     * Constructs a {@code ResumeAIController} with its required AI service dependency.
     *
     * @param resumeAIService service performing AI analysis on persisted resumes
     */
    public ResumeAIController(ResumeAIService resumeAIService) {
        this.resumeAIService = resumeAIService;
    }

    /**
     * Analyses the extracted text of a persisted resume using Ollama and returns structured insights.
     *
     * @param id ID of the stored resume to analyse
     * @return HTTP 200 OK containing the structured {@link ResumeAnalysisDTO} JSON
     */
    @Operation(
            summary = "Analyze resume with Ollama AI",
            description = "Analyses a persisted resume's extracted text via Spring AI / Ollama and returns skills, summary, experience highlights, and improvement suggestions. Requires ADMIN, RECRUITER, or CANDIDATE role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resume analysed successfully",
                    content = @Content(schema = @Schema(implementation = ResumeAnalysisDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid resume ID or empty extracted text",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Resume not found",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/{id}/analyze")
    public ResponseEntity<ResumeAnalysisDTO> analyzeResume(
            @Parameter(description = "Stored resume ID", example = "1") @PathVariable("id") Long id
    ) {
        ResumeAnalysisDTO analysis = resumeAIService.analyzeResume(id);
        return ResponseEntity.ok(analysis);
    }
}
