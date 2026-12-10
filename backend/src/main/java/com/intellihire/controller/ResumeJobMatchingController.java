package com.intellihire.controller;

import com.intellihire.dto.ResumeJobMatchDTO;
import com.intellihire.service.ResumeJobMatchingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing resume-to-job matching endpoints.
 */
@RestController
@RequestMapping("/api/matching")
public class ResumeJobMatchingController {

    private final ResumeJobMatchingService resumeJobMatchingService;

    /**
     * Constructs a {@code ResumeJobMatchingController} with its required matching service.
     *
     * @param resumeJobMatchingService service handling resume-to-job matching logic
     */
    public ResumeJobMatchingController(ResumeJobMatchingService resumeJobMatchingService) {
        this.resumeJobMatchingService = resumeJobMatchingService;
    }

    /**
     * Matches a persisted resume against a persisted job description.
     *
     * @param resumeId ID of the stored resume
     * @param jobId    ID of the stored job description
     * @return HTTP 200 OK containing the {@link ResumeJobMatchDTO} result
     */
    @PostMapping("/resume/{resumeId}/job/{jobId}")
    public ResponseEntity<ResumeJobMatchDTO> matchResumeWithJob(
            @PathVariable("resumeId") Long resumeId,
            @PathVariable("jobId") Long jobId
    ) {
        ResumeJobMatchDTO matchResult = resumeJobMatchingService.matchResumeWithJob(resumeId, jobId);
        return ResponseEntity.ok(matchResult);
    }
}
