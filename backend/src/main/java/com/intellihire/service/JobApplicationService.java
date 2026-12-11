package com.intellihire.service;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.JobApplicationRequestDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer encapsulating business logic, validation, and status transitions
 * for {@link JobApplication} entities.
 */
@Service
public class JobApplicationService {

    private static final Map<ApplicationStatus, Set<ApplicationStatus>> ALLOWED_STATUS_TRANSITIONS =
            buildAllowedStatusTransitions();

    private final JobApplicationRepository jobApplicationRepository;
    private final CandidateRepository candidateRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final ResumeRepository resumeRepository;
    private final EmailService emailService;
    private final AuditService auditService;

    private static Map<ApplicationStatus, Set<ApplicationStatus>> buildAllowedStatusTransitions() {
        Map<ApplicationStatus, Set<ApplicationStatus>> transitions = new EnumMap<>(ApplicationStatus.class);
        transitions.put(ApplicationStatus.APPLIED, Set.of(
                ApplicationStatus.SHORTLISTED,
                ApplicationStatus.INTERVIEW,
                ApplicationStatus.REJECTED
        ));
        transitions.put(ApplicationStatus.SHORTLISTED, Set.of(
                ApplicationStatus.INTERVIEW,
                ApplicationStatus.SELECTED,
                ApplicationStatus.REJECTED
        ));
        transitions.put(ApplicationStatus.INTERVIEW, Set.of(
                ApplicationStatus.SELECTED,
                ApplicationStatus.REJECTED
        ));
        transitions.put(ApplicationStatus.SELECTED, Set.of());
        transitions.put(ApplicationStatus.REJECTED, Set.of());
        return transitions;
    }

    /**
     * Constructs a {@code JobApplicationService} with all required repositories.
     *
     * @param jobApplicationRepository repository for job application persistence
     * @param candidateRepository      repository for validating candidates
     * @param jobDescriptionRepository repository for validating job descriptions
     * @param resumeRepository         repository for validating resumes
     */
    public JobApplicationService(
            JobApplicationRepository jobApplicationRepository,
            CandidateRepository candidateRepository,
            JobDescriptionRepository jobDescriptionRepository,
            ResumeRepository resumeRepository
    ) {
        this(
                jobApplicationRepository,
                candidateRepository,
                jobDescriptionRepository,
                resumeRepository,
                null,
                null
        );
    }

    public JobApplicationService(
            JobApplicationRepository jobApplicationRepository,
            CandidateRepository candidateRepository,
            JobDescriptionRepository jobDescriptionRepository,
            ResumeRepository resumeRepository,
            EmailService emailService
    ) {
        this(
                jobApplicationRepository,
                candidateRepository,
                jobDescriptionRepository,
                resumeRepository,
                emailService,
                null
        );
    }

    /**
     * Constructs a {@code JobApplicationService} with all required repositories, email, and audit services.
     */
    @Autowired
    public JobApplicationService(
            JobApplicationRepository jobApplicationRepository,
            CandidateRepository candidateRepository,
            JobDescriptionRepository jobDescriptionRepository,
            ResumeRepository resumeRepository,
            EmailService emailService,
            AuditService auditService
    ) {
        this.jobApplicationRepository = jobApplicationRepository;
        this.candidateRepository = candidateRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
        this.resumeRepository = resumeRepository;
        this.emailService = emailService;
        this.auditService = auditService;
    }

    /**
     * Submits a new job application for a candidate, validating candidate, job description,
     * resume ownership, and duplicate application constraints.
     *
     * @param request application payload containing candidate, job, and resume IDs
     * @return created {@link JobApplicationResponseDTO}
     */
    @Transactional
    public JobApplicationResponseDTO createApplication(JobApplicationRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Job application request must not be null");
        }
        Long candidateId = requirePositiveId(request.getCandidateId(), "Candidate ID");
        Long jobId = requirePositiveId(request.getJobId(), "Job ID");
        Long resumeId = requirePositiveId(request.getResumeId(), "Resume ID");

        Candidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new EntityNotFoundException("Candidate not found with id: " + candidateId));
        enforceCandidateOwnershipIfCandidateRole(candidate);

        JobDescription jobDescription = jobDescriptionRepository.findById(jobId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + jobId));

        Resume resume = resumeRepository.findById(resumeId)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + resumeId));

        Candidate resumeOwner = resume.getCandidate();
        if (resumeOwner != null && !resumeOwner.getId().equals(candidateId)) {
            throw new IllegalArgumentException(
                    "Resume with id " + resumeId + " belongs to another candidate (id: " + resumeOwner.getId() + ")"
            );
        }
        if (resumeOwner == null) {
            String candidateCallerEmail = getAuthenticatedCandidateEmailIfNotPrivileged();
            if (candidateCallerEmail != null
                    && resume.getEmail() != null
                    && !resume.getEmail().equalsIgnoreCase(candidateCallerEmail)) {
                throw new AccessDeniedException("You do not have permission to use another candidate's resume");
            }
        }

        if (jobApplicationRepository.existsByCandidateIdAndJobDescriptionId(candidateId, jobId)) {
            throw new IllegalArgumentException(
                    "Candidate with id " + candidateId + " has already applied for job id " + jobId
            );
        }

        JobApplication application = new JobApplication(
                candidate,
                jobDescription,
                resume,
                ApplicationStatus.APPLIED
        );
        JobApplication saved = jobApplicationRepository.save(application);
        notifyApplicationCreated(saved, candidate, jobDescription, resume);
        if (auditService != null) {
            auditService.record(
                    AuditAction.APPLICATION_SUBMITTED,
                    "JobApplication",
                    saved.getId(),
                    "Submitted application for job id " + jobId + " (candidate id " + candidateId + ")"
            );
        }
        return toResponseDTO(saved);
    }

    /**
     * Retrieves all job applications visible to the caller.
     * Authenticated non-admin recruiters receive only applications for their own jobs.
     *
     * @return list of {@link JobApplicationResponseDTO}
     */
    @Transactional(readOnly = true)
    public List<JobApplicationResponseDTO> getAllApplications() {
        String recruiterEmail = getAuthenticatedRecruiterEmailIfNotAdmin();
        List<JobApplication> applications = recruiterEmail != null
                ? jobApplicationRepository.findByJobDescriptionRecruiterUserEmailIgnoreCase(recruiterEmail)
                : jobApplicationRepository.findAll();
        return applications.stream()
                .map(this::toResponseDTO)
                .toList();
    }

    /**
     * Retrieves a single job application by ID.
     *
     * @param id application ID
     * @return matching {@link JobApplicationResponseDTO}
     */
    @Transactional(readOnly = true)
    public JobApplicationResponseDTO getApplicationById(Long id) {
        JobApplication application = getApplicationEntity(id);
        enforceRecruiterOwnership(application.getJobDescription());
        return toResponseDTO(application);
    }

    /**
     * Retrieves all applications submitted by a specific candidate.
     *
     * @param candidateId candidate ID
     * @return list of {@link JobApplicationResponseDTO}
     */
    @Transactional(readOnly = true)
    public List<JobApplicationResponseDTO> getApplicationsByCandidate(Long candidateId) {
        Long validCandidateId = requirePositiveId(candidateId, "Candidate ID");
        String candidateEmail = getAuthenticatedCandidateEmailIfNotPrivileged();
        if (candidateEmail != null) {
            Candidate candidate = candidateRepository.findById(validCandidateId)
                    .orElseThrow(() -> new EntityNotFoundException("Candidate not found with id: " + validCandidateId));
            if (candidate.getUser() == null || !candidate.getUser().getEmail().equalsIgnoreCase(candidateEmail)) {
                throw new AccessDeniedException("You do not have permission to view another candidate's applications");
            }
        } else if (!candidateRepository.existsById(validCandidateId)) {
            throw new EntityNotFoundException("Candidate not found with id: " + validCandidateId);
        }
        return jobApplicationRepository.findByCandidateId(validCandidateId).stream()
                .map(this::toResponseDTO)
                .toList();
    }

    /**
     * Retrieves all applications submitted for a specific job description.
     *
     * @param jobId job description ID
     * @return list of {@link JobApplicationResponseDTO}
     */
    @Transactional(readOnly = true)
    public List<JobApplicationResponseDTO> getApplicationsByJob(Long jobId) {
        Long validJobId = requirePositiveId(jobId, "Job ID");
        String recruiterEmail = getAuthenticatedRecruiterEmailIfNotAdmin();
        if (recruiterEmail != null) {
            JobDescription job = jobDescriptionRepository.findById(validJobId)
                    .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + validJobId));
            enforceRecruiterOwnership(job);
        } else if (!jobDescriptionRepository.existsById(validJobId)) {
            throw new EntityNotFoundException("Job description not found with id: " + validJobId);
        }
        return jobApplicationRepository.findByJobDescriptionId(validJobId).stream()
                .map(this::toResponseDTO)
                .toList();
    }

    /**
     * Updates the status of an existing job application according to the authorized workflow.
     *
     * @param id      application ID
     * @param request status update payload
     * @return updated {@link JobApplicationResponseDTO}
     */
    @Transactional
    public JobApplicationResponseDTO updateApplicationStatus(Long id, ApplicationStatusUpdateDTO request) {
        if (request == null || request.getStatus() == null) {
            throw new IllegalArgumentException("Application status must not be null");
        }
        JobApplication application = getApplicationEntity(id);
        enforceRecruiterOwnership(application.getJobDescription());

        ApplicationStatus currentStatus = application.getStatus();
        ApplicationStatus nextStatus = request.getStatus();
        validateStatusTransition(currentStatus, nextStatus);

        application.setStatus(nextStatus);
        JobApplication saved = jobApplicationRepository.save(application);
        if (currentStatus != nextStatus) {
            if (auditService != null) {
                auditService.record(
                        AuditAction.APPLICATION_STATUS_CHANGED,
                        "JobApplication",
                        saved.getId(),
                        "Application status changed from " + currentStatus + " to " + nextStatus
                );
            }
            if (emailService != null) {
                Candidate candidate = saved.getCandidate();
                JobDescription job = saved.getJobDescription();
                String candidateEmail = resolveCandidateEmail(candidate);
                if (candidate != null && job != null && candidateEmail != null) {
                    emailService.sendApplicationStatusUpdate(
                            candidateEmail,
                            candidate.getFullName(),
                            saved.getId(),
                            job.getJobTitle(),
                            resolveCompanyName(job),
                            currentStatus,
                            nextStatus
                    );
                }
            }
        }
        return toResponseDTO(saved);
    }

    private void notifyApplicationCreated(
            JobApplication saved,
            Candidate candidate,
            JobDescription jobDescription,
            Resume resume
    ) {
        if (emailService == null) {
            return;
        }
        String companyName = resolveCompanyName(jobDescription);
        String candidateEmail = resolveCandidateEmail(candidate);
        String resumeName = resume != null ? resume.getOriginalFileName() : null;

        if (candidateEmail != null) {
            emailService.sendJobApplicationConfirmation(
                    candidateEmail,
                    candidate != null ? candidate.getFullName() : null,
                    saved.getId(),
                    jobDescription.getJobTitle(),
                    companyName,
                    resumeName,
                    saved.getStatus()
            );
        }

        Recruiter recruiter = jobDescription.getRecruiter();
        User recruiterUser = recruiter != null ? recruiter.getUser() : null;
        if (recruiterUser != null && recruiterUser.getEmail() != null && !recruiterUser.getEmail().isBlank()) {
            emailService.sendNewApplicationRecruiterNotification(
                    recruiterUser.getEmail(),
                    recruiterUser.getFullName(),
                    saved.getId(),
                    jobDescription.getJobTitle(),
                    companyName,
                    candidate != null ? candidate.getFullName() : null,
                    candidateEmail,
                    resumeName
            );
        }
    }

    private String resolveCandidateEmail(Candidate candidate) {
        if (candidate == null) {
            return null;
        }
        if (candidate.getEmail() != null && !candidate.getEmail().isBlank()) {
            return candidate.getEmail();
        }
        if (candidate.getUser() != null && candidate.getUser().getEmail() != null && !candidate.getUser().getEmail().isBlank()) {
            return candidate.getUser().getEmail();
        }
        return null;
    }

    private String resolveCompanyName(JobDescription job) {
        if (job == null) {
            return "IntelliHire";
        }
        if (job.getCompanyName() != null && !job.getCompanyName().isBlank()) {
            return job.getCompanyName();
        }
        if (job.getRecruiter() != null && job.getRecruiter().getCompanyName() != null
                && !job.getRecruiter().getCompanyName().isBlank()) {
            return job.getRecruiter().getCompanyName();
        }
        return "IntelliHire";
    }

    /**
     * Deletes a job application by ID without deleting its candidate, job description, or resume.
     *
     * @param id application ID
     */
    @Transactional
    public void deleteApplication(Long id) {
        JobApplication application = getApplicationEntity(id);
        jobApplicationRepository.delete(application);
        if (auditService != null) {
            auditService.record(
                    AuditAction.APPLICATION_DELETED,
                    "JobApplication",
                    id,
                    "Deleted job application id " + id
            );
        }
    }

    private JobApplication getApplicationEntity(Long id) {
        Long validId = requirePositiveId(id, "Application ID");
        return jobApplicationRepository.findById(validId)
                .orElseThrow(() -> new EntityNotFoundException("Job application not found with id: " + validId));
    }

    private Long requirePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(label + " must be a positive number");
        }
        return id;
    }

    private JobApplicationResponseDTO toResponseDTO(JobApplication application) {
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

    private void validateStatusTransition(ApplicationStatus currentStatus, ApplicationStatus nextStatus) {
        if (currentStatus == null || currentStatus == nextStatus) {
            return;
        }
        Set<ApplicationStatus> allowedTargets = ALLOWED_STATUS_TRANSITIONS.getOrDefault(currentStatus, Set.of());
        if (!allowedTargets.contains(nextStatus)) {
            throw new IllegalArgumentException(
                    "Invalid application status transition from " + currentStatus + " to " + nextStatus
            );
        }
    }

    private void enforceRecruiterOwnership(JobDescription job) {
        String recruiterEmail = getAuthenticatedRecruiterEmailIfNotAdmin();
        if (recruiterEmail == null) {
            return;
        }
        Recruiter owner = job == null ? null : job.getRecruiter();
        if (owner == null || owner.getUser() == null || !owner.getUser().getEmail().equalsIgnoreCase(recruiterEmail)) {
            throw new AccessDeniedException(
                    "You do not have permission to access or modify applications for another recruiter's job"
            );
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

    private void enforceCandidateOwnershipIfCandidateRole(Candidate candidate) {
        String candidateEmail = getAuthenticatedCandidateEmailIfNotPrivileged();
        if (candidateEmail == null) {
            return;
        }
        if (candidate.getUser() == null || !candidate.getUser().getEmail().equalsIgnoreCase(candidateEmail)) {
            throw new AccessDeniedException("You can submit applications only for your own candidate profile");
        }
    }

    private String getAuthenticatedCandidateEmailIfNotPrivileged() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        boolean isPrivileged = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()) || "ROLE_RECRUITER".equals(auth.getAuthority()));
        if (isPrivileged) {
            return null;
        }
        boolean isCandidate = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_CANDIDATE".equals(auth.getAuthority()));
        return isCandidate ? authentication.getName() : null;
    }
}
