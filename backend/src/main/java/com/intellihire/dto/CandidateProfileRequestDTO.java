package com.intellihire.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload for an authenticated candidate to create or update their profile.
 */
public class CandidateProfileRequestDTO {

    @Size(max = 150, message = "Full name must not exceed 150 characters")
    private String fullName;

    @Size(max = 30, message = "Phone must not exceed 30 characters")
    @Pattern(regexp = "^$|^[+0-9()\\s-]{7,30}$", message = "Phone number format is invalid")
    private String phone;

    @Size(max = 150, message = "Location must not exceed 150 characters")
    private String location;

    @Size(max = 100, message = "Experience must not exceed 100 characters")
    private String experience;

    @Size(max = 150, message = "Current designation must not exceed 150 characters")
    private String currentDesignation;

    @Size(max = 255, message = "Education must not exceed 255 characters")
    private String education;

    public CandidateProfileRequestDTO() {
    }

    public CandidateProfileRequestDTO(
            String fullName,
            String phone,
            String location,
            String experience,
            String currentDesignation,
            String education
    ) {
        this.fullName = fullName;
        this.phone = phone;
        this.location = location;
        this.experience = experience;
        this.currentDesignation = currentDesignation;
        this.education = education;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getExperience() {
        return experience;
    }

    public void setExperience(String experience) {
        this.experience = experience;
    }

    public String getCurrentDesignation() {
        return currentDesignation;
    }

    public void setCurrentDesignation(String currentDesignation) {
        this.currentDesignation = currentDesignation;
    }

    public String getEducation() {
        return education;
    }

    public void setEducation(String education) {
        this.education = education;
    }
}
