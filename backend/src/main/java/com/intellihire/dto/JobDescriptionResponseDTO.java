package com.intellihire.dto;

import java.time.LocalDateTime;

/**
 * Response payload representing a job description owned by a recruiter.
 */
public class JobDescriptionResponseDTO {

    private Long id;
    private Long recruiterId;
    private String jobTitle;
    private String companyName;
    private String jobDescription;
    private String requiredSkills;
    private String experienceRequired;
    private String location;
    private String employmentType;
    private LocalDateTime createdAt;

    public JobDescriptionResponseDTO() {
    }

    public JobDescriptionResponseDTO(
            Long id,
            Long recruiterId,
            String jobTitle,
            String companyName,
            String jobDescription,
            String requiredSkills,
            String experienceRequired,
            String location,
            String employmentType,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.recruiterId = recruiterId;
        this.jobTitle = jobTitle;
        this.companyName = companyName;
        this.jobDescription = jobDescription;
        this.requiredSkills = requiredSkills;
        this.experienceRequired = experienceRequired;
        this.location = location;
        this.employmentType = employmentType;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRecruiterId() {
        return recruiterId;
    }

    public void setRecruiterId(Long recruiterId) {
        this.recruiterId = recruiterId;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getJobDescription() {
        return jobDescription;
    }

    public void setJobDescription(String jobDescription) {
        this.jobDescription = jobDescription;
    }

    public String getRequiredSkills() {
        return requiredSkills;
    }

    public void setRequiredSkills(String requiredSkills) {
        this.requiredSkills = requiredSkills;
    }

    public String getExperienceRequired() {
        return experienceRequired;
    }

    public void setExperienceRequired(String experienceRequired) {
        this.experienceRequired = experienceRequired;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getEmploymentType() {
        return employmentType;
    }

    public void setEmploymentType(String employmentType) {
        this.employmentType = employmentType;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
