package com.intellihire.dto;

import java.util.List;

/**
 * Structured individual question item returned by Ollama LLM before domain normalization and validation.
 */
public record AiGeneratedQuestionItemDTO(
        String question,
        String category,
        String difficulty,
        String relatedSkill,
        String rationale,
        List<String> expectedAnswerPoints,
        List<String> evaluationCriteria
) {
}
