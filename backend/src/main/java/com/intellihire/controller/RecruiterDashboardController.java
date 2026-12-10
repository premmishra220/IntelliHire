package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterDashboardDTO;
import com.intellihire.dto.RecruiterDashboardStatsDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.JobDescription;
import com.intellihire.service.RecruiterDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing recruiter dashboard analytics, recruiter-scoped job lifecycle endpoints,
 * and applicant review/status management endpoints.
 */
@RestController
@RequestMapping("/api/recruiters")
@Tag(name = "Recruiter Dashboard", description = "Recruiter job lifecycle management, applicant review, and recruitment statistics.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class RecruiterDashboardController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_JOB_SORT_FIELDS = Set.of(
            "id", "jobTitle", "companyName", "location", "createdAt", "active"
    );
    private static final Set<String> ALLOWED_APP_SORT_FIELDS = Set.of(
            "id", "appliedAt", "updatedAt", "status"
    );

    private final RecruiterDashboardService recruiterDashboardService;

    public RecruiterDashboardController(RecruiterDashboardService recruiterDashboardService) {
        this.recruiterDashboardService = recruiterDashboardService;
    }

    /**
     * Returns the aggregated dashboard view for the authenticated recruiter.
     */
    @Operation(summary = "Get recruiter dashboard overview", description = "Returns recruiter profile, aggregated job/application stats, recent jobs, and recent applications. Requires RECRUITER role.")
    @GetMapping("/dashboard")
    public ResponseEntity<RecruiterDashboardDTO> getDashboard(Authentication authentication) {
        return ResponseEntity.ok(recruiterDashboardService.getDashboard(authentication.getName()));
    }

    /**
     * Returns paginated, searchable, and filterable jobs owned by the authenticated recruiter.
     */
    @Operation(summary = "Search and filter own job postings", description = "Lists paginated jobs owned strictly by the authenticated recruiter filtered by keyword, active state, and location. Requires RECRUITER role.")
    @GetMapping("/dashboard/jobs")
    public ResponseEntity<PagedResponseDTO<JobDescriptionResponseDTO>> getDashboardJobs(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_JOB_SORT_FIELDS);
        return ResponseEntity.ok(
                recruiterDashboardService.getDashboardJobs(authentication.getName(), keyword, active, location, pageable)
        );
    }

    /**
     * Returns paginated applications for jobs owned by the authenticated recruiter.
     */
    @Operation(summary = "List applications for recruiter's jobs", description = "Lists paginated applications filtered by optional status and owned jobId. Requires RECRUITER role.")
    @GetMapping("/dashboard/applications")
    public ResponseEntity<PagedResponseDTO<JobApplicationResponseDTO>> getDashboardApplications(
            @RequestParam(value = "status", required = false) ApplicationStatus status,
            @RequestParam(value = "jobId", required = false) Long jobId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "appliedAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_APP_SORT_FIELDS);
        return ResponseEntity.ok(
                recruiterDashboardService.getDashboardApplications(authentication.getName(), status, jobId, pageable)
        );
    }

    /**
     * Returns aggregated job and application statistics for the authenticated recruiter.
     */
    @Operation(summary = "Get recruiter recruitment statistics", description = "Returns total/active jobs and candidate counts across shortlist/interview/selected/rejected stages. Requires RECRUITER role.")
    @GetMapping("/dashboard/statistics")
    public ResponseEntity<RecruiterDashboardStatsDTO> getDashboardStatistics(Authentication authentication) {
        return ResponseEntity.ok(recruiterDashboardService.getDashboardStatistics(authentication.getName()));
    }

    /**
     * Returns recent applications submitted for the authenticated recruiter's jobs.
     */
    @Operation(summary = "Get recent applications", description = "Returns the most recent applications for this recruiter's jobs. Requires RECRUITER role.")
    @GetMapping("/dashboard/recent-applications")
    public ResponseEntity<List<JobApplicationResponseDTO>> getRecentApplications(
            @Parameter(description = "Maximum records (1-50)", example = "5") @RequestParam(value = "limit", defaultValue = "5") int limit,
            Authentication authentication
    ) {
        return ResponseEntity.ok(recruiterDashboardService.getRecentApplications(authentication.getName(), limit));
    }

    /**
     * Creates a new job posting linked strictly to the authenticated recruiter.
     */
    @Operation(summary = "Create recruiter job posting", description = "Creates a job posting owned by the authenticated recruiter (body recruiter IDs are ignored). Requires RECRUITER role.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Job created"),
            @ApiResponse(responseCode = "400", description = "Invalid job payload"),
            @ApiResponse(responseCode = "403", description = "Requires RECRUITER role")
    })
    @PostMapping("/jobs")
    public ResponseEntity<JobDescriptionResponseDTO> createMyJob(
            @RequestBody JobDescription jobRequest,
            Authentication authentication
    ) {
        JobDescriptionResponseDTO created = recruiterDashboardService.createMyJob(authentication.getName(), jobRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Retrieves a single job posting owned by the authenticated recruiter.
     */
    @Operation(summary = "Get own job posting by ID", description = "Retrieves a job owned by the authenticated recruiter (403 if owned by another recruiter). Requires RECRUITER role.")
    @GetMapping("/jobs/{jobId}")
    public ResponseEntity<JobDescriptionResponseDTO> getMyJobById(
            @PathVariable("jobId") Long jobId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(recruiterDashboardService.getMyJobById(authentication.getName(), jobId));
    }

    /**
     * Updates a job posting owned by the authenticated recruiter.
     */
    @Operation(summary = "Update own job posting", description = "Updates a job owned by the authenticated recruiter. Requires RECRUITER role.")
    @PutMapping("/jobs/{jobId}")
    public ResponseEntity<JobDescriptionResponseDTO> updateMyJob(
            @PathVariable("jobId") Long jobId,
            @RequestBody JobDescription updatedRequest,
            Authentication authentication
    ) {
        return ResponseEntity.ok(recruiterDashboardService.updateMyJob(authentication.getName(), jobId, updatedRequest));
    }

    /**
     * Deletes a job posting owned by the authenticated recruiter.
     */
    @Operation(summary = "Delete own job posting", description = "Deletes a job owned by the authenticated recruiter. Requires RECRUITER role.")
    @DeleteMapping("/jobs/{jobId}")
    public ResponseEntity<Void> deleteMyJob(
            @PathVariable("jobId") Long jobId,
            Authentication authentication
    ) {
        recruiterDashboardService.deleteMyJob(authentication.getName(), jobId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Activates or deactivates a job posting owned by the authenticated recruiter.
     */
    @Operation(summary = "Activate or deactivate own job", description = "Sets the active flag on an owned job posting. Requires RECRUITER role.")
    @RequestMapping(value = "/jobs/{jobId}/status", method = {RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<JobDescriptionResponseDTO> updateMyJobStatus(
            @PathVariable("jobId") Long jobId,
            @Valid @RequestBody JobStatusUpdateDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(recruiterDashboardService.updateMyJobStatus(authentication.getName(), jobId, request));
    }

    /**
     * Views the candidate profile and linked resumes for an application to one of the recruiter's jobs.
     */
    @Operation(summary = "View applicant candidate profile & resumes", description = "Returns applicant candidate details and linked resumes for an owned job's application. Requires RECRUITER role.")
    @GetMapping("/applications/{applicationId}/candidate")
    public ResponseEntity<CandidateResponseDTO> getApplicantCandidateDetails(
            @PathVariable("applicationId") Long applicationId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                recruiterDashboardService.getApplicantCandidateDetails(authentication.getName(), applicationId)
        );
    }

    /**
     * Updates the status of an application belonging to one of the authenticated recruiter's jobs.
     */
    @Operation(summary = "Update applicant status", description = "Transitions application status for an owned job while enforcing workflow rules. Requires RECRUITER role.")
    @RequestMapping(value = "/applications/{applicationId}/status", method = {RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<JobApplicationResponseDTO> updateApplicationStatus(
            @PathVariable("applicationId") Long applicationId,
            @Valid @RequestBody ApplicationStatusUpdateDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                recruiterDashboardService.updateApplicationStatus(authentication.getName(), applicationId, request)
        );
    }

    private Pageable buildPageable(
            int page,
            int size,
            String sortBy,
            String sortDir,
            Set<String> allowedSortFields
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be 0 or greater");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!allowedSortFields.contains(sortBy)) {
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
