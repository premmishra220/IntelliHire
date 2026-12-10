package com.intellihire.controller;

import com.intellihire.dto.SemanticMatchDTO;
import com.intellihire.service.SemanticMatchingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing AI-powered semantic resume-to-job matching endpoints.
 */
@RestController
@RequestMapping("/api/matching")
public class SemanticMatchingController {

    private final SemanticMatchingService semanticMatchingService;

    /**
     * Constructs a {@code SemanticMatchingController} with its required semantic matching service.
     *
     * @param semanticMatchingService service performing AI-powered semantic resume-to-job matching
     */
    public SemanticMatchingController(SemanticMatchingService semanticMatchingService) {
        this.semanticMatchingService = semanticMatchingService;
    }

    /**
     * Performs AI-powered semantic matching between a stored resume and a stored job description.
     *
     * @param resumeId ID of the stored resume
     * @param jobId    ID of the stored job description
     * @return HTTP 200 OK containing the {@link SemanticMatchDTO} result
     */
    @PostMapping("/semantic/resume/{resumeId}/job/{jobId}")
    public ResponseEntity<SemanticMatchDTO> matchResumeWithJobSemantically(
            @PathVariable("resumeId") Long resumeId,
            @PathVariable("jobId") Long jobId
    ) {
        SemanticMatchDTO result = semanticMatchingService.evaluateSemanticMatch(resumeId, jobId);
        return ResponseEntity.ok(result);
    }
}
