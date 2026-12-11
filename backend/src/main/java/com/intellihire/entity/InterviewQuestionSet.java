package com.intellihire.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Persisted generation session metadata and its generated {@link InterviewQuestion} entries.
 * Stores references to source entities without duplicating raw resume contents.
 */
@Entity
@Table(
        name = "interview_question_sets",
        indexes = {
                @Index(name = "idx_iqs_user_created", columnList = "created_by_user_id, created_at"),
                @Index(name = "idx_iqs_resume_id", columnList = "resume_id"),
                @Index(name = "idx_iqs_job_id", columnList = "job_description_id"),
                @Index(name = "idx_iqs_source_type", columnList = "source_type")
        }
)
public class InterviewQuestionSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private InterviewGenerationSource sourceType;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id")
    private Resume resume;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_description_id")
    private JobDescription jobDescription;

    @Enumerated(EnumType.STRING)
    @Column(name = "difficulty_filter", length = 20)
    private QuestionDifficulty difficultyFilter;

    @Column(name = "requested_count", nullable = false)
    private int requestedCount;

    @Column(name = "generated_count", nullable = false)
    private int generatedCount;

    @Column(name = "target_role_or_title", length = 150)
    private String targetRoleOrTitle;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(
            mappedBy = "questionSet",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.LAZY
    )
    @OrderBy("questionOrder ASC, id ASC")
    private List<InterviewQuestion> questions = new ArrayList<>();

    public InterviewQuestionSet() {
    }

    public InterviewQuestionSet(
            User user,
            InterviewGenerationSource sourceType,
            Resume resume,
            JobDescription jobDescription,
            QuestionDifficulty difficultyFilter,
            int requestedCount,
            int generatedCount,
            String targetRoleOrTitle
    ) {
        this.user = user;
        this.sourceType = sourceType;
        this.resume = resume;
        this.jobDescription = jobDescription;
        this.difficultyFilter = difficultyFilter;
        this.requestedCount = requestedCount;
        this.generatedCount = generatedCount;
        this.targetRoleOrTitle = targetRoleOrTitle;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    public void addQuestion(InterviewQuestion question) {
        if (question != null) {
            question.setQuestionSet(this);
            this.questions.add(question);
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public InterviewGenerationSource getSourceType() {
        return sourceType;
    }

    public void setSourceType(InterviewGenerationSource sourceType) {
        this.sourceType = sourceType;
    }

    public Resume getResume() {
        return resume;
    }

    public void setResume(Resume resume) {
        this.resume = resume;
    }

    public JobDescription getJobDescription() {
        return jobDescription;
    }

    public void setJobDescription(JobDescription jobDescription) {
        this.jobDescription = jobDescription;
    }

    public QuestionDifficulty getDifficultyFilter() {
        return difficultyFilter;
    }

    public void setDifficultyFilter(QuestionDifficulty difficultyFilter) {
        this.difficultyFilter = difficultyFilter;
    }

    public int getRequestedCount() {
        return requestedCount;
    }

    public void setRequestedCount(int requestedCount) {
        this.requestedCount = requestedCount;
    }

    public int getGeneratedCount() {
        return generatedCount;
    }

    public void setGeneratedCount(int generatedCount) {
        this.generatedCount = generatedCount;
    }

    public String getTargetRoleOrTitle() {
        return targetRoleOrTitle;
    }

    public void setTargetRoleOrTitle(String targetRoleOrTitle) {
        this.targetRoleOrTitle = targetRoleOrTitle;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<InterviewQuestion> getQuestions() {
        return questions;
    }

    public void setQuestions(List<InterviewQuestion> questions) {
        this.questions = questions == null ? new ArrayList<>() : questions;
    }
}
