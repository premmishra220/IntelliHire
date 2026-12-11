package com.intellihire.service;

import com.intellihire.dto.CandidateRequestDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.Resume;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer encapsulating business logic, validation, search, and resume association
 * for {@link Candidate} entities.
 */
@Service
public class CandidateService {

    private static final String SKILL_BOUNDARY_CHAR_CLASS = "[a-z0-9_+#]";

    private final CandidateRepository candidateRepository;
    private final ResumeRepository resumeRepository;
    private final AuditService auditService;
    private final EmbeddingService embeddingService;

    /**
     * Constructs a {@code CandidateService} with its required repositories.
     */
    public CandidateService(CandidateRepository candidateRepository, ResumeRepository resumeRepository) {
        this(candidateRepository, resumeRepository, null, null);
    }

    /**
     * Constructs a {@code CandidateService} with repository and audit dependencies.
     */
    public CandidateService(
            CandidateRepository candidateRepository,
            ResumeRepository resumeRepository,
            AuditService auditService
    ) {
        this(candidateRepository, resumeRepository, auditService, null);
    }

    /**
     * Constructs a {@code CandidateService} with repository, audit, and embedding synchronization dependencies.
     */
    @Autowired
    public CandidateService(
            CandidateRepository candidateRepository,
            ResumeRepository resumeRepository,
            AuditService auditService,
            EmbeddingService embeddingService
    ) {
        this.candidateRepository = candidateRepository;
        this.resumeRepository = resumeRepository;
        this.auditService = auditService;
        this.embeddingService = embeddingService;
    }

    /**
     * Validates, normalizes, and persists a new {@link Candidate}.
     *
     * @param request candidate details
     * @return created {@link CandidateResponseDTO}
     */
    @Transactional
    public CandidateResponseDTO createCandidate(CandidateRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Candidate request must not be null");
        }
        String fullName = requireNonBlank(request.getFullName(), "Full name must not be null or blank");
        String email = requireNormalizedEmail(request.getEmail());

        if (candidateRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("A candidate with email '" + email + "' already exists");
        }

