package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.CandidateRequestDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.service.CandidateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing CRUD, search, and resume association endpoints for {@code Candidate} resources.
 */
@RestController
@RequestMapping("/api/candidates")
@Tag(name = "Candidate Management", description = "Candidate profile CRUD, email/name/skill search, and resume linking.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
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
    @Operation(summary = "Create candidate profile", description = "Creates a candidate profile with unique email validation. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Candidate created"),
            @ApiResponse(responseCode = "400", description = "Validation error or duplicate email")
    })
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
    @Operation(summary = "List all candidates", description = "Retrieves all candidate profiles. Requires ADMIN or RECRUITER role.")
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
    @Operation(summary = "Get candidate by ID", description = "Retrieves candidate profile and linked resume summaries. Candidates may access only their own record. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Candidate found"),
            @ApiResponse(responseCode = "403", description = "Cross-candidate access forbidden"),
            @ApiResponse(responseCode = "404", description = "Candidate not found")
    })
    @GetMapping("/{id}")
    public ResponseEntity<CandidateResponseDTO> getCandidateById(
            @Parameter(description = "Candidate ID", example = "1") @PathVariable("id") Long id
    ) {
        return ResponseEntity.ok(candidateService.getCandidateById(id));
    }

    /**
     * Updates an existing candidate profile by ID.
     *
     * @param id      candidate ID
     * @param request validated updated candidate details
     * @return HTTP 200 OK with the updated {@link CandidateResponseDTO}
     */
    @Operation(summary = "Update candidate by ID", description = "Updates candidate profile details. Candidates may update only their own record. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @PutMapping("/{id}")
    public ResponseEntity<CandidateResponseDTO> updateCandidate(
            @Parameter(description = "Candidate ID", example = "1") @PathVariable("id") Long id,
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
    @Operation(summary = "Delete candidate profile", description = "Deletes candidate profile while unlinking and preserving resume records. Requires ADMIN role.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCandidate(
            @Parameter(description = "Candidate ID", example = "1") @PathVariable("id") Long id
    ) {
        candidateService.deleteCandidate(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Searches candidates by full name keyword (case-insensitive).
     *
     * @param keyword candidate name keyword
     * @return HTTP 200 OK with matching {@link CandidateResponseDTO} records
     */
    @Operation(summary = "Search candidates by name", description = "Case-insensitive partial name match. Requires ADMIN or RECRUITER role.")
    @GetMapping("/search/name")
    public ResponseEntity<List<CandidateResponseDTO>> searchByName(
            @Parameter(description = "Name keyword", example = "Prem") @RequestParam("keyword") String keyword
    ) {
        return ResponseEntity.ok(candidateService.searchByName(keyword));
    }

    /**
     * Finds a candidate by email address (case-insensitive).
     *
     * @param email candidate email
     * @return HTTP 200 OK with the matching {@link CandidateResponseDTO}
     */
    @Operation(summary = "Find candidate by email", description = "Exact case-insensitive email lookup. Requires ADMIN or RECRUITER role.")
    @GetMapping("/search/email")
    public ResponseEntity<CandidateResponseDTO> searchByEmail(
            @Parameter(description = "Candidate email", example = "prem@example.com") @RequestParam("email") String email
    ) {
        return ResponseEntity.ok(candidateService.searchByEmail(email));
    }

    /**
     * Searches candidates whose linked uploaded resumes contain the requested skill.
     *
     * @param keyword skill keyword
     * @return HTTP 200 OK with matching {@link CandidateResponseDTO} records
     */
    @Operation(summary = "Search candidates by resume skill", description = "Boundary-aware search across linked resume extracted text. Requires ADMIN or RECRUITER role.")
    @GetMapping("/search/skill")
    public ResponseEntity<List<CandidateResponseDTO>> searchBySkill(
            @Parameter(description = "Skill keyword", example = "Java") @RequestParam("keyword") String keyword
    ) {
        return ResponseEntity.ok(candidateService.searchBySkill(keyword));
    }

    /**
     * Links an uploaded resume to a candidate profile.
     *
     * @param candidateId candidate ID
     * @param resumeId    uploaded resume ID
     * @return HTTP 200 OK with the updated {@link CandidateResponseDTO}
     */
    @Operation(summary = "Link uploaded resume to candidate", description = "Associates an existing Resume entity with a Candidate profile. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @PostMapping("/{candidateId}/resumes/{resumeId}")
    public ResponseEntity<CandidateResponseDTO> linkResumeToCandidate(
            @Parameter(description = "Candidate ID", example = "1") @PathVariable("candidateId") Long candidateId,
            @Parameter(description = "Resume ID", example = "1") @PathVariable("resumeId") Long resumeId
    ) {
        return ResponseEntity.ok(candidateService.linkResumeToCandidate(candidateId, resumeId));
    }

    /**
     * Lists all resumes linked to a candidate.
     *
     * @param candidateId candidate ID
     * @return HTTP 200 OK with the candidate's {@link ResumeSummaryDTO} list
     */
    @Operation(summary = "List candidate's linked resumes", description = "Returns resume summaries linked to the specified candidate. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @GetMapping("/{candidateId}/resumes")
    public ResponseEntity<List<ResumeSummaryDTO>> getCandidateResumes(
            @Parameter(description = "Candidate ID", example = "1") @PathVariable("candidateId") Long candidateId
    ) {
        return ResponseEntity.ok(candidateService.getResumesForCandidate(candidateId));
    }

    /**
     * Unlinks a resume from a candidate without deleting the uploaded resume record.
     *
     * @param candidateId candidate ID
     * @param resumeId    resume ID
     * @return HTTP 204 No Content
     */
    @Operation(summary = "Unlink resume from candidate", description = "Removes the candidate association without deleting the uploaded resume. Requires ADMIN, RECRUITER, or CANDIDATE role.")
    @DeleteMapping("/{candidateId}/resumes/{resumeId}")
    public ResponseEntity<Void> unlinkResumeFromCandidate(
            @Parameter(description = "Candidate ID", example = "1") @PathVariable("candidateId") Long candidateId,
            @Parameter(description = "Resume ID", example = "1") @PathVariable("resumeId") Long resumeId
    ) {
        candidateService.unlinkResumeFromCandidate(candidateId, resumeId);
        return ResponseEntity.noContent().build();
    }
}
