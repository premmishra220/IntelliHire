package com.intellihire.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response payload representing a candidate profile and its linked uploaded resumes.
 */
public class CandidateResponseDTO {

    private Long id;
    private String fullName;
    private String email;
    private String phone;
    private String location;
    private String experience;
    private String currentDesignation;
    private String education;
    private LocalDateTime createdAt;
    private List<ResumeSummaryDTO> resumes;

    /**
     * Default no-argument constructor.
     */
    public CandidateResponseDTO() {
    }

    /**
     * Constructs a {@code CandidateResponseDTO} with full candidate metadata and resume summaries.
     */
    public CandidateResponseDTO(
            Long id,
            String fullName,
            String email,
            String phone,
            String location,
            String experience,
            String currentDesignation,
            String education,
            LocalDateTime createdAt,
            List<ResumeSummaryDTO> resumes
    ) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.location = location;
        this.experience = experience;
        this.currentDesignation = currentDesignation;
        this.education = education;
        this.createdAt = createdAt;
        this.resumes = resumes;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<ResumeSummaryDTO> getResumes() {
        return resumes;
    }

    public void setResumes(List<ResumeSummaryDTO> resumes) {
        this.resumes = resumes;
    }
}
