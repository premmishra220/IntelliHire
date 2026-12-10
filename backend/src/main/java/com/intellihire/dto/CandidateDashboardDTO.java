package com.intellihire.dto;

import java.util.List;

/**
 * Aggregated dashboard payload for an authenticated candidate.
 */
public class CandidateDashboardDTO {

    private CandidateProfileSummaryDTO profile;
    private CandidateApplicationStatsDTO applicationStats;
    private List<JobApplicationResponseDTO> recentApplications;
    private List<ResumeSummaryDTO> uploadedResumes;

    public CandidateDashboardDTO() {
    }

    public CandidateDashboardDTO(
            CandidateProfileSummaryDTO profile,
            CandidateApplicationStatsDTO applicationStats,
            List<JobApplicationResponseDTO> recentApplications,
            List<ResumeSummaryDTO> uploadedResumes
    ) {
        this.profile = profile;
        this.applicationStats = applicationStats;
        this.recentApplications = recentApplications;
        this.uploadedResumes = uploadedResumes;
    }

    public CandidateProfileSummaryDTO getProfile() {
        return profile;
    }

    public void setProfile(CandidateProfileSummaryDTO profile) {
        this.profile = profile;
    }

    public CandidateApplicationStatsDTO getApplicationStats() {
        return applicationStats;
    }

    public void setApplicationStats(CandidateApplicationStatsDTO applicationStats) {
        this.applicationStats = applicationStats;
    }

    public List<JobApplicationResponseDTO> getRecentApplications() {
        return recentApplications;
    }

    public void setRecentApplications(List<JobApplicationResponseDTO> recentApplications) {
        this.recentApplications = recentApplications;
    }

    public List<ResumeSummaryDTO> getUploadedResumes() {
        return uploadedResumes;
    }

    public void setUploadedResumes(List<ResumeSummaryDTO> uploadedResumes) {
        this.uploadedResumes = uploadedResumes;
    }
}
