package com.intellihire.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload for creating and updating a recruiter's company profile.
 */
public class RecruiterRequestDTO {

    @NotBlank(message = "Company name must not be blank")
    @Size(max = 150, message = "Company name must not exceed 150 characters")
    private String companyName;

    @Size(max = 255, message = "Company website must not exceed 255 characters")
    @Pattern(
            regexp = "^$|^https?://[^\\s/$.?#].[^\\s]*$",
            message = "Company website must be a valid HTTP or HTTPS URL"
    )
    private String companyWebsite;

    private String companyDescription;

    @Size(max = 120, message = "Industry must not exceed 120 characters")
    private String industry;

    @Size(max = 150, message = "Company location must not exceed 150 characters")
    private String companyLocation;

    @Size(max = 150, message = "Recruiter designation must not exceed 150 characters")
    private String recruiterDesignation;

    @Size(max = 255, message = "Contact information must not exceed 255 characters")
    private String contactInfo;

    public RecruiterRequestDTO() {
    }

    public RecruiterRequestDTO(
            String companyName,
            String companyWebsite,
            String companyDescription,
            String industry,
            String companyLocation,
            String recruiterDesignation,
            String contactInfo
    ) {
        this.companyName = companyName;
        this.companyWebsite = companyWebsite;
        this.companyDescription = companyDescription;
        this.industry = industry;
        this.companyLocation = companyLocation;
        this.recruiterDesignation = recruiterDesignation;
        this.contactInfo = contactInfo;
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
}
