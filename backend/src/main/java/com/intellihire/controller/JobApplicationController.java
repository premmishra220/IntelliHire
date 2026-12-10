package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.JobApplicationRequestDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.service.JobApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing job application management and status tracking endpoints.
 */
@RestController
@RequestMapping("/api/applications")
@Tag(name = "Job Applications", description = "Application submission and recruiter status workflow transitions.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class JobApplicationController {

    private final JobApplicationService jobApplicationService;

    /**
     * Constructs a {@code JobApplicationController} with its required service dependency.
     *
     * @param jobApplicationService service handling job application business logic
     */
    public JobApplicationController(JobApplicationService jobApplicationService) {
        this.jobApplicationService = jobApplicationService;
    }

    /**
     * Submits a new job application for a candidate against a job description with a resume.
     *
     * @param request validated application payload
     * @return HTTP 201 Created containing {@link JobApplicationResponseDTO}
     */
    @Operation(
            summary = "Submit a job application",
            description = "Submits a candidate's resume against a job description and prevents duplicate candidate-job applications. Requires ADMIN, RECRUITER, or CANDIDATE role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Application created"),
            @ApiResponse(responseCode = "400", description = "Validation error or duplicate application"),
            @ApiResponse(responseCode = "404", description = "Candidate, job, or resume not found")
    })
    @PostMapping
    public ResponseEntity<JobApplicationResponseDTO> createApplication(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Candidate, job, and resume IDs",
                    required = true,
                    content = @Content(examples = @ExampleObject(
                            value = "{\"candidateId\":1,\"jobId\":2,\"resumeId\":3}"
                    ))
            )
            @Valid @RequestBody JobApplicationRequestDTO request
    ) {
        JobApplicationResponseDTO created = jobApplicationService.createApplication(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Retrieves all job applications.
     *
     * @return HTTP 200 OK with the list of {@link JobApplicationResponseDTO}
     */
    @Operation(summary = "List job applications", description = "Returns all applications (recruiters see only applications for their own jobs). Requires ADMIN or RECRUITER role.")
    @GetMapping
    public ResponseEntity<List<JobApplicationResponseDTO>> getAllApplications() {
        return ResponseEntity.ok(jobApplicationService.getAllApplications());
    }

    /**
     * Retrieves a specific job application by ID.
     *
     * @param id application ID
     * @return HTTP 200 OK with the matching {@link JobApplicationResponseDTO}
     */
    @Operation(summary = "Get job application by ID", description = "Retrieves a single application with recruiter ownership enforcement. Requires ADMIN or RECRUITER role.")
    @GetMapping("/{id}")
    public ResponseEntity<JobApplicationResponseDTO> getApplicationById(
            @Parameter(description = "Application ID", example = "1") @PathVariable("id") Long id
    ) {
        return ResponseEntity.ok(jobApplicationService.getApplicationById(id));
    }

    /**
     * Retrieves all applications submitted by a candidate.
     *
     * @param candidateId candidate ID
     * @return HTTP 200 OK with matching {@link JobApplicationResponseDTO} records
     */
    @Operation(summary = "Get applications by candidate ID", description = "Lists all applications for a candidate (candidates may access only their own). Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @GetMapping("/candidate/{candidateId}")
    public ResponseEntity<List<JobApplicationResponseDTO>> getApplicationsByCandidate(
            @Parameter(description = "Candidate ID", example = "1") @PathVariable("candidateId") Long candidateId
    ) {
        return ResponseEntity.ok(jobApplicationService.getApplicationsByCandidate(candidateId));
    }

    /**
     * Retrieves all applications submitted for a job description.
     *
     * @param jobId job description ID
     * @return HTTP 200 OK with matching {@link JobApplicationResponseDTO} records
     */
    @Operation(summary = "Get applications by job ID", description = "Lists all applications submitted for a job (recruiters may view only their own jobs). Requires ADMIN or RECRUITER role.")
    @GetMapping("/job/{jobId}")
    public ResponseEntity<List<JobApplicationResponseDTO>> getApplicationsByJob(
            @Parameter(description = "Job ID", example = "2") @PathVariable("jobId") Long jobId
    ) {
        return ResponseEntity.ok(jobApplicationService.getApplicationsByJob(jobId));
    }

    /**
     * Updates the lifecycle status of a job application.
     *
     * @param id      application ID
     * @param request validated status update payload
     * @return HTTP 200 OK with the updated {@link JobApplicationResponseDTO}
     */
    @Operation(
            summary = "Update application workflow status",
            description = "Transitions application status (APPLIED -> SHORTLISTED/INTERVIEW/REJECTED -> SELECTED) enforcing recruiter ownership. Requires ADMIN or RECRUITER role."
    )
    @PutMapping("/{id}/status")
    public ResponseEntity<JobApplicationResponseDTO> updateApplicationStatus(
            @Parameter(description = "Application ID", example = "1") @PathVariable("id") Long id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(examples = @ExampleObject(value = "{\"status\":\"SHORTLISTED\"}"))
            )
            @Valid @RequestBody ApplicationStatusUpdateDTO request
    ) {
        return ResponseEntity.ok(jobApplicationService.updateApplicationStatus(id, request));
    }

    /**
     * Deletes a job application by ID.
     *
     * @param id application ID
     * @return HTTP 204 No Content
     */
    @Operation(summary = "Delete application", description = "Deletes an application record while keeping candidate, job, and resume intact. Requires ADMIN role.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteApplication(
            @Parameter(description = "Application ID", example = "1") @PathVariable("id") Long id
    ) {
        jobApplicationService.deleteApplication(id);
        return ResponseEntity.noContent().build();
    }
}
