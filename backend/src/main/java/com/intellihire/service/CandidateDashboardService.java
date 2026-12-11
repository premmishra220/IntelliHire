package com.intellihire.service;

import com.intellihire.dto.CandidateApplicationStatsDTO;
import com.intellihire.dto.CandidateDashboardDTO;
import com.intellihire.dto.CandidateProfileRequestDTO;
import com.intellihire.dto.CandidateProfileSummaryDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.ResumeRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer for authenticated candidate self-service profile management and dashboard views.
 */
@Service
public class CandidateDashboardService {

    private static final int RECENT_APPLICATIONS_LIMIT = 5;

    private final CandidateRepository candidateRepository;
    private final UserRepository userRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final ResumeRepository resumeRepository;
    private final AuditService auditService;

    public CandidateDashboardService(
            CandidateRepository candidateRepository,
            UserRepository userRepository,
            JobApplicationRepository jobApplicationRepository,
            ResumeRepository resumeRepository
    ) {
        this(candidateRepository, userRepository, jobApplicationRepository, resumeRepository, null);
    }

    @Autowired
    public CandidateDashboardService(
            CandidateRepository candidateRepository,
            UserRepository userRepository,
            JobApplicationRepository jobApplicationRepository,
            ResumeRepository resumeRepository,
            AuditService auditService
    ) {
        this.candidateRepository = candidateRepository;
        this.userRepository = userRepository;
        this.jobApplicationRepository = jobApplicationRepository;
        this.resumeRepository = resumeRepository;
        this.auditService = auditService;
    }

    /**
     * Creates a {@link Candidate} profile linked one-to-one with the authenticated {@code CANDIDATE} user.
     */
    @Transactional
    public CandidateResponseDTO createMyProfile(String authenticatedEmail, CandidateProfileRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Candidate profile request must not be null");
        }
        String email = normalizeEmail(authenticatedEmail);
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found: " + email));

        if (user.getRole() != Role.CANDIDATE) {
            throw new AccessDeniedException("Only users with CANDIDATE role can create a candidate profile");
        }
        if (candidateRepository.existsByUserId(user.getId())) {
            throw new IllegalArgumentException("Candidate profile already exists for user: " + email);
        }

        Candidate candidate = candidateRepository.findByEmailIgnoreCase(email)
                .map(existing -> {
                    if (existing.getUser() != null) {
                        throw new IllegalArgumentException("Candidate profile already exists for email: " + email);
                    }
                    existing.setUser(user);
                    return existing;
                })
                .orElseGet(() -> {
                    Candidate created = new Candidate();
                    created.setUser(user);
                    created.setEmail(user.getEmail());
                    created.setFullName(user.getFullName());
                    return created;
                });

        String resolvedName = trimToNull(request.getFullName());
        if (resolvedName != null) {
            candidate.setFullName(resolvedName);
        } else if (trimToNull(candidate.getFullName()) == null) {
            candidate.setFullName(user.getFullName());
        }
        applyOptionalFields(candidate, request);

