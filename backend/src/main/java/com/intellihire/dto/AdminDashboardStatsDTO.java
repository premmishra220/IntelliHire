package com.intellihire.dto;

/**
 * Aggregated platform-wide statistics for the admin dashboard.
 */
public class AdminDashboardStatsDTO {

    private long totalUsers;
    private long enabledUsers;
    private long adminUsers;
    private long recruiterUsers;
    private long candidateUsers;
    private long totalCandidates;
    private long totalRecruiters;
    private long totalResumes;
    private long totalJobs;
    private long activeJobs;
    private long inactiveJobs;
    private long totalApplications;
    private long appliedCount;
    private long shortlistedCount;
    private long interviewCount;
    private long selectedCount;
    private long rejectedCount;

    public AdminDashboardStatsDTO() {
    }

    public AdminDashboardStatsDTO(
            long totalUsers,
            long enabledUsers,
            long adminUsers,
            long recruiterUsers,
            long candidateUsers,
            long totalCandidates,
            long totalRecruiters,
            long totalResumes,
            long totalJobs,
            long activeJobs,
            long inactiveJobs,
            long totalApplications,
            long appliedCount,
            long shortlistedCount,
            long interviewCount,
            long selectedCount,
            long rejectedCount
    ) {
        this.totalUsers = totalUsers;
        this.enabledUsers = enabledUsers;
        this.adminUsers = adminUsers;
        this.recruiterUsers = recruiterUsers;
        this.candidateUsers = candidateUsers;
        this.totalCandidates = totalCandidates;
        this.totalRecruiters = totalRecruiters;
        this.totalResumes = totalResumes;
        this.totalJobs = totalJobs;
        this.activeJobs = activeJobs;
        this.inactiveJobs = inactiveJobs;
        this.totalApplications = totalApplications;
        this.appliedCount = appliedCount;
        this.shortlistedCount = shortlistedCount;
        this.interviewCount = interviewCount;
        this.selectedCount = selectedCount;
        this.rejectedCount = rejectedCount;
    }

    public long getTotalUsers() {
        return totalUsers;
    }

    public void setTotalUsers(long totalUsers) {
        this.totalUsers = totalUsers;
    }

    public long getEnabledUsers() {
        return enabledUsers;
    }

    public void setEnabledUsers(long enabledUsers) {
        this.enabledUsers = enabledUsers;
    }

    public long getAdminUsers() {
        return adminUsers;
    }

    public void setAdminUsers(long adminUsers) {
        this.adminUsers = adminUsers;
    }

    public long getRecruiterUsers() {
        return recruiterUsers;
    }

    public void setRecruiterUsers(long recruiterUsers) {
        this.recruiterUsers = recruiterUsers;
    }

    public long getCandidateUsers() {
        return candidateUsers;
    }

    public void setCandidateUsers(long candidateUsers) {
        this.candidateUsers = candidateUsers;
    }

    public long getTotalCandidates() {
        return totalCandidates;
    }

    public void setTotalCandidates(long totalCandidates) {
        this.totalCandidates = totalCandidates;
    }

    public long getTotalRecruiters() {
        return totalRecruiters;
    }

    public void setTotalRecruiters(long totalRecruiters) {
        this.totalRecruiters = totalRecruiters;
    }

    public long getTotalResumes() {
        return totalResumes;
    }

    public void setTotalResumes(long totalResumes) {
        this.totalResumes = totalResumes;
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

    public long getInactiveJobs() {
        return inactiveJobs;
    }

    public void setInactiveJobs(long inactiveJobs) {
        this.inactiveJobs = inactiveJobs;
    }

    public long getTotalApplications() {
        return totalApplications;
    }

    public void setTotalApplications(long totalApplications) {
        this.totalApplications = totalApplications;
    }

    public long getAppliedCount() {
        return appliedCount;
    }

    public void setAppliedCount(long appliedCount) {
        this.appliedCount = appliedCount;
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
