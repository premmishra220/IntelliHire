package com.intellihire.controller;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.JobApplicationRequestDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.service.JobApplicationService;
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
    @PostMapping
    public ResponseEntity<JobApplicationResponseDTO> createApplication(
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
    @GetMapping("/{id}")
    public ResponseEntity<JobApplicationResponseDTO> getApplicationById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(jobApplicationService.getApplicationById(id));
    }

    /**
     * Retrieves all applications submitted by a candidate.
     *
     * @param candidateId candidate ID
     * @return HTTP 200 OK with matching {@link JobApplicationResponseDTO} records
     */
    @GetMapping("/candidate/{candidateId}")
    public ResponseEntity<List<JobApplicationResponseDTO>> getApplicationsByCandidate(
            @PathVariable("candidateId") Long candidateId
    ) {
        return ResponseEntity.ok(jobApplicationService.getApplicationsByCandidate(candidateId));
    }

    /**
     * Retrieves all applications submitted for a job description.
     *
     * @param jobId job description ID
     * @return HTTP 200 OK with matching {@link JobApplicationResponseDTO} records
     */
    @GetMapping("/job/{jobId}")
    public ResponseEntity<List<JobApplicationResponseDTO>> getApplicationsByJob(
            @PathVariable("jobId") Long jobId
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
    @PutMapping("/{id}/status")
    public ResponseEntity<JobApplicationResponseDTO> updateApplicationStatus(
            @PathVariable("id") Long id,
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
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteApplication(@PathVariable("id") Long id) {
        jobApplicationService.deleteApplication(id);
        return ResponseEntity.noContent().build();
    }
}
