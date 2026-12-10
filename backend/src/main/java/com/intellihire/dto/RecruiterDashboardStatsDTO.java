package com.intellihire.dto;

/**
 * Aggregated recruitment statistics for an authenticated recruiter's dashboard.
 */
public class RecruiterDashboardStatsDTO {

    private long totalJobs;
    private long activeJobs;
    private long totalApplications;
    private long shortlistedCount;
    private long interviewCount;
    private long selectedCount;
    private long rejectedCount;

    public RecruiterDashboardStatsDTO() {
    }

    public RecruiterDashboardStatsDTO(
            long totalJobs,
            long activeJobs,
            long totalApplications,
            long shortlistedCount,
            long interviewCount,
            long selectedCount,
            long rejectedCount
    ) {
        this.totalJobs = totalJobs;
        this.activeJobs = activeJobs;
        this.totalApplications = totalApplications;
        this.shortlistedCount = shortlistedCount;
        this.interviewCount = interviewCount;
        this.selectedCount = selectedCount;
        this.rejectedCount = rejectedCount;
    }

    public long getTotalJobs() {
        return totalJobs;
    }

    public void setTotalJobs(long totalJobs) {
        this.totalJobs = totalJobs;
    }

    public long getActiveJobs() {
        return activeJobs;
    }

    public void setActiveJobs(long activeJobs) {
        this.activeJobs = activeJobs;
    }

    public long getTotalApplications() {
        return totalApplications;
    }

    public void setTotalApplications(long totalApplications) {
        this.totalApplications = totalApplications;
    }

    public long getShortlistedCount() {
        return shortlistedCount;
    }

    public void setShortlistedCount(long shortlistedCount) {
        this.shortlistedCount = shortlistedCount;
    }

    public long getInterviewCount() {
        return interviewCount;
    }

    public void setInterviewCount(long interviewCount) {
        this.interviewCount = interviewCount;
    }

    public long getSelectedCount() {
        return selectedCount;
    }

    public void setSelectedCount(long selectedCount) {
        this.selectedCount = selectedCount;
    }

    public long getRejectedCount() {
        return rejectedCount;
    }

    public void setRejectedCount(long rejectedCount) {
        this.rejectedCount = rejectedCount;
    }
}
