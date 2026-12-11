package com.intellihire.dto;

import com.intellihire.entity.ApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Response payload representing a candidate's ranked evaluation for a specific job posting.
 * Excludes sensitive user credentials, emails, contact information, and raw resume contents.
 */
@Schema(description = "Ranked candidate evaluation for a specific job posting, combining transparent skill, semantic (optional), and experience alignment scores.")
public class CandidateRankingDTO {

    @Schema(description = "1-based rank among all applicants for the job (competition ranking on matchScore)", example = "1")
    private int candidateRank;

    @Schema(description = "Job application ID", example = "42")
    private Long applicationId;

    @Schema(description = "Candidate ID", example = "15")
    private Long candidateId;

    @Schema(description = "Candidate full name", example = "Prem Mishra")
    private String candidateName;

    @Schema(description = "Resume ID submitted with the application (null if unavailable)", example = "27")
    private Long resumeId;

    @Schema(description = "Target job description ID", example = "8")
    private Long jobId;

    @Schema(description = "Target job title", example = "Senior Java Backend Engineer")
    private String jobTitle;

    @Schema(description = "Final ranking score on a 0.00-100.00 scale derived from available reliable components", example = "83.33")
    private double matchScore;

    @Schema(description = "Deterministic rule-based skill match percentage (null if resume text or job required skills are missing)", example = "75.0")
    private Double ruleBasedMatchScore;

    @Schema(description = "Optional Ollama AI semantic match score when includeSemantic=true (null when not requested or unavailable)", example = "88.0")
    private Double semanticMatchScore;

    @Schema(description = "Experience alignment score when both candidate and job specify parseable numeric years (null otherwise)", example = "100.0")
    private Double experienceMatchScore;

    @Schema(description = "Candidate's declared experience summary", example = "3 years")
    private String candidateExperience;

    @Schema(description = "Required job skills verified present in the resume", example = "[\"Java\", \"Spring Boot\", \"MySQL\"]")
    private List<String> matchedSkills;

    @Schema(description = "Required job skills missing from the resume", example = "[\"Docker\"]")
    private List<String> missingSkills;

    @Schema(description = "Relevant experience highlights extracted during optional semantic matching (empty when semantic matching is off)")
    private List<String> relevantExperience;

    @Schema(description = "Current job application lifecycle status", example = "SHORTLISTED")
    private ApplicationStatus applicationStatus;

    @Schema(description = "Timestamp when the candidate submitted the application")
    private LocalDateTime appliedAt;

    @Schema(description = "Indicates whether the submitted resume contained valid non-empty extracted text", example = "true")
    private boolean resumeDataValid;

    @Schema(description = "Scoring components used to produce matchScore", example = "RULE_BASED_AND_EXPERIENCE")
    private String scoreSource;

    @Schema(description = "Transparent explanation of score components, active weights, missing inputs, and tie-breaking factors")
    private String rankingExplanation;

    public CandidateRankingDTO() {
    }

    public CandidateRankingDTO(
            int candidateRank,
            Long applicationId,
            Long candidateId,
            String candidateName,
            Long resumeId,
            Long jobId,
            String jobTitle,
            double matchScore,
            Double ruleBasedMatchScore,
            Double semanticMatchScore,
            Double experienceMatchScore,
            String candidateExperience,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> relevantExperience,
            ApplicationStatus applicationStatus,
            LocalDateTime appliedAt,
            boolean resumeDataValid,
            String scoreSource,
            String rankingExplanation
    ) {
        this.candidateRank = candidateRank;
        this.applicationId = applicationId;
        this.candidateId = candidateId;
        this.candidateName = candidateName;
        this.resumeId = resumeId;
        this.jobId = jobId;
        this.jobTitle = jobTitle;
        this.matchScore = matchScore;
        this.ruleBasedMatchScore = ruleBasedMatchScore;
        this.semanticMatchScore = semanticMatchScore;
        this.experienceMatchScore = experienceMatchScore;
        this.candidateExperience = candidateExperience;
        this.matchedSkills = matchedSkills;
        this.missingSkills = missingSkills;
        this.relevantExperience = relevantExperience;
        this.applicationStatus = applicationStatus;
        this.appliedAt = appliedAt;
        this.resumeDataValid = resumeDataValid;
        this.scoreSource = scoreSource;
        this.rankingExplanation = rankingExplanation;
    }

    public int getCandidateRank() {
        return candidateRank;
    }

    public void setCandidateRank(int candidateRank) {
        this.candidateRank = candidateRank;
    }

    public Long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(Long applicationId) {
        this.applicationId = applicationId;
    }

    public Long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(Long candidateId) {
        this.candidateId = candidateId;
    }

    public String getCandidateName() {
        return candidateName;
    }

    public void setCandidateName(String candidateName) {
        this.candidateName = candidateName;
    }

    public Long getResumeId() {
        return resumeId;
    }

    public void setResumeId(Long resumeId) {
        this.resumeId = resumeId;
    }

    public Long getJobId() {
        return jobId;
    }

    public void setJobId(Long jobId) {
        this.jobId = jobId;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public double getMatchScore() {
        return matchScore;
    }

    public void setMatchScore(double matchScore) {
        this.matchScore = matchScore;
    }

    public Double getRuleBasedMatchScore() {
        return ruleBasedMatchScore;
    }

    public void setRuleBasedMatchScore(Double ruleBasedMatchScore) {
        this.ruleBasedMatchScore = ruleBasedMatchScore;
    }

    public Double getSemanticMatchScore() {
        return semanticMatchScore;
    }

    public void setSemanticMatchScore(Double semanticMatchScore) {
        this.semanticMatchScore = semanticMatchScore;
    }

    public Double getExperienceMatchScore() {
        return experienceMatchScore;
    }

    public void setExperienceMatchScore(Double experienceMatchScore) {
        this.experienceMatchScore = experienceMatchScore;
    }

    public String getCandidateExperience() {
        return candidateExperience;
    }

    public void setCandidateExperience(String candidateExperience) {
        this.candidateExperience = candidateExperience;
    }

    public List<String> getMatchedSkills() {
        return matchedSkills;
    }

    public void setMatchedSkills(List<String> matchedSkills) {
        this.matchedSkills = matchedSkills;
    }

    public List<String> getMissingSkills() {
        return missingSkills;
    }

    public void setMissingSkills(List<String> missingSkills) {
        this.missingSkills = missingSkills;
    }

    public List<String> getRelevantExperience() {
        return relevantExperience;
    }

    public void setRelevantExperience(List<String> relevantExperience) {
        this.relevantExperience = relevantExperience;
    }

    public ApplicationStatus getApplicationStatus() {
        return applicationStatus;
    }

    public void setApplicationStatus(ApplicationStatus applicationStatus) {
        this.applicationStatus = applicationStatus;
    }

    public LocalDateTime getAppliedAt() {
        return appliedAt;
    }

    public void setAppliedAt(LocalDateTime appliedAt) {
        this.appliedAt = appliedAt;
    }

    public boolean isResumeDataValid() {
        return resumeDataValid;
    }

    public void setResumeDataValid(boolean resumeDataValid) {
        this.resumeDataValid = resumeDataValid;
    }

    public String getScoreSource() {
        return scoreSource;
    }

    public void setScoreSource(String scoreSource) {
        this.scoreSource = scoreSource;
    }

    public String getRankingExplanation() {
        return rankingExplanation;
    }

    public void setRankingExplanation(String rankingExplanation) {
        this.rankingExplanation = rankingExplanation;
    }
}
