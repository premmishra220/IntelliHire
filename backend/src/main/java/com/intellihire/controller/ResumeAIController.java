package com.intellihire.controller;

import com.intellihire.dto.ResumeAnalysisDTO;
import com.intellihire.service.ResumeAIService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing AI-powered resume analysis endpoints.
 */
@RestController
@RequestMapping("/api/resumes")
public class ResumeAIController {

    private final ResumeAIService resumeAIService;

    /**
     * Constructs a {@code ResumeAIController} with its required AI service dependency.
     *
     * @param resumeAIService service performing AI analysis on persisted resumes
     */
    public ResumeAIController(ResumeAIService resumeAIService) {
        this.resumeAIService = resumeAIService;
    }

    /**
     * Analyses the extracted text of a persisted resume using Ollama and returns structured insights.
     *
     * @param id ID of the stored resume to analyse
     * @return HTTP 200 OK containing the structured {@link ResumeAnalysisDTO} JSON
     */
    @PostMapping("/{id}/analyze")
    public ResponseEntity<ResumeAnalysisDTO> analyzeResume(@PathVariable("id") Long id) {
        ResumeAnalysisDTO analysis = resumeAIService.analyzeResume(id);
        return ResponseEntity.ok(analysis);
    }
}
