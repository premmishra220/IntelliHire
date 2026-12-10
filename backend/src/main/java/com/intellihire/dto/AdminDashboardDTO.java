package com.intellihire.dto;

import java.util.List;

/**
 * Aggregated overview payload for the administrator dashboard.
 */
public class AdminDashboardDTO {

    private AdminDashboardStatsDTO statistics;
    private List<UserResponseDTO> recentUsers;
    private List<JobApplicationResponseDTO> recentApplications;
    private List<JobDescriptionResponseDTO> recentJobs;

    public AdminDashboardDTO() {
    }

    public AdminDashboardDTO(
            AdminDashboardStatsDTO statistics,
            List<UserResponseDTO> recentUsers,
            List<JobApplicationResponseDTO> recentApplications,
            List<JobDescriptionResponseDTO> recentJobs
    ) {
        this.statistics = statistics;
        this.recentUsers = recentUsers;
        this.recentApplications = recentApplications;
        this.recentJobs = recentJobs;
    }

    public AdminDashboardStatsDTO getStatistics() {
        return statistics;
    }

    public void setStatistics(AdminDashboardStatsDTO statistics) {
        this.statistics = statistics;
    }

    public List<UserResponseDTO> getRecentUsers() {
        return recentUsers;
    }

    public void setRecentUsers(List<UserResponseDTO> recentUsers) {
        this.recentUsers = recentUsers;
    }

    public List<JobApplicationResponseDTO> getRecentApplications() {
        return recentApplications;
    }

    public void setRecentApplications(List<JobApplicationResponseDTO> recentApplications) {
        this.recentApplications = recentApplications;
    }

    public List<JobDescriptionResponseDTO> getRecentJobs() {
        return recentJobs;
    }

    public void setRecentJobs(List<JobDescriptionResponseDTO> recentJobs) {
        this.recentJobs = recentJobs;
    }
}
