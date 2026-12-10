package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.entity.JobDescription;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.JobDescriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Job Management", description = "Job description creation, updates, deletion, and keyword/company search.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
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
    @Operation(
            summary = "Create a job description",
            description = "Creates a new job posting linked to the authenticated recruiter (when role is RECRUITER). Requires ADMIN or RECRUITER role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Job created",
                    content = @Content(schema = @Schema(implementation = JobDescription.class))),
            @ApiResponse(responseCode = "400", description = "Missing required title or description",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Requires ADMIN or RECRUITER role",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping
    public ResponseEntity<JobDescription> createJob(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Job description details",
                    required = true,
                    content = @Content(examples = @ExampleObject(
                            value = "{\"jobTitle\":\"Senior Java Backend Engineer\",\"companyName\":\"Acme Hiring\",\"jobDescription\":\"Build Spring Boot microservices\",\"requiredSkills\":\"Java 21, Spring Boot, MySQL\",\"experienceRequired\":\"3+ years\",\"location\":\"Pune\",\"employmentType\":\"FULL_TIME\"}"
                    ))
            )
            @RequestBody JobDescription job
    ) {
        JobDescription createdJob = jobDescriptionService.createJob(job);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdJob);
    }

    /**
     * Retrieves all job descriptions.
     *
     * @return HTTP 200 OK with the list of all {@link JobDescription} records
     */
    @Operation(summary = "List all job descriptions", description = "Returns all stored job postings. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Jobs retrieved"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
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
    @Operation(summary = "Get job description by ID", description = "Retrieves a single job posting by ID. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Job found",
                    content = @Content(schema = @Schema(implementation = JobDescription.class))),
            @ApiResponse(responseCode = "400", description = "Invalid job ID",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Job not found",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @GetMapping("/{id}")
    public ResponseEntity<JobDescription> getJobById(
            @Parameter(description = "Job ID", example = "1") @PathVariable("id") Long id
    ) {
        return ResponseEntity.ok(jobDescriptionService.getJobById(id));
    }

    /**
     * Updates an existing job description by ID.
     *
     * @param id         job description ID
     * @param updatedJob updated job description payload
     * @return HTTP 200 OK with the updated {@link JobDescription}
     */
    @Operation(summary = "Update job description", description = "Updates an existing job posting. Recruiters may only update their own jobs. Requires ADMIN or RECRUITER role.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Job updated"),
            @ApiResponse(responseCode = "400", description = "Invalid payload or ID"),
            @ApiResponse(responseCode = "403", description = "Cross-recruiter update forbidden"),
            @ApiResponse(responseCode = "404", description = "Job not found")
    })
    @PutMapping("/{id}")
    public ResponseEntity<JobDescription> updateJob(
            @Parameter(description = "Job ID", example = "1") @PathVariable("id") Long id,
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
    @Operation(summary = "Delete job description", description = "Deletes a job posting. Recruiters may only delete their own jobs. Requires ADMIN or RECRUITER role.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Job deleted"),
            @ApiResponse(responseCode = "403", description = "Cross-recruiter deletion forbidden"),
            @ApiResponse(responseCode = "404", description = "Job not found")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteJob(
            @Parameter(description = "Job ID", example = "1") @PathVariable("id") Long id
    ) {
        jobDescriptionService.deleteJob(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Searches job descriptions by company name.
     *
     * @param name company name query parameter
     * @return HTTP 200 OK with matching {@link JobDescription} records
     */
    @Operation(summary = "Search jobs by company name", description = "Case-insensitive search by company name. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @GetMapping("/search/company")
    public ResponseEntity<List<JobDescription>> searchByCompany(
            @Parameter(description = "Company name", example = "Google") @RequestParam("name") String name
    ) {
        return ResponseEntity.ok(jobDescriptionService.searchByCompany(name));
    }

    /**
     * Searches job descriptions by title keyword.
     *
     * @param keyword job title search keyword
     * @return HTTP 200 OK with matching {@link JobDescription} records
     */
    @Operation(summary = "Search jobs by title keyword", description = "Case-insensitive partial match on job title. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @GetMapping("/search/title")
    public ResponseEntity<List<JobDescription>> searchByTitle(
            @Parameter(description = "Job title keyword", example = "Java") @RequestParam("keyword") String keyword
    ) {
        return ResponseEntity.ok(jobDescriptionService.searchByTitle(keyword));
    }
}
