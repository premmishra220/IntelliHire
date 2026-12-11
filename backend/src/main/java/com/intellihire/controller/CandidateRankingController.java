package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.CandidateRankingDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.CandidateRankingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing recruiter-scoped candidate ranking endpoints for owned job postings.
 */
@RestController
@RequestMapping("/api/recruiters/jobs")
@Tag(
        name = "Candidate Ranking",
        description = "Transparent candidate ranking combining deterministic skill match, optional semantic AI matching, numeric experience alignment, and application progression tie-breaking."
)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class CandidateRankingController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "matchScore",
            "candidateRank",
            "ruleBasedMatchScore",
            "semanticMatchScore",
            "appliedAt",
            "candidateName",
            "status"
    );

    private final CandidateRankingService candidateRankingService;

    public CandidateRankingController(CandidateRankingService candidateRankingService) {
        this.candidateRankingService = candidateRankingService;
    }

    /**
     * Returns paginated, ranked applicants for a job posting owned by the authenticated recruiter.
     */
    @Operation(
            summary = "Rank candidates for an owned job posting",
            description = "Ranks all unique applicants for the specified job posting owned by the authenticated recruiter. "
                    + "Score formula: missing/empty resume text yields baseline 0.00 (no fake scores); otherwise re-normalizes active "
                    + "weights across Required Skills Match (0.60), optional Ollama Semantic AI Match when includeSemantic=true (0.25), "
                    + "and parseable Experience Alignment (0.15). Competition ranks (1, 1, 3) are assigned by matchScore desc with "
                    + "tie-breakers on matched skill count, missing skill count, application status priority, earliest appliedAt, and candidateId. "
                    + "Requires RECRUITER role and job ownership."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated candidate rankings returned"),
            @ApiResponse(responseCode = "400", description = "Invalid job ID, filter, pagination, or sort parameters",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires RECRUITER role and ownership of the target job"),
            @ApiResponse(responseCode = "404", description = "Job description or recruiter profile not found",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @GetMapping("/{jobId}/rankings")
    public ResponseEntity<PagedResponseDTO<CandidateRankingDTO>> getJobCandidateRankings(
            @Parameter(description = "Owned job description ID", example = "10")
            @PathVariable("jobId") Long jobId,
            @Parameter(description = "Optional filter by application status", example = "SHORTLISTED")
            @RequestParam(value = "status", required = false) ApplicationStatus status,
            @Parameter(description = "Optional filter by specific candidate ID", example = "25")
            @RequestParam(value = "candidateId", required = false) Long candidateId,
            @Parameter(description = "Optional case-insensitive candidate name, designation, or experience keyword", example = "Prem")
            @RequestParam(value = "keyword", required = false) String keyword,
            @Parameter(description = "Enable Ollama semantic AI evaluation (defaults to deterministic rule-based ranking only)")
            @RequestParam(value = "includeSemantic", defaultValue = "false") boolean includeSemantic,
            @Parameter(description = "0-based page index", example = "0")
            @RequestParam(value = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size (1-100)", example = "10")
            @RequestParam(value = "size", defaultValue = "10") int size,
            @Parameter(description = "Sort field: matchScore, candidateRank, ruleBasedMatchScore, semanticMatchScore, appliedAt, candidateName, status", example = "matchScore")
            @RequestParam(value = "sortBy", defaultValue = "matchScore") String sortBy,
            @Parameter(description = "Sort direction: asc or desc", example = "desc")
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(candidateRankingService.getJobCandidateRankings(
                authentication.getName(),
                jobId,
                status,
                candidateId,
                keyword,
                includeSemantic,
                pageable
        ));
    }

    /**
     * Returns ranking details for a single applicant on a job posting owned by the authenticated recruiter.
     */
    @Operation(
            summary = "Get a specific candidate's rank for an owned job posting",
            description = "Computes the full ranking across applicants for the owned job and returns the evaluation and global rank for the requested candidate. Requires RECRUITER role and job ownership."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Candidate ranking retrieved",
                    content = @Content(schema = @Schema(implementation = CandidateRankingDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid job ID or candidate ID",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires RECRUITER role and ownership of the target job"),
            @ApiResponse(responseCode = "404", description = "Job description, recruiter profile, or candidate application not found",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @GetMapping("/{jobId}/rankings/{candidateId}")
    public ResponseEntity<CandidateRankingDTO> getCandidateRankingForJob(
            @Parameter(description = "Owned job description ID", example = "10")
            @PathVariable("jobId") Long jobId,
            @Parameter(description = "Applicant candidate ID", example = "25")
            @PathVariable("candidateId") Long candidateId,
            @Parameter(description = "Enable Ollama semantic AI evaluation (defaults to false)")
            @RequestParam(value = "includeSemantic", defaultValue = "false") boolean includeSemantic,
            Authentication authentication
    ) {
        return ResponseEntity.ok(candidateRankingService.getCandidateRankingForJob(
                authentication.getName(),
                jobId,
                candidateId,
                includeSemantic
        ));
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
