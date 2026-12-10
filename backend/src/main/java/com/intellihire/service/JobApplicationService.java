package com.intellihire.service;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.JobApplicationRequestDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        this.jobApplicationRepository = jobApplicationRepository;
        this.candidateRepository = candidateRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
        this.resumeRepository = resumeRepository;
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
        return toResponseDTO(saved);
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
