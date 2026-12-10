package com.intellihire.dto;

import java.util.List;

/**
 * Data transfer object representing the result of matching a candidate resume against a job description.
 */
public class ResumeJobMatchDTO {

    private Long resumeId;
    private Long jobId;
    private String candidateName;
    private String jobTitle;
    private List<String> matchedSkills;
    private List<String> missingSkills;
    private double matchPercentage;
    private String matchExplanation;

    /**
     * Default no-argument constructor.
     */
    public ResumeJobMatchDTO() {
    }

    /**
     * Constructs a {@code ResumeJobMatchDTO} with all matching details.
     *
     * @param resumeId         ID of the evaluated resume
     * @param jobId            ID of the target job description
     * @param candidateName    name of the candidate
     * @param jobTitle         title of the job description
     * @param matchedSkills    skills present in both the resume and job requirements
     * @param missingSkills    required job skills not demonstrated in the resume
     * @param matchPercentage  overall match score percentage
     * @param matchExplanation summary explanation of the matching result
     */
    public ResumeJobMatchDTO(
            Long resumeId,
            Long jobId,
            String candidateName,
            String jobTitle,
            List<String> matchedSkills,
            List<String> missingSkills,
            double matchPercentage,
            String matchExplanation
    ) {
        this.resumeId = resumeId;
        this.jobId = jobId;
        this.candidateName = candidateName;
        this.jobTitle = jobTitle;
        this.matchedSkills = matchedSkills;
        this.missingSkills = missingSkills;
        this.matchPercentage = matchPercentage;
        this.matchExplanation = matchExplanation;
    }

    public Long getResumeId() {
        return resumeId;
    }

    public void setResumeId(Long resumeId) {
        this.resumeId = resumeId;
    }

    public Long getJobId() {
        return jobId;
    }

    public void setJobId(Long jobId) {
        this.jobId = jobId;
    }

    public String getCandidateName() {
        return candidateName;
    }

    public void setCandidateName(String candidateName) {
        this.candidateName = candidateName;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public List<String> getMatchedSkills() {
        return matchedSkills;
    }

    public void setMatchedSkills(List<String> matchedSkills) {
        this.matchedSkills = matchedSkills;
    }

    public List<String> getMissingSkills() {
        return missingSkills;
    }

    public void setMissingSkills(List<String> missingSkills) {
        this.missingSkills = missingSkills;
    }

    public double getMatchPercentage() {
        return matchPercentage;
    }

    public void setMatchPercentage(double matchPercentage) {
        this.matchPercentage = matchPercentage;
    }

    public String getMatchExplanation() {
        return matchExplanation;
    }

    public void setMatchExplanation(String matchExplanation) {
        this.matchExplanation = matchExplanation;
    }
}
