package com.intellihire.controller;

import com.intellihire.entity.JobDescription;
import com.intellihire.service.JobDescriptionService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing CRUD and search endpoints for {@link JobDescription} resources.
 */
@RestController
@RequestMapping("/api/jobs")
public class JobDescriptionController {

    private final JobDescriptionService jobDescriptionService;

    /**
     * Constructs a {@code JobDescriptionController} with its required service dependency.
     *
     * @param jobDescriptionService service handling job description business logic
     */
    public JobDescriptionController(JobDescriptionService jobDescriptionService) {
        this.jobDescriptionService = jobDescriptionService;
    }

    /**
     * Creates a new job description.
     *
     * @param job job description payload
     * @return HTTP 201 Created with the persisted {@link JobDescription}
     */
    @PostMapping
    public ResponseEntity<JobDescription> createJob(@RequestBody JobDescription job) {
        JobDescription createdJob = jobDescriptionService.createJob(job);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdJob);
    }

    /**
     * Retrieves all job descriptions.
     *
     * @return HTTP 200 OK with the list of all {@link JobDescription} records
     */
    @GetMapping
    public ResponseEntity<List<JobDescription>> getAllJobs() {
        return ResponseEntity.ok(jobDescriptionService.getAllJobs());
    }

    /**
     * Retrieves a job description by ID.
     *
     * @param id job description ID
     * @return HTTP 200 OK with the matching {@link JobDescription}
     */
    @GetMapping("/{id}")
    public ResponseEntity<JobDescription> getJobById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(jobDescriptionService.getJobById(id));
    }

    /**
     * Updates an existing job description by ID.
     *
     * @param id         job description ID
     * @param updatedJob updated job description payload
     * @return HTTP 200 OK with the updated {@link JobDescription}
     */
    @PutMapping("/{id}")
    public ResponseEntity<JobDescription> updateJob(
            @PathVariable("id") Long id,
            @RequestBody JobDescription updatedJob
    ) {
        return ResponseEntity.ok(jobDescriptionService.updateJob(id, updatedJob));
    }

    /**
     * Deletes a job description by ID.
     *
     * @param id job description ID
     * @return HTTP 204 No Content
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteJob(@PathVariable("id") Long id) {
        jobDescriptionService.deleteJob(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Searches job descriptions by company name.
     *
     * @param name company name query parameter
     * @return HTTP 200 OK with matching {@link JobDescription} records
     */
    @GetMapping("/search/company")
    public ResponseEntity<List<JobDescription>> searchByCompany(@RequestParam("name") String name) {
        return ResponseEntity.ok(jobDescriptionService.searchByCompany(name));
    }

    /**
     * Searches job descriptions by title keyword.
     *
     * @param keyword job title search keyword
     * @return HTTP 200 OK with matching {@link JobDescription} records
     */
    @GetMapping("/search/title")
    public ResponseEntity<List<JobDescription>> searchByTitle(@RequestParam("keyword") String keyword) {
        return ResponseEntity.ok(jobDescriptionService.searchByTitle(keyword));
    }
}
