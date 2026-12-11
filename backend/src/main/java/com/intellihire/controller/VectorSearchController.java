package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.VectorSearchResultDTO;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.VectorSimilarityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing semantic natural-language vector similarity search across resumes and jobs.
 * Never exposes internal IEEE-754 embedding vectors.
 */
@RestController
@RequestMapping("/api/search")
@Tag(
        name = "Vector Similarity Search",
        description = "Cosine similarity natural-language search over chunked MySQL binary document embeddings (nomic-embed-text). Raw vectors are never exposed."
)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class VectorSearchController {

    private static final int MAX_PAGE_SIZE = 100;

    private final VectorSimilarityService vectorSimilarityService;

    public VectorSearchController(VectorSimilarityService vectorSimilarityService) {
        this.vectorSimilarityService = vectorSimilarityService;
    }

    /**
     * Searches resumes semantically using a natural-language query.
     */
    @Operation(
            summary = "Semantic vector search over resumes",
            description = "Embeds the natural-language query with Ollama and ranks matching resumes by maximum chunk cosine similarity. "
                    + "Candidates can search only their own resumes; recruiters and admins can search authorized candidate resumes."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated Top-K resume similarity matches"),
            @ApiResponse(responseCode = "400", description = "Blank query, invalid topK, minSimilarity, or pagination parameters",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized cross-candidate resume search"),
            @ApiResponse(responseCode = "500", description = "Ollama embedding service unavailable")
    })
    @GetMapping("/resumes")
    public ResponseEntity<PagedResponseDTO<VectorSearchResultDTO>> searchResumes(
            @Parameter(description = "Natural-language search query", required = true, example = "Java 21 Spring Boot microservices developer with MySQL optimization")
            @RequestParam("query") String query,
            @Parameter(description = "Maximum number of top documents to retrieve (1-100)", example = "10")
            @RequestParam(value = "topK", defaultValue = "10") int topK,
            @Parameter(description = "Minimum cosine similarity threshold (-1.0 to 1.0)", example = "0.25")
            @RequestParam(value = "minSimilarity", defaultValue = "0.0") double minSimilarity,
            @Parameter(description = "Optional Candidate ID filter")
            @RequestParam(value = "candidateId", required = false) Long candidateId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size);
        return ResponseEntity.ok(vectorSimilarityService.searchResumes(
                authentication.getName(), query, topK, minSimilarity, candidateId, pageable
        ));
    }

    /**
     * Searches job descriptions semantically using a natural-language query.
     */
    @Operation(
            summary = "Semantic vector search over job descriptions",
            description = "Embeds the natural-language query with Ollama and ranks matching jobs by maximum chunk cosine similarity."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated Top-K job similarity matches"),
            @ApiResponse(responseCode = "400", description = "Invalid query, topK, minSimilarity, or pagination parameters"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized job scope flags (e.g., ownJobsOnly/includeInactive for candidate)"),
            @ApiResponse(responseCode = "500", description = "Ollama embedding service unavailable")
    })
    @GetMapping("/jobs")
    public ResponseEntity<PagedResponseDTO<VectorSearchResultDTO>> searchJobs(
            @Parameter(description = "Natural-language search query", required = true, example = "Backend engineering role requiring Docker, REST APIs, and PostgreSQL")
            @RequestParam("query") String query,
            @Parameter(description = "Maximum number of top documents to retrieve (1-100)", example = "10")
            @RequestParam(value = "topK", defaultValue = "10") int topK,
            @Parameter(description = "Minimum cosine similarity threshold (-1.0 to 1.0)", example = "0.25")
            @RequestParam(value = "minSimilarity", defaultValue = "0.0") double minSimilarity,
            @Parameter(description = "Recruiter-only filter restricting search to own posted jobs")
            @RequestParam(value = "ownJobsOnly", defaultValue = "false") boolean ownJobsOnly,
            @Parameter(description = "Include inactive jobs (allowed for ADMIN or ownJobsOnly recruiter queries)")
            @RequestParam(value = "includeInactive", defaultValue = "false") boolean includeInactive,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size);
        return ResponseEntity.ok(vectorSimilarityService.searchJobs(
                authentication.getName(), query, topK, minSimilarity, ownJobsOnly, includeInactive, pageable
        ));
    }

    /**
     * Unified Top-K semantic search across resumes, job descriptions, or both.
     */
    @Operation(
            summary = "Unified vector similarity search with optional source filtering",
            description = "Performs Top-K cosine similarity search across resumes, job descriptions, or both depending on sourceType, strictly scoped by caller permissions."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated Top-K similarity matches"),
            @ApiResponse(responseCode = "400", description = "Invalid query or parameters"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Unauthorized filter or access"),
            @ApiResponse(responseCode = "500", description = "Ollama embedding service unavailable")
    })
    @GetMapping("/similarity")
    public ResponseEntity<PagedResponseDTO<VectorSearchResultDTO>> searchSimilarDocuments(
            @Parameter(description = "Natural-language search query", required = true, example = "Spring Boot REST API")
            @RequestParam("query") String query,
            @Parameter(description = "Optional document type filter (RESUME or JOB); omit to search across all authorized documents")
            @RequestParam(value = "sourceType", required = false) EmbeddingSourceType sourceType,
            @Parameter(description = "Maximum number of top documents to retrieve (1-100)", example = "10")
            @RequestParam(value = "topK", defaultValue = "10") int topK,
            @Parameter(description = "Minimum cosine similarity threshold (-1.0 to 1.0)", example = "0.25")
            @RequestParam(value = "minSimilarity", defaultValue = "0.0") double minSimilarity,
            @RequestParam(value = "candidateId", required = false) Long candidateId,
            @RequestParam(value = "ownJobsOnly", defaultValue = "false") boolean ownJobsOnly,
            @RequestParam(value = "includeInactive", defaultValue = "false") boolean includeInactive,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size);
        return ResponseEntity.ok(vectorSimilarityService.searchSimilarDocuments(
                authentication.getName(),
                query,
                sourceType,
                topK,
                minSimilarity,
                candidateId,
                ownJobsOnly,
                includeInactive,
                pageable
        ));
    }

    private Pageable buildPageable(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be 0 or greater");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return PageRequest.of(page, size);
    }
}
