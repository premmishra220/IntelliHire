package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterRequestDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.service.RecruiterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing recruiter profile management and recruiter-scoped job/application APIs.
 */
@RestController
@RequestMapping("/api/recruiters")
@Tag(name = "Recruiter Management", description = "Authenticated recruiter company profile and recruiter-scoped data.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class RecruiterController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_JOB_SORT_FIELDS = Set.of("id", "createdAt", "jobTitle");
    private static final Set<String> ALLOWED_APP_SORT_FIELDS = Set.of("id", "appliedAt", "updatedAt", "status");

    private final RecruiterService recruiterService;

    public RecruiterController(RecruiterService recruiterService) {
        this.recruiterService = recruiterService;
    }

    /**
     * Creates a recruiter company profile linked to the authenticated recruiter user.
     */
    @Operation(summary = "Create recruiter profile", description = "Creates a company profile linked to the authenticated RECRUITER user. Requires RECRUITER role.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Recruiter profile created"),
            @ApiResponse(responseCode = "400", description = "Validation error or duplicate profile"),
            @ApiResponse(responseCode = "403", description = "Requires RECRUITER role")
    })
    @PostMapping("/profile")
    public ResponseEntity<RecruiterResponseDTO> createProfile(
            @Valid @RequestBody RecruiterRequestDTO request,
            Authentication authentication
    ) {
        RecruiterResponseDTO created = recruiterService.createProfile(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Retrieves the authenticated recruiter's own profile.
     */
    @Operation(summary = "Get my recruiter profile", description = "Returns the authenticated recruiter's profile. Requires RECRUITER role.")
    @GetMapping("/profile/me")
    public ResponseEntity<RecruiterResponseDTO> getMyProfile(Authentication authentication) {
        return ResponseEntity.ok(recruiterService.getMyProfile(authentication.getName()));
    }

    /**
     * Updates the authenticated recruiter's own profile.
     */
    @Operation(summary = "Update my recruiter profile", description = "Updates the authenticated recruiter's own company profile. Requires RECRUITER role.")
    @PutMapping("/profile/me")
    public ResponseEntity<RecruiterResponseDTO> updateMyProfile(
            @Valid @RequestBody RecruiterRequestDTO request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(recruiterService.updateMyProfile(authentication.getName(), request));
    }

    /**
     * Retrieves a recruiter profile by ID (recruiters may access only their own profile; admins may access any).
     */
    @Operation(summary = "Get recruiter profile by ID", description = "Retrieves a recruiter profile (RECRUITER may view only their own; ADMIN may view any).")
    @GetMapping("/{id}")
    public ResponseEntity<RecruiterResponseDTO> getRecruiterById(
            @Parameter(description = "Recruiter profile ID", example = "1") @PathVariable("id") Long id,
            Authentication authentication
    ) {
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()));
        return ResponseEntity.ok(recruiterService.getRecruiterById(id, authentication.getName(), isAdmin));
    }

    /**
     * Lists paginated job postings owned by the authenticated recruiter.
     */
    @Operation(summary = "List my posted jobs", description = "Lists paginated jobs owned by the authenticated recruiter. Requires RECRUITER role.")
    @GetMapping("/profile/me/jobs")
    public ResponseEntity<PagedResponseDTO<JobDescriptionResponseDTO>> getMyJobs(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_JOB_SORT_FIELDS);
        return ResponseEntity.ok(recruiterService.getMyJobs(authentication.getName(), pageable));
    }

    /**
     * Lists paginated job applications for jobs owned by the authenticated recruiter.
     */
    @Operation(summary = "List applications for my jobs", description = "Lists paginated applications received for the authenticated recruiter's jobs. Requires RECRUITER role.")
    @GetMapping("/profile/me/applications")
    public ResponseEntity<PagedResponseDTO<JobApplicationResponseDTO>> getMyApplications(
            @RequestParam(value = "status", required = false) ApplicationStatus status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "appliedAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            Authentication authentication
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_APP_SORT_FIELDS);
        return ResponseEntity.ok(recruiterService.getMyApplications(authentication.getName(), status, pageable));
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
