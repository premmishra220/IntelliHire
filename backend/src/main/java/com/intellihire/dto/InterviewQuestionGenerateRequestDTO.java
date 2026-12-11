package com.intellihire.dto;

import com.intellihire.entity.QuestionCategory;
import com.intellihire.entity.QuestionDifficulty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;

/**
 * Request payload for flexible AI interview question generation using a resume, a job description, or both.
 */
@Schema(description = "Request payload to generate AI interview questions from a stored resume, a job description, or both.")
public class InterviewQuestionGenerateRequestDTO {

    @Schema(description = "Optional stored resume ID (required for candidates)", example = "12")
    private Long resumeId;

    @Schema(description = "Optional stored job description ID (required for recruiters)", example = "5")
    private Long jobId;

    @Min(value = 1, message = "Question count must be between 1 and 20")
    @Max(value = 20, message = "Question count must be between 1 and 20")
    @Schema(description = "Number of interview questions to generate (1-20, defaults to 5)", example = "5")
    private Integer questionCount;

    @Schema(description = "Optional target difficulty level: EASY, MEDIUM, or HARD", example = "MEDIUM")
    private QuestionDifficulty difficulty;

    @Schema(
            description = "Optional list of categories to emphasize (Technical, HR, Project-Based, Experience-Based, Problem-Solving)",
            example = "[\"Technical\", \"Project-Based\", \"Problem-Solving\"]"
    )
    private List<QuestionCategory> categories;

    public InterviewQuestionGenerateRequestDTO() {
    }

    public InterviewQuestionGenerateRequestDTO(
            Long resumeId,
            Long jobId,
            Integer questionCount,
            QuestionDifficulty difficulty,
            List<QuestionCategory> categories
    ) {
        this.resumeId = resumeId;
        this.jobId = jobId;
        this.questionCount = questionCount;
        this.difficulty = difficulty;
        this.categories = categories;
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

    public Integer getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(Integer questionCount) {
        this.questionCount = questionCount;
    }

    public QuestionDifficulty getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(QuestionDifficulty difficulty) {
        this.difficulty = difficulty;
    }

    public List<QuestionCategory> getCategories() {
        return categories;
    }

    public void setCategories(List<QuestionCategory> categories) {
        this.categories = categories;
    }
}
