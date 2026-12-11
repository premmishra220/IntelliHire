package com.intellihire.service;

import com.intellihire.entity.AuditAction;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer encapsulating business logic and persistence operations for {@link JobDescription} entities.
 */
@Service
public class JobDescriptionService {

    private final JobDescriptionRepository jobDescriptionRepository;
    private final RecruiterRepository recruiterRepository;
    private final AuditService auditService;
    private final EmbeddingService embeddingService;

    /**
     * Constructs a {@code JobDescriptionService} with its required repository dependency.
     *
     * @param jobDescriptionRepository repository used for job description CRUD and search queries
     */
    public JobDescriptionService(JobDescriptionRepository jobDescriptionRepository) {
        this(jobDescriptionRepository, null, null, null);
    }

    /**
     * Constructs a {@code JobDescriptionService} with optional recruiter ownership resolution.
     */
    public JobDescriptionService(
            JobDescriptionRepository jobDescriptionRepository,
            RecruiterRepository recruiterRepository
    ) {
        this(jobDescriptionRepository, recruiterRepository, null, null);
    }

    /**
     * Constructs a {@code JobDescriptionService} with recruiter ownership resolution and audit logging.
     */
    public JobDescriptionService(
            JobDescriptionRepository jobDescriptionRepository,
            RecruiterRepository recruiterRepository,
            AuditService auditService
    ) {
        this(jobDescriptionRepository, recruiterRepository, auditService, null);
    }

    /**
     * Constructs a {@code JobDescriptionService} with recruiter ownership, audit logging, and embedding synchronization.
     */
    @Autowired
    public JobDescriptionService(
            JobDescriptionRepository jobDescriptionRepository,
            RecruiterRepository recruiterRepository,
            AuditService auditService,
            EmbeddingService embeddingService
    ) {
        this.jobDescriptionRepository = jobDescriptionRepository;
        this.recruiterRepository = recruiterRepository;
        this.auditService = auditService;
        this.embeddingService = embeddingService;
    }

    /**
     * Validates, normalizes, and persists a new {@link JobDescription}.
     * When invoked by an authenticated {@code RECRUITER}, links the job to the recruiter's profile.
     *
     * @param job job description details to create
     * @return the persisted {@link JobDescription} with generated ID and timestamp
     * @throws IllegalArgumentException if {@code job} or its required fields are missing
     */
    @Transactional
    public JobDescription createJob(JobDescription job) {
        validateJobInput(job);
        JobDescription newJob = new JobDescription();
        applyNormalizedFields(newJob, job);

        Recruiter owningRecruiter = resolveOwningRecruiterForCreate();
        if (owningRecruiter != null) {
            newJob.setRecruiter(owningRecruiter);
            if (newJob.getCompanyName() == null) {
                newJob.setCompanyName(owningRecruiter.getCompanyName());
            }
        }
        JobDescription saved = jobDescriptionRepository.save(newJob);
        if (embeddingService != null) {
            embeddingService.syncJobEmbeddingsSafely(saved);
        }
        if (auditService != null) {
            auditService.record(
                    AuditAction.JOB_CREATED,
                    "JobDescription",
                    saved.getId(),
                    "Created job posting '" + saved.getJobTitle() + "'"
            );
        }
        return saved;
    }

    /**
     * Retrieves all stored job descriptions.
     *
     * @return list of all {@link JobDescription} records
     */
    @Transactional(readOnly = true)
    public List<JobDescription> getAllJobs() {
        return jobDescriptionRepository.findAll();
    }

