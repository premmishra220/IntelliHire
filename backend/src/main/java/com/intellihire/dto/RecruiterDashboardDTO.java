package com.intellihire.dto;

import java.util.List;

/**
 * Aggregated dashboard payload for an authenticated recruiter.
 */
public class RecruiterDashboardDTO {

    private RecruiterResponseDTO profile;
    private RecruiterDashboardStatsDTO statistics;
    private List<JobDescriptionResponseDTO> recentJobs;
    private List<JobApplicationResponseDTO> recentApplications;

    public RecruiterDashboardDTO() {
    }

    public RecruiterDashboardDTO(
            RecruiterResponseDTO profile,
            RecruiterDashboardStatsDTO statistics,
            List<JobDescriptionResponseDTO> recentJobs,
            List<JobApplicationResponseDTO> recentApplications
    ) {
        this.profile = profile;
        this.statistics = statistics;
        this.recentJobs = recentJobs;
        this.recentApplications = recentApplications;
    }

    public RecruiterResponseDTO getProfile() {
        return profile;
    }

    public void setProfile(RecruiterResponseDTO profile) {
        this.profile = profile;
    }

    public RecruiterDashboardStatsDTO getStatistics() {
        return statistics;
    }

    public void setStatistics(RecruiterDashboardStatsDTO statistics) {
        this.statistics = statistics;
    }

    public List<JobDescriptionResponseDTO> getRecentJobs() {
        return recentJobs;
    }

    public void setRecentJobs(List<JobDescriptionResponseDTO> recentJobs) {
        this.recentJobs = recentJobs;
    }

    public List<JobApplicationResponseDTO> getRecentApplications() {
        return recentApplications;
    }

    public void setRecentApplications(List<JobApplicationResponseDTO> recentApplications) {
        this.recentApplications = recentApplications;
    }
}