        Candidate candidate = new Candidate();
        applyNormalizedFields(candidate, fullName, email, request);
        Candidate saved = candidateRepository.save(candidate);
        return toResponseDTO(saved, List.of());
    }

    /**
     * Retrieves all stored candidates with summaries of their linked resumes.
     *
     * @return list of {@link CandidateResponseDTO}
     */
    @Transactional(readOnly = true)
    public List<CandidateResponseDTO> getAllCandidates() {
        return candidateRepository.findAll().stream()
                .map(candidate -> toResponseDTO(candidate, resumeRepository.findByCandidateId(candidate.getId())))
                .toList();
    }

    /**
     * Retrieves a candidate by ID along with linked resume summaries.
     *
     * @param id candidate ID
     * @return matching {@link CandidateResponseDTO}
     */
    @Transactional(readOnly = true)
    public CandidateResponseDTO getCandidateById(Long id) {
        Candidate candidate = getCandidateEntity(id);
        enforceCandidateOwnershipIfCandidateRole(candidate);
        List<Resume> linkedResumes = resumeRepository.findByCandidateId(candidate.getId());
        return toResponseDTO(candidate, linkedResumes);
    }

    /**
     * Updates an existing candidate profile identified by ID.
     *
     * @param id      candidate ID
     * @param request updated candidate payload
     * @return updated {@link CandidateResponseDTO}
     */
    @Transactional
    public CandidateResponseDTO updateCandidate(Long id, CandidateRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Candidate request must not be null");
        }
        Candidate existing = getCandidateEntity(id);
        enforceCandidateOwnershipIfCandidateRole(existing);
        String fullName = requireNonBlank(request.getFullName(), "Full name must not be null or blank");
        String email = requireNormalizedEmail(request.getEmail());

        if (candidateRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new IllegalArgumentException("Another candidate already exists with email '" + email + "'");
        }

        applyNormalizedFields(existing, fullName, email, request);
        Candidate saved = candidateRepository.save(existing);
        if (auditService != null) {
            auditService.record(
                    AuditAction.CANDIDATE_PROFILE_UPDATED,
                    "Candidate",
                    saved.getId(),
                    "Updated candidate profile id " + saved.getId()
            );
        }
        List<Resume> linkedResumes = resumeRepository.findByCandidateId(saved.getId());
        return toResponseDTO(saved, linkedResumes);
    }

    /**
     * Deletes a candidate profile while unlinking and preserving all associated uploaded resumes.
     *
     * @param id candidate ID
     */
    @Transactional
    public void deleteCandidate(Long id) {
        Candidate existing = getCandidateEntity(id);
        List<Resume> linkedResumes = resumeRepository.findByCandidateId(id);
        for (Resume resume : linkedResumes) {
            resume.setCandidate(null);
            resumeRepository.save(resume);
        }
        candidateRepository.delete(existing);
    }

    /**
     * Searches candidates by partial full name (case-insensitive).
     *
     * @param keyword name search keyword
     * @return matching {@link CandidateResponseDTO} list
     */
    @Transactional(readOnly = true)
    public List<CandidateResponseDTO> searchByName(String keyword) {
        String normalizedKeyword = requireNonBlank(keyword, "Candidate name search keyword must not be null or blank");
        return candidateRepository.findByFullNameContainingIgnoreCase(normalizedKeyword).stream()
                .map(candidate -> toResponseDTO(candidate, resumeRepository.findByCandidateId(candidate.getId())))
                .toList();
    }

    /**
     * Finds a candidate by exact email address (case-insensitive).
     *
     * @param email candidate email
     * @return matching {@link CandidateResponseDTO}
     */
    @Transactional(readOnly = true)
    public CandidateResponseDTO searchByEmail(String email) {
        String normalizedEmail = requireNormalizedEmail(email);
        Candidate candidate = candidateRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new EntityNotFoundException("Candidate not found with email: " + normalizedEmail));
        return toResponseDTO(candidate, resumeRepository.findByCandidateId(candidate.getId()));
    }

    /**
     * Searches candidates whose linked uploaded resumes contain the specified skill inside {@code extractedText}.
     * Applies boundary-aware matching so partial identifier matches (such as {@code Java} vs {@code JavaScript})
     * are avoided.
     *
     * @param skill skill keyword to search in linked resume extracted text
     * @return matching {@link CandidateResponseDTO} list
     */
    @Transactional(readOnly = true)
    public List<CandidateResponseDTO> searchBySkill(String skill) {
        String normalizedSkill = requireNonBlank(skill, "Skill search keyword must not be null or blank")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");

        List<Candidate> candidates = candidateRepository.searchBySkillInResumes(normalizedSkill);
        List<CandidateResponseDTO> matches = new ArrayList<>();
        for (Candidate candidate : candidates) {
            List<Resume> linkedResumes = resumeRepository.findByCandidateId(candidate.getId());
            boolean hasCompleteSkillMatch = linkedResumes.stream()
                    .map(Resume::getExtractedText)
                    .filter(text -> text != null && !text.isBlank())
                    .map(this::normalizeText)
                    .anyMatch(text -> containsCompleteSkill(text, normalizedSkill));
            if (hasCompleteSkillMatch) {
                matches.add(toResponseDTO(candidate, linkedResumes));
            }
        }
        return matches;
    }

    /**
     * Links an existing uploaded {@link Resume} to an existing {@link Candidate}, rejecting duplicate or
     * conflicting associations.
     *
     * @param candidateId ID of the candidate
     * @param resumeId    ID of the uploaded resume
     * @return updated {@link CandidateResponseDTO} including the newly linked resume
     */
    @Transactional
    public CandidateResponseDTO linkResumeToCandidate(Long candidateId, Long resumeId) {
        Candidate candidate = getCandidateEntity(candidateId);
        enforceCandidateOwnershipIfCandidateRole(candidate);
        Resume resume = getResumeEntity(resumeId);

        Candidate currentOwner = resume.getCandidate();
        if (currentOwner != null) {
            if (currentOwner.getId().equals(candidateId)) {
                throw new IllegalArgumentException(
                        "Resume with id " + resumeId + " is already linked to candidate id " + candidateId
                );
            }
            throw new IllegalArgumentException(
                    "Resume with id " + resumeId + " is already linked to another candidate (id: "
                            + currentOwner.getId() + ")"
            );
        }
        enforceUnlinkedResumeOwnershipIfCandidateRole(resume);

        resume.setCandidate(candidate);
        resumeRepository.save(resume);
        if (embeddingService != null) {
            embeddingService.updateResumeCandidateAssociation(resumeId, candidateId);
        }
        return toResponseDTO(candidate, resumeRepository.findByCandidateId(candidateId));
    }

    /**
     * Lists lightweight summaries for all resumes linked to the given candidate.
     *
     * @param candidateId ID of the candidate
     * @return list of {@link ResumeSummaryDTO}
     */
    @Transactional(readOnly = true)
    public List<ResumeSummaryDTO> getResumesForCandidate(Long candidateId) {
        Candidate candidate = getCandidateEntity(candidateId);
        enforceCandidateOwnershipIfCandidateRole(candidate);
        return resumeRepository.findByCandidateId(candidateId).stream()
                .map(this::toResumeSummaryDTO)
                .toList();
    }

    /**
     * Unlinks a resume from a candidate without deleting the uploaded resume record.
     *
     * @param candidateId ID of the candidate
     * @param resumeId    ID of the linked resume
     */
    @Transactional
    public void unlinkResumeFromCandidate(Long candidateId, Long resumeId) {
        Candidate candidate = getCandidateEntity(candidateId);
        enforceCandidateOwnershipIfCandidateRole(candidate);
        Resume resume = getResumeEntity(resumeId);

        Candidate currentOwner = resume.getCandidate();
        if (currentOwner == null || !currentOwner.getId().equals(candidateId)) {
            throw new IllegalArgumentException(
                    "Resume with id " + resumeId + " is not linked to candidate id " + candidateId
            );
        }

        resume.setCandidate(null);
        resumeRepository.save(resume);
        if (embeddingService != null) {
            embeddingService.updateResumeCandidateAssociation(resumeId, null);
        }
    }

    private Candidate getCandidateEntity(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Candidate ID must be a positive number");
        }
        return candidateRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Candidate not found with id: " + id));
    }

    private Resume getResumeEntity(Long resumeId) {
        if (resumeId == null || resumeId <= 0) {
            throw new IllegalArgumentException("Resume ID must be a positive number");
        }
        return resumeRepository.findById(resumeId)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + resumeId));
    }

    private void applyNormalizedFields(
            Candidate target,
            String fullName,
            String email,
            CandidateRequestDTO source
    ) {
        target.setFullName(fullName);
        target.setEmail(email);
        target.setPhone(trimToNull(source.getPhone()));
        target.setLocation(trimToNull(source.getLocation()));
        target.setExperience(trimToNull(source.getExperience()));
        target.setCurrentDesignation(trimToNull(source.getCurrentDesignation()));
        target.setEducation(trimToNull(source.getEducation()));
    }

    private CandidateResponseDTO toResponseDTO(Candidate candidate, List<Resume> resumes) {
        List<ResumeSummaryDTO> summaries = resumes == null
                ? List.of()
                : resumes.stream().map(this::toResumeSummaryDTO).toList();
        return new CandidateResponseDTO(
                candidate.getId(),
                candidate.getFullName(),
                candidate.getEmail(),
                candidate.getPhone(),
                candidate.getLocation(),
                candidate.getExperience(),
                candidate.getCurrentDesignation(),
                candidate.getEducation(),
                candidate.getCreatedAt(),
                summaries
        );
    }

    private ResumeSummaryDTO toResumeSummaryDTO(Resume resume) {
        boolean hasExtractedText = resume.getExtractedText() != null && !resume.getExtractedText().isBlank();
        return new ResumeSummaryDTO(
                resume.getId(),
                resume.getOriginalFileName(),
                resume.getFileType(),
                resume.getFileSize(),
                resume.getUploadedAt(),
                hasExtractedText
        );
    }

    private String requireNonBlank(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }

    private String requireNormalizedEmail(String email) {
        String trimmed = requireNonBlank(email, "Email must not be null or blank");
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeText(String text) {
        return text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private boolean containsCompleteSkill(String normalizedText, String normalizedSkill) {
        if (normalizedText.isEmpty() || normalizedSkill.isEmpty()) {
            return false;
        }
        String regex = "(?<!" + SKILL_BOUNDARY_CHAR_CLASS + ")"
                + Pattern.quote(normalizedSkill)
                + "(?!" + SKILL_BOUNDARY_CHAR_CLASS + ")";
        return Pattern.compile(regex).matcher(normalizedText).find();
    }

    private void enforceCandidateOwnershipIfCandidateRole(Candidate candidate) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return;
        }
        boolean isPrivileged = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()) || "ROLE_RECRUITER".equals(auth.getAuthority()));
        if (isPrivileged) {
            return;
        }
        boolean isCandidate = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_CANDIDATE".equals(auth.getAuthority()));
        if (!isCandidate) {
            return;
        }
        if (candidate.getUser() == null || !candidate.getUser().getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new AccessDeniedException("You do not have permission to access another candidate's profile");
        }
    }

    private void enforceUnlinkedResumeOwnershipIfCandidateRole(Resume resume) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return;
        }
        boolean isPrivileged = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()) || "ROLE_RECRUITER".equals(auth.getAuthority()));
        if (isPrivileged) {
            return;
        }
        boolean isCandidate = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_CANDIDATE".equals(auth.getAuthority()));
        if (!isCandidate) {
            return;
        }
        if (resume.getEmail() != null && !resume.getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new AccessDeniedException("You do not have permission to link another candidate's resume");
        }
    }
}
