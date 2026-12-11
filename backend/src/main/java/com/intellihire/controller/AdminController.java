package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.AdminApplicationStatsDTO;
import com.intellihire.dto.AdminDashboardDTO;
import com.intellihire.dto.AdminDashboardStatsDTO;
import com.intellihire.dto.AdminJobActivityDTO;
import com.intellihire.dto.CandidateRankingDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.UserRoleUpdateDTO;
import com.intellihire.dto.UserStatusUpdateDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Role;
import com.intellihire.service.AdminService;
import com.intellihire.service.CandidateRankingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing administrator dashboard, user governance, candidate/recruiter oversight,
 * job activation/activity monitoring, and application analytics endpoints.
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin Management", description = "Administrator platform analytics, user governance, job monitoring, and oversight.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class AdminController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_USER_SORT_FIELDS = Set.of(
            "id", "fullName", "email", "role", "enabled", "createdAt"
    );
    private static final Set<String> ALLOWED_CANDIDATE_SORT_FIELDS = Set.of(
            "id", "fullName", "email", "location", "createdAt"
    );
    private static final Set<String> ALLOWED_RESUME_SORT_FIELDS = Set.of(
            "id", "uploadedAt", "originalFileName", "fileSize"
    );
    private static final Set<String> ALLOWED_RECRUITER_SORT_FIELDS = Set.of(
            "id", "companyName", "industry", "companyLocation", "createdAt", "updatedAt"
    );
    private static final Set<String> ALLOWED_JOB_SORT_FIELDS = Set.of(
            "id", "jobTitle", "companyName", "location", "createdAt", "active"
    );
    private static final Set<String> ALLOWED_APP_SORT_FIELDS = Set.of(
            "id", "appliedAt", "updatedAt", "status"
    );
    private static final Set<String> ALLOWED_RANKING_SORT_FIELDS = Set.of(
            "matchScore", "candidateRank", "ruleBasedMatchScore", "semanticMatchScore",
            "appliedAt", "candidateName", "status"
    );

    private final AdminService adminService;
    private final CandidateRankingService candidateRankingService;

    public AdminController(AdminService adminService) {
        this(adminService, null);
    }

    @Autowired
    public AdminController(AdminService adminService, CandidateRankingService candidateRankingService) {
        this.adminService = adminService;
        this.candidateRankingService = candidateRankingService;
    }

    /**
     * Returns the aggregated admin dashboard overview.
     */
    @Operation(summary = "Get admin dashboard overview", description = "Returns platform statistics, recent users, recent applications, and recent jobs. Requires ADMIN role.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Dashboard retrieved"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires ADMIN role")
    })
    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardDTO> getDashboard() {
        return ResponseEntity.ok(adminService.getDashboard());
    }

    /**
     * Returns platform-wide statistics across users, profiles, resumes, jobs, and applications.
     */
    @Operation(summary = "Get platform-wide statistics", description = "Returns aggregated user, candidate, recruiter, resume, job, and application counts. Requires ADMIN role.")
    @GetMapping("/dashboard/statistics")
    public ResponseEntity<AdminDashboardStatsDTO> getDashboardStatistics() {
        return ResponseEntity.ok(adminService.getDashboardStatistics());
    }

    /**
     * Returns the most recently registered users.
     */
    @Operation(summary = "List recent users", description = "Returns recently registered user summaries without passwords. Requires ADMIN role.")
    @GetMapping("/dashboard/recent-users")
    public ResponseEntity<List<UserResponseDTO>> getRecentUsers(
            @RequestParam(value = "limit", defaultValue = "5") int limit
    ) {
        return ResponseEntity.ok(adminService.getRecentUsers(limit));
    }

    /**
     * Returns the most recently submitted applications.
     */
    @Operation(summary = "List recent applications", description = "Returns recently submitted job applications across the platform. Requires ADMIN role.")
    @GetMapping("/dashboard/recent-applications")
    public ResponseEntity<List<JobApplicationResponseDTO>> getRecentApplications(
            @RequestParam(value = "limit", defaultValue = "5") int limit
    ) {
        return ResponseEntity.ok(adminService.getRecentApplications(limit));
    }

    /**
     * Lists paginated, searchable, and filterable users.
     */
    @Operation(summary = "Search and filter users", description = "Paginated user listing filtered by name/email keyword, role, and enabled status. Requires ADMIN role.")
    @GetMapping("/users")
    public ResponseEntity<PagedResponseDTO<UserResponseDTO>> getUsers(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "role", required = false) Role role,
            @RequestParam(value = "enabled", required = false) Boolean enabled,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_USER_SORT_FIELDS);
        return ResponseEntity.ok(adminService.getUsers(keyword, role, enabled, pageable));
    }

    /**
     * Retrieves a single user by ID.
     */
    @Operation(summary = "Get user by ID", description = "Retrieves user summary without credentials. Requires ADMIN role.")
    @GetMapping("/users/{id}")
    public ResponseEntity<UserResponseDTO> getUserById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getUserById(id));
    }

    /**
     * Enables or disables a user account.
     */
    @Operation(summary = "Enable or disable a user", description = "Updates user enabled status; prevents admins from disabling themselves. Requires ADMIN role.")
    @RequestMapping(value = "/users/{id}/status", method = {RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<UserResponseDTO> updateUserStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody UserStatusUpdateDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(adminService.updateUserStatus(authentication.getName(), id, request));
    }

    /**
     * Updates a user's assigned role.
     */
    @Operation(summary = "Update user role", description = "Updates user role (ADMIN/RECRUITER/CANDIDATE); prevents admins from demoting themselves. Requires ADMIN role.")
    @RequestMapping(value = "/users/{id}/role", method = {RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<UserResponseDTO> updateUserRole(
            @PathVariable("id") Long id,
            @Valid @RequestBody UserRoleUpdateDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(adminService.updateUserRole(authentication.getName(), id, request));
    }

    /**
     * Lists paginated, searchable, and filterable candidates.
     */
    @Operation(summary = "List and search candidates", description = "Paginated candidate search filtered by keyword, location, and resume skill. Requires ADMIN role.")
    @GetMapping("/candidates")
    public ResponseEntity<PagedResponseDTO<CandidateResponseDTO>> getCandidates(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "skill", required = false) String skill,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_CANDIDATE_SORT_FIELDS);
        return ResponseEntity.ok(adminService.getCandidates(keyword, location, skill, pageable));
    }

    /**
     * Retrieves a candidate profile and linked resume summaries.
     */
    @Operation(summary = "Get candidate profile by ID", description = "Retrieves candidate profile and linked resume summaries. Requires ADMIN role.")
    @GetMapping("/candidates/{id}")
    public ResponseEntity<CandidateResponseDTO> getCandidateById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getCandidateById(id));
    }

    /**
     * Lists paginated resumes uploaded by a specific candidate.
     */
    @Operation(summary = "List candidate resumes", description = "Returns paginated resumes linked to the specified candidate. Requires ADMIN role.")
    @GetMapping("/candidates/{id}/resumes")
    public ResponseEntity<PagedResponseDTO<ResumeSummaryDTO>> getCandidateResumes(
            @PathVariable("id") Long id,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "uploadedAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_RESUME_SORT_FIELDS);
        return ResponseEntity.ok(adminService.getCandidateResumes(id, pageable));
    }

    /**
     * Lists paginated and searchable recruiters.
     */
    @Operation(summary = "List and search recruiters", description = "Paginated recruiter directory filtered by keyword, industry, and location. Requires ADMIN role.")
    @GetMapping("/recruiters")
    public ResponseEntity<PagedResponseDTO<RecruiterResponseDTO>> getRecruiters(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "industry", required = false) String industry,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_RECRUITER_SORT_FIELDS);
        return ResponseEntity.ok(adminService.getRecruiters(keyword, industry, location, pageable));
    }

    /**
     * Retrieves a recruiter profile by ID.
     */
    @Operation(summary = "Get recruiter profile by ID", description = "Retrieves any recruiter's company profile. Requires ADMIN role.")
    @GetMapping("/recruiters/{id}")
    public ResponseEntity<RecruiterResponseDTO> getRecruiterById(
            @PathVariable("id") Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(adminService.getRecruiterById(authentication.getName(), id));
    }

    /**
     * Lists paginated job postings created by a specific recruiter.
     */
    @Operation(summary = "List recruiter's job postings", description = "Lists paginated jobs created by a specific recruiter. Requires ADMIN role.")
    @GetMapping("/recruiters/{id}/jobs")
    public ResponseEntity<PagedResponseDTO<JobDescriptionResponseDTO>> getRecruiterJobs(
            @PathVariable("id") Long id,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_JOB_SORT_FIELDS);
        return ResponseEntity.ok(adminService.getRecruiterJobs(id, keyword, active, location, pageable));
    }

    /**
     * Lists paginated job postings across the platform with filters.
     */
    @Operation(summary = "List and filter all job postings", description = "Paginated job directory filtered by recruiterId, keyword, active status, and location. Requires ADMIN role.")
    @GetMapping("/jobs")
    public ResponseEntity<PagedResponseDTO<JobDescriptionResponseDTO>> getJobs(
            @RequestParam(value = "recruiterId", required = false) Long recruiterId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_JOB_SORT_FIELDS);
        return ResponseEntity.ok(adminService.getJobs(recruiterId, keyword, active, location, pageable));
    }

    /**
     * Retrieves a single job posting by ID.
     */
    @Operation(summary = "Get job posting by ID", description = "Retrieves a single job posting. Requires ADMIN role.")
    @GetMapping("/jobs/{id}")
    public ResponseEntity<JobDescriptionResponseDTO> getJobById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getJobById(id));
    }

    /**
     * Activates or deactivates any job posting.
     */
    @Operation(summary = "Activate or deactivate a job posting", description = "Updates the active status of any job posting on the platform. Requires ADMIN role.")
    @RequestMapping(value = "/jobs/{id}/status", method = {RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<JobDescriptionResponseDTO> updateJobStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody JobStatusUpdateDTO request
    ) {
        return ResponseEntity.ok(adminService.updateJobStatus(id, request));
    }

    /**
     * Monitors platform job activity with per-job application funnel statistics.
     */
    @Operation(summary = "Monitor platform job activity", description = "Lists jobs enriched with per-job application funnel breakdown counts. Requires ADMIN role.")
    @GetMapping("/jobs/activity")
    public ResponseEntity<PagedResponseDTO<AdminJobActivityDTO>> monitorJobActivity(
            @RequestParam(value = "recruiterId", required = false) Long recruiterId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_JOB_SORT_FIELDS);
        return ResponseEntity.ok(adminService.monitorJobActivity(recruiterId, keyword, active, location, pageable));
    }

    /**
     * Monitors application funnel activity for a specific job posting.
     */
    @Operation(summary = "Get job activity by ID", description = "Returns application funnel metrics for a single job posting. Requires ADMIN role.")
    @GetMapping("/jobs/{id}/activity")
    public ResponseEntity<AdminJobActivityDTO> getJobActivityById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getJobActivityById(id));
    }

    /**
     * Lists paginated, ranked applicants for any job posting across the platform.
     */
    @Operation(
            summary = "Rank candidates for any job posting",
            description = "Administrative view returning ranked applicants for any job posting with optional filtering, sorting, and semantic evaluation. Requires ADMIN role."
    )
    @GetMapping("/jobs/{jobId}/rankings")
    public ResponseEntity<PagedResponseDTO<CandidateRankingDTO>> getAdminJobRankings(
            @PathVariable("jobId") Long jobId,
            @RequestParam(value = "status", required = false) ApplicationStatus status,
            @RequestParam(value = "candidateId", required = false) Long candidateId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "includeSemantic", defaultValue = "false") boolean includeSemantic,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "matchScore") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        if (candidateRankingService == null) {
            throw new IllegalStateException("CandidateRankingService is not configured");
        }
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_RANKING_SORT_FIELDS);
        return ResponseEntity.ok(candidateRankingService.getAdminJobCandidateRankings(
                jobId, status, candidateId, keyword, includeSemantic, pageable
        ));
    }

    /**
     * Retrieves a single candidate's ranking evaluation for any job posting across the platform.
     */
    @Operation(
            summary = "Get candidate ranking for any job posting",
            description = "Administrative view returning a specific candidate's global rank and score breakdown for a job posting. Requires ADMIN role."
    )
    @GetMapping("/jobs/{jobId}/rankings/{candidateId}")
    public ResponseEntity<CandidateRankingDTO> getAdminCandidateRanking(
            @Parameter(description = "Job ID", example = "10") @PathVariable("jobId") Long jobId,
            @Parameter(description = "Candidate ID", example = "25") @PathVariable("candidateId") Long candidateId,
            @RequestParam(value = "includeSemantic", defaultValue = "false") boolean includeSemantic
    ) {
        if (candidateRankingService == null) {
            throw new IllegalStateException("CandidateRankingService is not configured");
        }
        return ResponseEntity.ok(candidateRankingService.getAdminCandidateRankingForJob(
                jobId, candidateId, includeSemantic
        ));
    }

    /**
     * Lists paginated applications across the platform filtered by status, candidate, or job.
     */
    @Operation(summary = "List and filter all applications", description = "Paginated platform applications filtered by status, candidateId, and jobId. Requires ADMIN role.")
    @GetMapping("/applications")
    public ResponseEntity<PagedResponseDTO<JobApplicationResponseDTO>> getApplications(
            @RequestParam(value = "status", required = false) ApplicationStatus status,
            @RequestParam(value = "candidateId", required = false) Long candidateId,
            @RequestParam(value = "jobId", required = false) Long jobId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "appliedAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_APP_SORT_FIELDS);
        return ResponseEntity.ok(adminService.getApplications(status, candidateId, jobId, pageable));
    }

    /**
     * Returns platform-wide application counts grouped by status.
     */
    @Operation(summary = "Get platform application statistics", description = "Returns total and per-status application counts across IntelliHire. Requires ADMIN role.")
    @GetMapping("/applications/statistics")
    public ResponseEntity<AdminApplicationStatsDTO> getApplicationStatistics() {
        return ResponseEntity.ok(adminService.getApplicationStatistics());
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
