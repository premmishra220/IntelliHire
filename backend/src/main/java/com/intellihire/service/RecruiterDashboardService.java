package com.intellihire.service;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterDashboardDTO;
import com.intellihire.dto.RecruiterDashboardStatsDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.User;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer for recruiter dashboard analytics, recruiter-scoped job lifecycle management,
 * and applicant review/status management.
 */
@Service
public class RecruiterDashboardService {

    private static final int RECENT_LIMIT = 5;
    private static final int MAX_RECENT_LIMIT = 50;

    private final RecruiterRepository recruiterRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final JobDescriptionService jobDescriptionService;
    private final JobApplicationService jobApplicationService;
    private final CandidateService candidateService;
    private final AuditService auditService;

    public RecruiterDashboardService(
            RecruiterRepository recruiterRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository,
            JobDescriptionService jobDescriptionService,
            JobApplicationService jobApplicationService,
            CandidateService candidateService
    ) {
        this(
                recruiterRepository,
                jobDescriptionRepository,
                jobApplicationRepository,
                jobDescriptionService,
                jobApplicationService,
                candidateService,
                null
        );
    }

    @Autowired
    public RecruiterDashboardService(
            RecruiterRepository recruiterRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository,
            JobDescriptionService jobDescriptionService,
            JobApplicationService jobApplicationService,
            CandidateService candidateService,
            AuditService auditService
    ) {
        this.recruiterRepository = recruiterRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
        this.jobApplicationRepository = jobApplicationRepository;
        this.jobDescriptionService = jobDescriptionService;
        this.jobApplicationService = jobApplicationService;
        this.candidateService = candidateService;
        this.auditService = auditService;
    }

    /**
     * Returns the aggregated dashboard view for the authenticated recruiter.
     */
    @Transactional(readOnly = true)
    public RecruiterDashboardDTO getDashboard(String authenticatedEmail) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        RecruiterResponseDTO profile = toRecruiterResponseDTO(recruiter);
        RecruiterDashboardStatsDTO stats = computeStats(recruiter.getId());

        List<JobDescriptionResponseDTO> recentJobs = jobDescriptionRepository
                .findByRecruiterId(
                        recruiter.getId(),
                        PageRequest.of(0, RECENT_LIMIT, Sort.by(Sort.Direction.DESC, "createdAt", "id"))
                )
                .getContent()
                .stream()
                .map(this::toJobResponseDTO)
                .toList();

        List<JobApplicationResponseDTO> recentApplications = getRecentApplicationsForRecruiter(
                recruiter.getId(),
                RECENT_LIMIT
        );

