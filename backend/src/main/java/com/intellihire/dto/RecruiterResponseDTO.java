package com.intellihire.dto;

import java.time.LocalDateTime;

/**
 * Response payload representing a recruiter profile linked to an authenticated user.
 */
public class RecruiterResponseDTO {

    private Long id;
    private Long userId;
    private String fullName;
    private String email;
    private String companyName;
    private String companyWebsite;
    private String companyDescription;
    private String industry;
    private String companyLocation;
    private String recruiterDesignation;
    private String contactInfo;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public RecruiterResponseDTO() {
    }

    public RecruiterResponseDTO(
            Long id,
            Long userId,
            String fullName,
            String email,
            String companyName,
            String companyWebsite,
            String companyDescription,
            String industry,
            String companyLocation,
            String recruiterDesignation,
            String contactInfo,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
        this.companyName = companyName;
        this.companyWebsite = companyWebsite;
        this.companyDescription = companyDescription;
        this.industry = industry;
        this.companyLocation = companyLocation;
        this.recruiterDesignation = recruiterDesignation;
        this.contactInfo = contactInfo;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getCompanyWebsite() {
        return companyWebsite;
    }

    public void setCompanyWebsite(String companyWebsite) {
        this.companyWebsite = companyWebsite;
    }

    public String getCompanyDescription() {
        return companyDescription;
    }

    public void setCompanyDescription(String companyDescription) {
        this.companyDescription = companyDescription;
    }

    public String getIndustry() {
        return industry;
    }

    public void setIndustry(String industry) {
        this.industry = industry;
    }

    public String getCompanyLocation() {
        return companyLocation;
    }

    public void setCompanyLocation(String companyLocation) {
        this.companyLocation = companyLocation;
    }

    public String getRecruiterDesignation() {
        return recruiterDesignation;
    }

    public void setRecruiterDesignation(String recruiterDesignation) {
        this.recruiterDesignation = recruiterDesignation;
    }

    public String getContactInfo() {
        return contactInfo;
    }

    public void setContactInfo(String contactInfo) {
        this.contactInfo = contactInfo;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
