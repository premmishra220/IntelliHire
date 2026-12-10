package com.intellihire.controller;

import com.intellihire.dto.CandidateApplicationStatsDTO;
import com.intellihire.dto.CandidateDashboardDTO;
import com.intellihire.dto.CandidateProfileRequestDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.service.CandidateDashboardService;
import jakarta.validation.Valid;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing authenticated candidate self-service profile and dashboard endpoints.
 */
@RestController
@RequestMapping("/api/candidates")
public class CandidateDashboardController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_APP_SORT_FIELDS = Set.of("id", "appliedAt", "updatedAt", "status");
    private static final Set<String> ALLOWED_RESUME_SORT_FIELDS = Set.of("id", "uploadedAt", "originalFileName", "fileSize");

    private final CandidateDashboardService candidateDashboardService;

    public CandidateDashboardController(CandidateDashboardService candidateDashboardService) {
        this.candidateDashboardService = candidateDashboardService;
    }

    /**
     * Creates a candidate profile linked to the authenticated {@code CANDIDATE} user.
     */
    @PostMapping("/profile")
    public ResponseEntity<CandidateResponseDTO> createMyProfile(
            @Valid @RequestBody CandidateProfileRequestDTO request,
            Authentication authentication
    ) {
        CandidateResponseDTO created = candidateDashboardService.createMyProfile(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Retrieves the authenticated candidate's own profile.
     */
    @GetMapping("/profile/me")
    public ResponseEntity<CandidateResponseDTO> getMyProfile(Authentication authentication) {
        return ResponseEntity.ok(candidateDashboardService.getMyProfile(authentication.getName()));
    }

    /**
     * Updates the authenticated candidate's own profile.
     */
    @PutMapping("/profile/me")
    public ResponseEntity<CandidateResponseDTO> updateMyProfile(
            @Valid @RequestBody CandidateProfileRequestDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(candidateDashboardService.updateMyProfile(authentication.getName(), request));
    }

    /**
     * Returns the authenticated candidate's aggregated dashboard summary.
     */
    @GetMapping("/dashboard")
    public ResponseEntity<CandidateDashboardDTO> getDashboard(Authentication authentication) {
        return ResponseEntity.ok(candidateDashboardService.getDashboard(authentication.getName()));
    }

    /**
     * Returns paginated and sorted applications submitted by the authenticated candidate.
     */
    @GetMapping("/dashboard/applications")
    public ResponseEntity<PagedResponseDTO<JobApplicationResponseDTO>> getMyApplications(
            @RequestParam(value = "status", required = false) ApplicationStatus status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "appliedAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_APP_SORT_FIELDS);
        return ResponseEntity.ok(candidateDashboardService.getMyApplications(authentication.getName(), status, pageable));
    }

    /**
     * Returns paginated and sorted resumes uploaded by the authenticated candidate.
     */
    @GetMapping("/dashboard/resumes")
    public ResponseEntity<PagedResponseDTO<ResumeSummaryDTO>> getMyResumes(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "uploadedAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_RESUME_SORT_FIELDS);
        return ResponseEntity.ok(candidateDashboardService.getMyResumes(authentication.getName(), pageable));
    }

    /**
     * Returns aggregated application counts by status for the authenticated candidate.
     */
    @GetMapping("/dashboard/application-stats")
    public ResponseEntity<CandidateApplicationStatsDTO> getMyApplicationStats(Authentication authentication) {
        return ResponseEntity.ok(candidateDashboardService.getMyApplicationStats(authentication.getName()));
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
