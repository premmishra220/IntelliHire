package com.intellihire.dto;

import com.intellihire.entity.QuestionCategory;
import com.intellihire.entity.QuestionDifficulty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Individual AI-generated interview question along with evaluation rubric metadata.
 */
@Schema(description = "Generated interview question enriched with category, difficulty, rationale, expected answer points, and evaluation criteria.")
public record InterviewQuestionItemDTO(
        @Schema(description = "Question ID", example = "101")
        Long id,
        @Schema(description = "1-based display order within the generated set", example = "1")
        int questionOrder,
        @Schema(description = "Interview question grounded in resume/job evidence", example = "In your TaskTracker project, how did you design the REST API and PostgreSQL schema to handle concurrent updates?")
        String question,
        @Schema(description = "Question category", example = "Project-Based")
        QuestionCategory category,
        @Schema(description = "Question difficulty level", example = "MEDIUM")
        QuestionDifficulty difficulty,
        @Schema(description = "Primary skill, technology, or topic targeted", example = "Spring Boot & PostgreSQL")
        String relatedSkill,
        @Schema(description = "Explanation of why this question was generated from the provided resume/job data")
        String whyGenerated,
        @Schema(description = "Key factual concepts or discussion points expected from a strong response")
        List<String> expectedAnswerPoints,
        @Schema(description = "Objective rubric criteria interviewers should evaluate")
        List<String> evaluationCriteria
) {
}
