package com.intellihire.dto;

import com.intellihire.entity.InterviewGenerationSource;
import com.intellihire.entity.QuestionDifficulty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Response payload representing a persisted set of generated interview questions.
 */
@Schema(description = "Generated and persisted interview question set without exposing raw resume contents or user credentials.")
public record InterviewQuestionSetResponseDTO(
        @Schema(description = "Persisted question set ID", example = "15")
        Long id,
        @Schema(description = "Input source used for generation: RESUME, JOB, or RESUME_AND_JOB", example = "RESUME_AND_JOB")
        InterviewGenerationSource sourceType,
        @Schema(description = "Source resume ID if resume-based or combined", example = "12")
        Long resumeId,
        @Schema(description = "Source job description ID if job-based or combined", example = "5")
        Long jobId,
        @Schema(description = "Target role or context label", example = "Java Backend Engineer")
        String targetRoleOrTitle,
        @Schema(description = "Requested difficulty filter (null when mixed across EASY/MEDIUM/HARD)", example = "MEDIUM")
        QuestionDifficulty requestedDifficulty,
        @Schema(description = "Number of questions requested", example = "5")
        int requestedCount,
        @Schema(description = "Number of validated questions generated and stored", example = "5")
        int generatedCount,
        @Schema(description = "Creation timestamp")
        LocalDateTime createdAt,
        @Schema(description = "Ordered list of generated interview questions")
        List<InterviewQuestionItemDTO> questions
) {
}
