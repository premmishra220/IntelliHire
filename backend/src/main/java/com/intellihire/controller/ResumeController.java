package com.intellihire.controller;

import com.intellihire.entity.Resume;
import com.intellihire.service.ResumeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Resume> uploadResume(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "candidateName", required = false) String candidateName,
            @RequestParam(value = "email", required = false) String email,
            @RequestParam(value = "candidateId", required = false) Long candidateId
    ) {
        Resume savedResume = resumeService.uploadResume(file, candidateName, email, candidateId);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedResume);
    }
}
