package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.EmbeddingSyncStatusDTO;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.EmbeddingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing metadata-only embedding synchronization and status endpoints.
 * Internal embedding vectors remain encapsulated inside the service and database layers.
 */
@RestController
@RequestMapping("/api/embeddings")
@Tag(
        name = "Document Embeddings",
        description = "Metadata-only synchronization and status endpoints for chunked resume/job embeddings. Raw vectors are never exposed via HTTP APIs."
)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class EmbeddingController {

    private final EmbeddingService embeddingService;

    public EmbeddingController(EmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    /**
     * Generates or refreshes chunked vector embeddings for a stored resume.
     */
    @Operation(
            summary = "Synchronize resume embeddings",
            description = "Chunks the resume's extracted text, generates embeddings via the configured Ollama embedding model, and stores structured binary vectors in MySQL. Requires owning CANDIDATE or ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resume embeddings synchronized",
                    content = @Content(schema = @Schema(implementation = EmbeddingSyncStatusDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid resume ID or empty extracted text",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires owning CANDIDATE or ADMIN role"),
            @ApiResponse(responseCode = "404", description = "Resume not found"),
            @ApiResponse(responseCode = "500", description = "Ollama embedding service unavailable or returned invalid vectors")
    })
    @PostMapping("/resumes/{resumeId}/sync")
    public ResponseEntity<EmbeddingSyncStatusDTO> syncResumeEmbeddings(
            @Parameter(description = "Stored resume ID", example = "12") @PathVariable("resumeId") Long resumeId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(embeddingService.syncResumeEmbeddingsById(authentication.getName(), resumeId));
    }

    /**
     * Generates or refreshes chunked vector embeddings for a stored job description.
     */
    @Operation(
            summary = "Synchronize job description embeddings",
            description = "Chunks job title, required skills, and job description text, generates embeddings via Ollama, and stores structured binary vectors in MySQL. Requires owning RECRUITER or ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Job embeddings synchronized",
                    content = @Content(schema = @Schema(implementation = EmbeddingSyncStatusDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid job ID or empty job content",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires owning RECRUITER or ADMIN role"),
            @ApiResponse(responseCode = "404", description = "Job description not found"),
            @ApiResponse(responseCode = "500", description = "Ollama embedding service unavailable or returned invalid vectors")
    })
    @PostMapping("/jobs/{jobId}/sync")
    public ResponseEntity<EmbeddingSyncStatusDTO> syncJobEmbeddings(
            @Parameter(description = "Stored job description ID", example = "5") @PathVariable("jobId") Long jobId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(embeddingService.syncJobEmbeddingsById(authentication.getName(), jobId));
    }

    /**
     * Returns metadata synchronization status without exposing raw vector arrays or chunk contents.
     */
    @Operation(
            summary = "Get document embedding sync status",
            description = "Returns chunk count, model name, dimensions, content hash, and sync timestamp for an authorized resume or job document without exposing embedding vectors."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Embedding metadata status retrieved",
                    content = @Content(schema = @Schema(implementation = EmbeddingSyncStatusDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid source type or document ID"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized access to document embedding metadata"),
            @ApiResponse(responseCode = "404", description = "Resume or job description not found")
    })
    @GetMapping("/status")
    public ResponseEntity<EmbeddingSyncStatusDTO> getEmbeddingStatus(
            @Parameter(description = "Source type: RESUME or JOB", example = "RESUME")
            @RequestParam("sourceType") EmbeddingSourceType sourceType,
            @Parameter(description = "Resume ID or Job ID", example = "12")
            @RequestParam("sourceId") Long sourceId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                embeddingService.getEmbeddingStatus(authentication.getName(), sourceType, sourceId)
        );
    }
}
