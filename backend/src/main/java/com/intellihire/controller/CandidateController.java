package com.intellihire.controller;

import com.intellihire.dto.CandidateRequestDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.service.CandidateService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing CRUD, search, and resume association endpoints for {@code Candidate} resources.
 */
@RestController
@RequestMapping("/api/candidates")
public class CandidateController {

    private final CandidateService candidateService;

    /**
     * Constructs a {@code CandidateController} with its required service dependency.
     *
     * @param candidateService service handling candidate business logic
     */
    public CandidateController(CandidateService candidateService) {
        this.candidateService = candidateService;
    }

    /**
     * Creates a new candidate profile.
     *
     * @param request validated candidate details
     * @return HTTP 201 Created with the persisted {@link CandidateResponseDTO}
     */
    @PostMapping
    public ResponseEntity<CandidateResponseDTO> createCandidate(@Valid @RequestBody CandidateRequestDTO request) {
        CandidateResponseDTO created = candidateService.createCandidate(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Retrieves all stored candidates.
     *
     * @return HTTP 200 OK with the list of {@link CandidateResponseDTO} records
     */
    @GetMapping
    public ResponseEntity<List<CandidateResponseDTO>> getAllCandidates() {
        return ResponseEntity.ok(candidateService.getAllCandidates());
    }

    /**
     * Retrieves a candidate by ID.
     *
     * @param id candidate ID
     * @return HTTP 200 OK with the matching {@link CandidateResponseDTO}
     */
    @GetMapping("/{id}")
    public ResponseEntity<CandidateResponseDTO> getCandidateById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(candidateService.getCandidateById(id));
    }

    /**
     * Updates an existing candidate profile by ID.
     *
     * @param id      candidate ID
     * @param request validated updated candidate details
     * @return HTTP 200 OK with the updated {@link CandidateResponseDTO}
     */
    @PutMapping("/{id}")
    public ResponseEntity<CandidateResponseDTO> updateCandidate(
            @PathVariable("id") Long id,
            @Valid @RequestBody CandidateRequestDTO request
    ) {
        return ResponseEntity.ok(candidateService.updateCandidate(id, request));
    }

    /**
     * Deletes a candidate profile by ID while preserving linked uploaded resumes.
     *
     * @param id candidate ID
     * @return HTTP 204 No Content
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCandidate(@PathVariable("id") Long id) {
        candidateService.deleteCandidate(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Searches candidates by full name keyword (case-insensitive).
     *
     * @param keyword candidate name keyword
     * @return HTTP 200 OK with matching {@link CandidateResponseDTO} records
     */
    @GetMapping("/search/name")
    public ResponseEntity<List<CandidateResponseDTO>> searchByName(@RequestParam("keyword") String keyword) {
        return ResponseEntity.ok(candidateService.searchByName(keyword));
    }

    /**
     * Finds a candidate by email address (case-insensitive).
     *
     * @param email candidate email
     * @return HTTP 200 OK with the matching {@link CandidateResponseDTO}
     */
    @GetMapping("/search/email")
    public ResponseEntity<CandidateResponseDTO> searchByEmail(@RequestParam("email") String email) {
        return ResponseEntity.ok(candidateService.searchByEmail(email));
    }

    /**
     * Searches candidates whose linked uploaded resumes contain the requested skill.
     *
     * @param keyword skill keyword
     * @return HTTP 200 OK with matching {@link CandidateResponseDTO} records
     */
    @GetMapping("/search/skill")
    public ResponseEntity<List<CandidateResponseDTO>> searchBySkill(@RequestParam("keyword") String keyword) {
        return ResponseEntity.ok(candidateService.searchBySkill(keyword));
    }

    /**
     * Links an uploaded resume to a candidate profile.
     *
     * @param candidateId candidate ID
     * @param resumeId    uploaded resume ID
     * @return HTTP 200 OK with the updated {@link CandidateResponseDTO}
     */
    @PostMapping("/{candidateId}/resumes/{resumeId}")
    public ResponseEntity<CandidateResponseDTO> linkResumeToCandidate(
            @PathVariable("candidateId") Long candidateId,
            @PathVariable("resumeId") Long resumeId
    ) {
        return ResponseEntity.ok(candidateService.linkResumeToCandidate(candidateId, resumeId));
    }

    /**
     * Lists all resumes linked to a candidate.
     *
     * @param candidateId candidate ID
     * @return HTTP 200 OK with the candidate's {@link ResumeSummaryDTO} list
     */
    @GetMapping("/{candidateId}/resumes")
    public ResponseEntity<List<ResumeSummaryDTO>> getCandidateResumes(@PathVariable("candidateId") Long candidateId) {
        return ResponseEntity.ok(candidateService.getResumesForCandidate(candidateId));
    }

    /**
     * Unlinks a resume from a candidate without deleting the uploaded resume record.
     *
     * @param candidateId candidate ID
     * @param resumeId    resume ID
     * @return HTTP 204 No Content
     */
    @DeleteMapping("/{candidateId}/resumes/{resumeId}")
    public ResponseEntity<Void> unlinkResumeFromCandidate(
            @PathVariable("candidateId") Long candidateId,
            @PathVariable("resumeId") Long resumeId
    ) {
        candidateService.unlinkResumeFromCandidate(candidateId, resumeId);
        return ResponseEntity.noContent().build();
    }
}
