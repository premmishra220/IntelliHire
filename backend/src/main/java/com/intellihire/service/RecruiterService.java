package com.intellihire.service;

import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterRequestDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer encapsulating recruiter profile management and recruiter-scoped
 * job and application access.
 */
@Service
public class RecruiterService {

    private final RecruiterRepository recruiterRepository;
    private final UserRepository userRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final AuditService auditService;

    public RecruiterService(
            RecruiterRepository recruiterRepository,
            UserRepository userRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository
    ) {
        this(recruiterRepository, userRepository, jobDescriptionRepository, jobApplicationRepository, null);
    }

    @Autowired
    public RecruiterService(
            RecruiterRepository recruiterRepository,
            UserRepository userRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository,
            AuditService auditService
    ) {
        this.recruiterRepository = recruiterRepository;
        this.userRepository = userRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
        this.jobApplicationRepository = jobApplicationRepository;
        this.auditService = auditService;
    }

    /**
     * Creates a recruiter profile linked one-to-one with the authenticated {@code RECRUITER} user.
     */
    @Transactional
    public RecruiterResponseDTO createProfile(String authenticatedEmail, RecruiterRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Recruiter profile request must not be null");
        }
        String email = normalizeEmail(authenticatedEmail);
        String companyName = requireNonBlank(request.getCompanyName(), "Company name must not be null or blank");

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found: " + email));

        if (user.getRole() != Role.RECRUITER) {
            throw new AccessDeniedException("Only users with RECRUITER role can create a recruiter profile");
        }
        if (recruiterRepository.existsByUserId(user.getId())) {
            throw new IllegalArgumentException("Recruiter profile already exists for user: " + email);
        }

        Recruiter recruiter = new Recruiter();
        recruiter.setUser(user);
        applyNormalizedFields(recruiter, companyName, request);
        Recruiter saved = recruiterRepository.save(recruiter);
        if (auditService != null) {
            auditService.recordWithFallbackEmail(
                    authenticatedEmail,
                    AuditAction.RECRUITER_PROFILE_UPDATED,
                    "Recruiter",
                    saved.getId(),
                    "Updated recruiter profile for company '" + saved.getCompanyName() + "'"
            );
        }
        return toResponseDTO(saved);
    }

    /**
     * Retrieves the authenticated recruiter's own profile.
     */
    @Transactional(readOnly = true)
    public RecruiterResponseDTO getMyProfile(String authenticatedEmail) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        return toResponseDTO(recruiter);
    }

    /**
     * Updates the authenticated recruiter's own profile.
     */
    @Transactional
    public RecruiterResponseDTO updateMyProfile(String authenticatedEmail, RecruiterRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Recruiter profile request must not be null");
        }
        String companyName = requireNonBlank(request.getCompanyName(), "Company name must not be null or blank");
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        applyNormalizedFields(recruiter, companyName, request);
        Recruiter saved = recruiterRepository.save(recruiter);
        if (auditService != null) {
            auditService.recordWithFallbackEmail(
                    authenticatedEmail,
                    AuditAction.RECRUITER_PROFILE_UPDATED,
                    "Recruiter",
                    saved.getId(),
                    "Updated recruiter profile for company '" + saved.getCompanyName() + "'"
            );
        }
        return toResponseDTO(saved);
    }

    /**
     * Retrieves a recruiter profile by ID, enforcing that non-admin recruiters can access only their own profile.
     */
    @Transactional(readOnly = true)
    public RecruiterResponseDTO getRecruiterById(Long id, String authenticatedEmail, boolean isAdmin) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Recruiter ID must be a positive number");
        }
        Recruiter recruiter = recruiterRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Recruiter not found with id: " + id));

        String callerEmail = normalizeEmail(authenticatedEmail);
        if (!isAdmin && !recruiter.getUser().getEmail().equalsIgnoreCase(callerEmail)) {
            throw new AccessDeniedException("You do not have permission to access another recruiter's profile");
        }
        return toResponseDTO(recruiter);
    }

    /**
     * Returns paginated job postings owned by the authenticated recruiter.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobDescriptionResponseDTO> getMyJobs(String authenticatedEmail, Pageable pageable) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        Page<JobDescription> page = jobDescriptionRepository.findByRecruiterId(recruiter.getId(), pageable);
        List<JobDescriptionResponseDTO> content = page.getContent().stream()
                .map(job -> toJobResponseDTO(job, recruiter.getId()))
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
     * Returns paginated applications submitted to jobs owned by the authenticated recruiter,
     * optionally filtered by {@link ApplicationStatus}.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobApplicationResponseDTO> getMyApplications(
            String authenticatedEmail,
            ApplicationStatus status,
            Pageable pageable
    ) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        Page<JobApplication> page = status == null
                ? jobApplicationRepository.findByJobDescriptionRecruiterId(recruiter.getId(), pageable)
                : jobApplicationRepository.findByJobDescriptionRecruiterIdAndStatus(recruiter.getId(), status, pageable);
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

    private Recruiter getRecruiterByEmail(String authenticatedEmail) {
        String email = normalizeEmail(authenticatedEmail);
        return recruiterRepository.findByUserEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Recruiter profile not found for user: " + email));
    }

    private void applyNormalizedFields(Recruiter target, String companyName, RecruiterRequestDTO source) {
        target.setCompanyName(companyName);
        target.setCompanyWebsite(trimToNull(source.getCompanyWebsite()));
        target.setCompanyDescription(trimToNull(source.getCompanyDescription()));
        target.setIndustry(trimToNull(source.getIndustry()));
        target.setCompanyLocation(trimToNull(source.getCompanyLocation()));
        target.setRecruiterDesignation(trimToNull(source.getRecruiterDesignation()));
        target.setContactInfo(trimToNull(source.getContactInfo()));
    }

    private RecruiterResponseDTO toResponseDTO(Recruiter recruiter) {
        User user = recruiter.getUser();
        return new RecruiterResponseDTO(
                recruiter.getId(),
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                recruiter.getCompanyName(),
                recruiter.getCompanyWebsite(),
                recruiter.getCompanyDescription(),
                recruiter.getIndustry(),
                recruiter.getCompanyLocation(),
                recruiter.getRecruiterDesignation(),
                recruiter.getContactInfo(),
                recruiter.getCreatedAt(),
                recruiter.getUpdatedAt()
        );
    }

    private JobDescriptionResponseDTO toJobResponseDTO(JobDescription job, Long recruiterId) {
        return new JobDescriptionResponseDTO(
                job.getId(),
                recruiterId,
                job.getJobTitle(),
                job.getCompanyName(),
                job.getJobDescription(),
                job.getRequiredSkills(),
                job.getExperienceRequired(),
                job.getLocation(),
                job.getEmploymentType(),
                job.getCreatedAt(),
                job.isActive()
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
        return requireNonBlank(email, "Authenticated user email must not be blank").toLowerCase(Locale.ROOT);
    }

    private String requireNonBlank(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
