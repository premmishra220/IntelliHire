package com.intellihire.service;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.JobApplicationRequestDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer encapsulating business logic, validation, and status transitions
 * for {@link JobApplication} entities.
 */
@Service
public class JobApplicationService {

    private final JobApplicationRepository jobApplicationRepository;
    private final CandidateRepository candidateRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final ResumeRepository resumeRepository;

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
     * Retrieves all job applications.
     *
     * @return list of {@link JobApplicationResponseDTO}
     */
    @Transactional(readOnly = true)
    public List<JobApplicationResponseDTO> getAllApplications() {
        return jobApplicationRepository.findAll().stream()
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
        if (!candidateRepository.existsById(validCandidateId)) {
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
        if (!jobDescriptionRepository.existsById(validJobId)) {
            throw new EntityNotFoundException("Job description not found with id: " + validJobId);
        }
        return jobApplicationRepository.findByJobDescriptionId(validJobId).stream()
                .map(this::toResponseDTO)
                .toList();
    }

    /**
     * Updates the status of an existing job application.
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
        application.setStatus(request.getStatus());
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
}
