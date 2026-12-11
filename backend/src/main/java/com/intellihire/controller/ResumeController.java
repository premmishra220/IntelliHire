package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.entity.Resume;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.ResumeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST controller exposing resume upload and management endpoints.
 */
@RestController
@RequestMapping("/api/resumes")
@Tag(name = "Resume Management", description = "PDF/DOCX resume upload, text extraction, and persistence.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ResumeController {

    private final ResumeService resumeService;

    /**
     * Constructs a {@code ResumeController} with its required service dependency.
     *
     * @param resumeService service handling resume validation, storage, and persistence
     */
    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    /**
     * Uploads a candidate resume file (PDF or DOCX) and persists its metadata.
     *
     * @param file          multipart resume file
     * @param candidateName optional candidate name
     * @param email         optional candidate email
     * @return HTTP 201 Created containing the saved {@link Resume} metadata
     */
    @Operation(
            summary = "Upload candidate resume (PDF or DOCX)",
            description = "Uploads a PDF or DOCX resume (max 5 MB), extracts its text, optionally associates it with a candidate, and persists metadata. Requires ADMIN, RECRUITER, or CANDIDATE role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Resume uploaded and parsed successfully",
                    content = @Content(schema = @Schema(implementation = Resume.class))),
            @ApiResponse(responseCode = "400", description = "Missing, empty, or unsupported file type / invalid candidateId",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "413", description = "Uploaded file exceeds 5 MB limit",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Resume> uploadResume(
            @Parameter(description = "Resume file (.pdf or .docx)", required = true) @RequestParam("file") MultipartFile file,
            @Parameter(description = "Optional candidate display name", example = "Prem Mishra") @RequestParam(value = "candidateName", required = false) String candidateName,
            @Parameter(description = "Optional candidate email", example = "prem@example.com") @RequestParam(value = "email", required = false) String email,
            @Parameter(description = "Optional existing Candidate ID to link", example = "1") @RequestParam(value = "candidateId", required = false) Long candidateId
    ) {
        Resume savedResume = resumeService.uploadResume(file, candidateName, email, candidateId);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedResume);
    }

    /**
     * Deletes a resume by ID when it is not referenced by existing job applications.
     */
    @Operation(
            summary = "Delete uploaded resume",
            description = "Deletes an uploaded resume record and file (candidates may delete only their own). Requires ADMIN, RECRUITER, or CANDIDATE role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Resume deleted"),
            @ApiResponse(responseCode = "400", description = "Invalid ID or resume attached to applications",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Cross-candidate deletion forbidden"),
            @ApiResponse(responseCode = "404", description = "Resume not found")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteResume(
            @Parameter(description = "Stored resume ID", example = "1") @PathVariable("id") Long id
    ) {
        resumeService.deleteResume(id);
        return ResponseEntity.noContent().build();
    }
}