    /**
     * Retrieves a job description by its ID.
     *
     * @param id ID of the job description
     * @return matching {@link JobDescription}
     * @throws IllegalArgumentException if {@code id} is {@code null} or non-positive
     * @throws EntityNotFoundException  if no job description exists with the given ID
     */
    @Transactional(readOnly = true)
    public JobDescription getJobById(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Job ID must be a positive number");
        }
        return jobDescriptionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + id));
    }

    /**
     * Updates an existing job description identified by its ID.
     *
     * @param id         ID of the existing job description
     * @param updatedJob updated field values
     * @return the updated and persisted {@link JobDescription}
     * @throws IllegalArgumentException if {@code id} or {@code updatedJob} is invalid
     * @throws EntityNotFoundException  if no job description exists with the given ID
     */
    @Transactional
    public JobDescription updateJob(Long id, JobDescription updatedJob) {
        JobDescription existingJob = getJobById(id);
        enforceRecruiterOwnership(existingJob);
        validateJobInput(updatedJob);
        applyNormalizedFields(existingJob, updatedJob);
        JobDescription saved = jobDescriptionRepository.save(existingJob);
        if (embeddingService != null) {
            embeddingService.syncJobEmbeddingsSafely(saved);
        }
        if (auditService != null) {
            auditService.record(
                    AuditAction.JOB_UPDATED,
                    "JobDescription",
                    saved.getId(),
                    "Updated job posting '" + saved.getJobTitle() + "'"
            );
        }
        return saved;
    }

    /**
     * Deletes an existing job description by its ID.
     *
     * @param id ID of the job description to delete
     * @throws IllegalArgumentException if {@code id} is {@code null} or non-positive
     * @throws EntityNotFoundException  if no job description exists with the given ID
     */
    @Transactional
    public void deleteJob(Long id) {
        JobDescription existingJob = getJobById(id);
        enforceRecruiterOwnership(existingJob);
        String title = existingJob.getJobTitle();
        jobDescriptionRepository.delete(existingJob);
        if (embeddingService != null) {
            embeddingService.deleteJobEmbeddings(id);
        }
        if (auditService != null) {
            auditService.record(
                    AuditAction.JOB_DELETED,
                    "JobDescription",
                    id,
                    "Deleted job posting '" + title + "'"
            );
        }
    }

    /**
     * Searches for job descriptions by company name (case-insensitive).
     *
     * @param companyName company name to filter by
     * @return list of matching {@link JobDescription} records
     * @throws IllegalArgumentException if {@code companyName} is {@code null} or blank
     */
    @Transactional(readOnly = true)
    public List<JobDescription> searchByCompany(String companyName) {
        String normalizedCompany = requireNonBlank(companyName, "Company name must not be null or blank");
        return jobDescriptionRepository.findByCompanyNameIgnoreCase(normalizedCompany);
    }

    /**
     * Searches for job descriptions whose title contains the given keyword (case-insensitive).
     *
     * @param jobTitle keyword to match within job titles
     * @return list of matching {@link JobDescription} records
     * @throws IllegalArgumentException if {@code jobTitle} is {@code null} or blank
     */
    @Transactional(readOnly = true)
    public List<JobDescription> searchByTitle(String jobTitle) {
        String normalizedTitle = requireNonBlank(jobTitle, "Job title search keyword must not be null or blank");
        return jobDescriptionRepository.findByJobTitleContainingIgnoreCase(normalizedTitle);
    }

    private void validateJobInput(JobDescription job) {
        if (job == null) {
            throw new IllegalArgumentException("Job description must not be null");
        }
        requireNonBlank(job.getJobTitle(), "Job title must not be null or blank");
        requireNonBlank(job.getJobDescription(), "Job description text must not be null or blank");
    }

    private void applyNormalizedFields(JobDescription target, JobDescription source) {
        target.setJobTitle(source.getJobTitle().trim());
        target.setCompanyName(trimToNull(source.getCompanyName()));
        target.setJobDescription(source.getJobDescription().trim());
        target.setRequiredSkills(trimToNull(source.getRequiredSkills()));
        target.setExperienceRequired(trimToNull(source.getExperienceRequired()));
        target.setLocation(trimToNull(source.getLocation()));
        target.setEmploymentType(trimToNull(source.getEmploymentType()));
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

    private Recruiter resolveOwningRecruiterForCreate() {
        String recruiterEmail = getAuthenticatedRecruiterEmailIfNotAdmin();
        if (recruiterEmail == null || recruiterRepository == null) {
            return null;
        }
        return recruiterRepository.findByUserEmailIgnoreCase(recruiterEmail)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Recruiter profile must be created before posting a job"
                ));
    }

    private void enforceRecruiterOwnership(JobDescription job) {
        String recruiterEmail = getAuthenticatedRecruiterEmailIfNotAdmin();
        if (recruiterEmail == null) {
            return;
        }
        Recruiter owner = job.getRecruiter();
        if (owner == null || owner.getUser() == null || !owner.getUser().getEmail().equalsIgnoreCase(recruiterEmail)) {
            throw new AccessDeniedException("You do not have permission to modify another recruiter's job");
        }
    }

    private String getAuthenticatedRecruiterEmailIfNotAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()));
        if (isAdmin) {
            return null;
        }
        boolean isRecruiter = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_RECRUITER".equals(auth.getAuthority()));
        return isRecruiter ? authentication.getName() : null;
    }
}