        return new RecruiterDashboardDTO(profile, stats, recentJobs, recentApplications);
    }

    /**
     * Lists paginated, searchable, and filterable jobs belonging strictly to the authenticated recruiter.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobDescriptionResponseDTO> getDashboardJobs(
            String authenticatedEmail,
            String keyword,
            Boolean active,
            String location,
            Pageable pageable
    ) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        Page<JobDescription> page = jobDescriptionRepository.searchRecruiterJobs(
                recruiter.getId(),
                trimToNull(keyword),
                active,
                trimToNull(location),
                pageable
        );
        return toPagedResponse(page, this::toJobResponseDTO);
    }

    /**
     * Lists paginated applications for the authenticated recruiter's jobs with optional status and job filters.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobApplicationResponseDTO> getDashboardApplications(
            String authenticatedEmail,
            ApplicationStatus status,
            Long jobId,
            Pageable pageable
    ) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        Long validatedJobId = null;
        if (jobId != null) {
            validatedJobId = getOwnedJobEntity(recruiter, jobId).getId();
        }
        Page<JobApplication> page = jobApplicationRepository.findRecruiterApplicationsFiltered(
                recruiter.getId(),
                status,
                validatedJobId,
                pageable
        );
        return toPagedResponse(page, this::toApplicationResponseDTO);
    }

    /**
     * Returns aggregated job and application statistics for the authenticated recruiter.
     */
    @Transactional(readOnly = true)
    public RecruiterDashboardStatsDTO getDashboardStatistics(String authenticatedEmail) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        return computeStats(recruiter.getId());
    }

    /**
     * Returns the most recent job applications submitted for the authenticated recruiter's jobs.
     */
    @Transactional(readOnly = true)
    public List<JobApplicationResponseDTO> getRecentApplications(String authenticatedEmail, int limit) {
        if (limit <= 0 || limit > MAX_RECENT_LIMIT) {
            throw new IllegalArgumentException("Limit must be between 1 and " + MAX_RECENT_LIMIT);
        }
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        return getRecentApplicationsForRecruiter(recruiter.getId(), limit);
    }

    /**
     * Creates a new job posting linked strictly to the authenticated recruiter.
     */
    @Transactional
    public JobDescriptionResponseDTO createMyJob(String authenticatedEmail, JobDescription jobRequest) {
        if (jobRequest == null) {
            throw new IllegalArgumentException("Job description must not be null");
        }
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        jobRequest.setRecruiter(recruiter);
        JobDescription created = jobDescriptionService.createJob(jobRequest);
        return toJobResponseDTO(created);
    }

    /**
     * Retrieves a single job posting owned by the authenticated recruiter.
     */
    @Transactional(readOnly = true)
    public JobDescriptionResponseDTO getMyJobById(String authenticatedEmail, Long jobId) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        JobDescription job = getOwnedJobEntity(recruiter, jobId);
        return toJobResponseDTO(job);
    }

    /**
     * Updates a job posting owned by the authenticated recruiter.
     */
    @Transactional
    public JobDescriptionResponseDTO updateMyJob(
            String authenticatedEmail,
            Long jobId,
            JobDescription updatedRequest
    ) {
        if (updatedRequest == null) {
            throw new IllegalArgumentException("Updated job description must not be null");
        }
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        getOwnedJobEntity(recruiter, jobId);
        updatedRequest.setRecruiter(null);
        JobDescription updated = jobDescriptionService.updateJob(jobId, updatedRequest);
        return toJobResponseDTO(updated);
    }

    /**
     * Deletes a job posting owned by the authenticated recruiter.
     */
    @Transactional
    public void deleteMyJob(String authenticatedEmail, Long jobId) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        getOwnedJobEntity(recruiter, jobId);
        jobDescriptionService.deleteJob(jobId);
    }

    /**
     * Activates or deactivates a job posting owned by the authenticated recruiter.
     */
    @Transactional
    public JobDescriptionResponseDTO updateMyJobStatus(
            String authenticatedEmail,
            Long jobId,
            JobStatusUpdateDTO request
    ) {
        if (request == null || request.getActive() == null) {
            throw new IllegalArgumentException("Active status is required");
        }
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        JobDescription job = getOwnedJobEntity(recruiter, jobId);
        job.setActive(request.getActive());
        JobDescription saved = jobDescriptionRepository.save(job);
        if (auditService != null) {
            auditService.recordWithFallbackEmail(
                    authenticatedEmail,
                    AuditAction.JOB_STATUS_CHANGED,
                    "JobDescription",
                    saved.getId(),
                    "Recruiter set job '" + saved.getJobTitle() + "' active=" + saved.isActive()
            );
        }
        return toJobResponseDTO(saved);
    }

    /**
     * Retrieves the applicant candidate profile and linked resume summaries for an application owned by this recruiter.
     */
    @Transactional(readOnly = true)
    public CandidateResponseDTO getApplicantCandidateDetails(String authenticatedEmail, Long applicationId) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        JobApplication application = getOwnedApplicationEntity(recruiter, applicationId);
        if (application.getCandidate() == null) {
            throw new EntityNotFoundException("Candidate not found for application id: " + applicationId);
        }
        return candidateService.getCandidateById(application.getCandidate().getId());
    }

    /**
     * Updates an application's status after enforcing recruiter ownership of the target job posting.
     */
    @Transactional
    public JobApplicationResponseDTO updateApplicationStatus(
            String authenticatedEmail,
            Long applicationId,
            ApplicationStatusUpdateDTO request
    ) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        getOwnedApplicationEntity(recruiter, applicationId);
        return jobApplicationService.updateApplicationStatus(applicationId, request);
    }

    private List<JobApplicationResponseDTO> getRecentApplicationsForRecruiter(Long recruiterId, int limit) {
        Page<JobApplication> page = jobApplicationRepository.findByJobDescriptionRecruiterId(
                recruiterId,
                PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "appliedAt", "id"))
        );
        return page.getContent().stream()
                .map(this::toApplicationResponseDTO)
                .toList();
    }

    private RecruiterDashboardStatsDTO computeStats(Long recruiterId) {
        long totalJobs = jobDescriptionRepository.countByRecruiterId(recruiterId);
        long activeJobs = jobDescriptionRepository.countByRecruiterIdAndActiveTrue(recruiterId);

        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(status, 0L);
        }

        List<Object[]> rows = jobApplicationRepository.countApplicationsByStatusForRecruiter(recruiterId);
        long totalApplications = 0L;
        if (rows != null) {
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] instanceof ApplicationStatus status && row[1] instanceof Number num) {
                    long count = num.longValue();
                    counts.put(status, count);
                    totalApplications += count;
                }
            }
        }

        return new RecruiterDashboardStatsDTO(
                totalJobs,
                activeJobs,
                totalApplications,
                counts.get(ApplicationStatus.SHORTLISTED),
                counts.get(ApplicationStatus.INTERVIEW),
                counts.get(ApplicationStatus.SELECTED),
                counts.get(ApplicationStatus.REJECTED)
        );
    }

    private Recruiter getRecruiterByEmail(String authenticatedEmail) {
        String email = normalizeEmail(authenticatedEmail);
        return recruiterRepository.findByUserEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Recruiter profile not found for user: " + email));
    }

    private JobDescription getOwnedJobEntity(Recruiter recruiter, Long jobId) {
        Long validJobId = requirePositiveId(jobId, "Job ID");
        JobDescription job = jobDescriptionRepository.findById(validJobId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + validJobId));
        if (job.getRecruiter() == null || !job.getRecruiter().getId().equals(recruiter.getId())) {
            throw new AccessDeniedException("You do not have permission to access another recruiter's job");
        }
        return job;
    }

    private JobApplication getOwnedApplicationEntity(Recruiter recruiter, Long applicationId) {
        Long validAppId = requirePositiveId(applicationId, "Application ID");
        JobApplication application = jobApplicationRepository.findById(validAppId)
                .orElseThrow(() -> new EntityNotFoundException("Job application not found with id: " + validAppId));
        JobDescription job = application.getJobDescription();
        if (job == null || job.getRecruiter() == null || !job.getRecruiter().getId().equals(recruiter.getId())) {
            throw new AccessDeniedException("You do not have permission to access applications for another recruiter's job");
        }
        return application;
    }

    private Long requirePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(label + " must be a positive number");
        }
        return id;
    }

    private String normalizeEmail(String email) {
        String normalized = trimToNull(email);
        if (normalized == null) {
            throw new IllegalArgumentException("Authenticated user email must not be null or blank");
        }
        return normalized.toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private <E, D> PagedResponseDTO<D> toPagedResponse(Page<E> page, Function<E, D> mapper) {
        List<D> content = page.getContent().stream().map(mapper).toList();
        return new PagedResponseDTO<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }

    private RecruiterResponseDTO toRecruiterResponseDTO(Recruiter recruiter) {
        User user = recruiter.getUser();
        return new RecruiterResponseDTO(
                recruiter.getId(),
                user != null ? user.getId() : null,
                user != null ? user.getFullName() : null,
                user != null ? user.getEmail() : null,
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

    private JobDescriptionResponseDTO toJobResponseDTO(JobDescription job) {
        return new JobDescriptionResponseDTO(
                job.getId(),
                job.getRecruiter() != null ? job.getRecruiter().getId() : null,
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
                candidate != null ? candidate.getId() : null,
                candidate != null ? candidate.getFullName() : null,
                candidate != null ? candidate.getEmail() : null,
                job != null ? job.getId() : null,
                job != null ? job.getJobTitle() : null,
                job != null ? job.getCompanyName() : null,
                resume != null ? resume.getId() : null,
                resume != null ? resume.getOriginalFileName() : null,
                application.getStatus(),
                application.getAppliedAt(),
                application.getUpdatedAt()
        );
    }
}
