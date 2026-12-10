package com.intellihire.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Request payload for submitting a new job application.
 */
public class JobApplicationRequestDTO {

    @NotNull(message = "Candidate ID must not be null")
    @Positive(message = "Candidate ID must be a positive number")
    private Long candidateId;

    @NotNull(message = "Job ID must not be null")
    @Positive(message = "Job ID must be a positive number")
    private Long jobId;

    @NotNull(message = "Resume ID must not be null")
    @Positive(message = "Resume ID must be a positive number")
    private Long resumeId;

    /**
     * Default no-argument constructor.
     */
    public JobApplicationRequestDTO() {
    }

    /**
     * Constructs a {@code JobApplicationRequestDTO} with candidate, job, and resume IDs.
     */
    public JobApplicationRequestDTO(Long candidateId, Long jobId, Long resumeId) {
        this.candidateId = candidateId;
        this.jobId = jobId;
        this.resumeId = resumeId;
    }

    public Long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(Long candidateId) {
        this.candidateId = candidateId;
    }

    public Long getJobId() {
        return jobId;
    }

    public void setJobId(Long jobId) {
        this.jobId = jobId;
    }

    public Long getResumeId() {
        return resumeId;
    }

    public void setResumeId(Long resumeId) {
        this.resumeId = resumeId;
    }
}
