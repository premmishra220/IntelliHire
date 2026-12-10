package com.intellihire.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload used for creating and updating {@code Candidate} profiles.
 */
public class CandidateRequestDTO {

    @NotBlank(message = "Full name must not be blank")
    @Size(max = 150, message = "Full name must not exceed 150 characters")
    private String fullName;

    @NotBlank(message = "Email must not be blank")
    @Email(message = "Email must be a valid email address")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;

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

    /**
     * Default no-argument constructor.
     */
    public CandidateRequestDTO() {
    }

    /**
     * Constructs a {@code CandidateRequestDTO} with all candidate profile fields.
     */
    public CandidateRequestDTO(
            String fullName,
            String email,
            String phone,
            String location,
            String experience,
            String currentDesignation,
            String education
    ) {
        this.fullName = fullName;
        this.email = email;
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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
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
