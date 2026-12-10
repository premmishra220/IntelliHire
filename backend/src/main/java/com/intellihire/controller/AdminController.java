package com.intellihire.controller;

import com.intellihire.dto.AdminApplicationStatsDTO;
import com.intellihire.dto.AdminDashboardDTO;
import com.intellihire.dto.AdminDashboardStatsDTO;
import com.intellihire.dto.AdminJobActivityDTO;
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
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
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

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * Returns the aggregated admin dashboard overview.
     */
    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardDTO> getDashboard() {
        return ResponseEntity.ok(adminService.getDashboard());
    }

    /**
     * Returns platform-wide statistics across users, profiles, resumes, jobs, and applications.
     */
    @GetMapping("/dashboard/statistics")
    public ResponseEntity<AdminDashboardStatsDTO> getDashboardStatistics() {
        return ResponseEntity.ok(adminService.getDashboardStatistics());
    }

    /**
     * Returns the most recently registered users.
     */
    @GetMapping("/dashboard/recent-users")
    public ResponseEntity<List<UserResponseDTO>> getRecentUsers(
            @RequestParam(value = "limit", defaultValue = "5") int limit
    ) {
        return ResponseEntity.ok(adminService.getRecentUsers(limit));
    }

    /**
     * Returns the most recently submitted applications.
     */
    @GetMapping("/dashboard/recent-applications")
    public ResponseEntity<List<JobApplicationResponseDTO>> getRecentApplications(
            @RequestParam(value = "limit", defaultValue = "5") int limit
    ) {
        return ResponseEntity.ok(adminService.getRecentApplications(limit));
    }

    /**
     * Lists paginated, searchable, and filterable users.
     */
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
    @GetMapping("/users/{id}")
    public ResponseEntity<UserResponseDTO> getUserById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getUserById(id));
    }

    /**
     * Enables or disables a user account.
     */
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
    @GetMapping("/candidates/{id}")
    public ResponseEntity<CandidateResponseDTO> getCandidateById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getCandidateById(id));
    }

    /**
     * Lists paginated resumes uploaded by a specific candidate.
     */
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
    @GetMapping("/jobs/{id}")
    public ResponseEntity<JobDescriptionResponseDTO> getJobById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getJobById(id));
    }

    /**
     * Activates or deactivates any job posting.
     */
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
    @GetMapping("/jobs/{id}/activity")
    public ResponseEntity<AdminJobActivityDTO> getJobActivityById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminService.getJobActivityById(id));
    }

    /**
     * Lists paginated applications across the platform filtered by status, candidate, or job.
     */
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