        Candidate saved = candidateRepository.save(candidate);
        List<Resume> resumes = resumeRepository.findByCandidateIdOrderByUploadedAtDesc(saved.getId());
        return toCandidateResponseDTO(saved, resumes);
    }

    /**
     * Retrieves the authenticated candidate's own profile.
     */
    @Transactional(readOnly = true)
    public CandidateResponseDTO getMyProfile(String authenticatedEmail) {
        Candidate candidate = getCandidateByEmail(authenticatedEmail);
        List<Resume> resumes = resumeRepository.findByCandidateIdOrderByUploadedAtDesc(candidate.getId());
        return toCandidateResponseDTO(candidate, resumes);
    }

    /**
     * Updates the authenticated candidate's own profile.
     */
    @Transactional
    public CandidateResponseDTO updateMyProfile(String authenticatedEmail, CandidateProfileRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Candidate profile request must not be null");
        }
        Candidate candidate = getCandidateByEmail(authenticatedEmail);
        String resolvedName = trimToNull(request.getFullName());
        if (resolvedName != null) {
            candidate.setFullName(resolvedName);
        }
        applyOptionalFields(candidate, request);
        Candidate saved = candidateRepository.save(candidate);
        if (auditService != null) {
            auditService.recordWithFallbackEmail(
                    authenticatedEmail,
                    AuditAction.CANDIDATE_PROFILE_UPDATED,
                    "Candidate",
                    saved.getId(),
                    "Candidate updated self-service profile"
            );
        }
        List<Resume> resumes = resumeRepository.findByCandidateIdOrderByUploadedAtDesc(saved.getId());
        return toCandidateResponseDTO(saved, resumes);
    }

    /**
     * Builds the authenticated candidate's dashboard summary containing profile details,
     * application statistics, recent applications, and uploaded resumes.
     */
    @Transactional(readOnly = true)
    public CandidateDashboardDTO getDashboard(String authenticatedEmail) {
        Candidate candidate = getCandidateByEmail(authenticatedEmail);
        CandidateProfileSummaryDTO profile = toProfileSummaryDTO(candidate);
        CandidateApplicationStatsDTO stats = computeApplicationStats(candidate.getId());

        Pageable recentPage = PageRequest.of(0, RECENT_APPLICATIONS_LIMIT, Sort.by(Sort.Direction.DESC, "appliedAt"));
        List<JobApplicationResponseDTO> recentApplications = jobApplicationRepository
                .findByCandidateId(candidate.getId(), recentPage)
                .getContent()
                .stream()
                .map(this::toApplicationResponseDTO)
                .toList();

        List<ResumeSummaryDTO> uploadedResumes = resumeRepository
                .findByCandidateIdOrderByUploadedAtDesc(candidate.getId())
                .stream()
                .map(this::toResumeSummaryDTO)
                .toList();

        return new CandidateDashboardDTO(profile, stats, recentApplications, uploadedResumes);
    }

    /**
     * Lists paginated applications belonging exclusively to the authenticated candidate.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobApplicationResponseDTO> getMyApplications(
            String authenticatedEmail,
            ApplicationStatus status,
            Pageable pageable
    ) {
        Candidate candidate = getCandidateByEmail(authenticatedEmail);
        Page<JobApplication> page = status == null
                ? jobApplicationRepository.findByCandidateId(candidate.getId(), pageable)
                : jobApplicationRepository.findByCandidateIdAndStatus(candidate.getId(), status, pageable);
        List<JobApplicationResponseDTO> content = page.getContent().stream()
                .map(this::toApplicationResponseDTO)
                .toList();
        return new PagedResponseDTO<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }

    /**
     * Lists paginated uploaded resumes belonging exclusively to the authenticated candidate.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<ResumeSummaryDTO> getMyResumes(String authenticatedEmail, Pageable pageable) {
        Candidate candidate = getCandidateByEmail(authenticatedEmail);
        Page<Resume> page = resumeRepository.findByCandidateId(candidate.getId(), pageable);
        List<ResumeSummaryDTO> content = page.getContent().stream()
                .map(this::toResumeSummaryDTO)
                .toList();
        return new PagedResponseDTO<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }

    /**
     * Computes aggregated application statistics by status for the authenticated candidate.
     */
    @Transactional(readOnly = true)
    public CandidateApplicationStatsDTO getMyApplicationStats(String authenticatedEmail) {
        Candidate candidate = getCandidateByEmail(authenticatedEmail);
        return computeApplicationStats(candidate.getId());
    }

    private CandidateApplicationStatsDTO computeApplicationStats(Long candidateId) {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(status, 0L);
        }

        List<Object[]> rows = jobApplicationRepository.countApplicationsByStatusForCandidate(candidateId);
        long total = 0L;
        if (rows != null) {
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] instanceof ApplicationStatus status && row[1] instanceof Number num) {
                    long count = num.longValue();
                    counts.put(status, count);
                    total += count;
                }
            }
        }

        return new CandidateApplicationStatsDTO(
                total,
                counts.get(ApplicationStatus.APPLIED),
                counts.get(ApplicationStatus.SHORTLISTED),
                counts.get(ApplicationStatus.INTERVIEW),
                counts.get(ApplicationStatus.SELECTED),
                counts.get(ApplicationStatus.REJECTED)
        );
    }

    private Candidate getCandidateByEmail(String authenticatedEmail) {
        String email = normalizeEmail(authenticatedEmail);
        return candidateRepository.findByUserEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Candidate profile not found for user: " + email));
    }

    private void applyOptionalFields(Candidate target, CandidateProfileRequestDTO source) {
        target.setPhone(trimToNull(source.getPhone()));
        target.setLocation(trimToNull(source.getLocation()));
        target.setExperience(trimToNull(source.getExperience()));
        target.setCurrentDesignation(trimToNull(source.getCurrentDesignation()));
        target.setEducation(trimToNull(source.getEducation()));
    }

    private CandidateProfileSummaryDTO toProfileSummaryDTO(Candidate candidate) {
        Long userId = candidate.getUser() != null ? candidate.getUser().getId() : null;
        return new CandidateProfileSummaryDTO(
                candidate.getId(),
                userId,
                candidate.getFullName(),
                candidate.getEmail(),
                candidate.getPhone(),
                candidate.getLocation(),
                candidate.getExperience(),
                candidate.getCurrentDesignation(),
                candidate.getEducation(),
                candidate.getCreatedAt()
        );
    }

    private CandidateResponseDTO toCandidateResponseDTO(Candidate candidate, List<Resume> resumes) {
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

    private JobApplicationResponseDTO toApplicationResponseDTO(JobApplication application) {
        Candidate candidate = application.getCandidate();
        JobDescription job = application.getJobDescription();
        Resume resume = application.getResume();
        return new JobApplicationResponseDTO(
                application.getId(),
                candidate.getId(),
                candidate.getFullName(),
                candidate.getEmail(),
                job.getId(),
                job.getJobTitle(),
                job.getCompanyName(),
                resume.getId(),
                resume.getOriginalFileName(),
                application.getStatus(),
                application.getAppliedAt(),
                application.getUpdatedAt()
        );
    }

    private String normalizeEmail(String email) {
        String trimmed = trimToNull(email);
        if (trimmed == null) {
            throw new IllegalArgumentException("Authenticated user email must not be blank");
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
