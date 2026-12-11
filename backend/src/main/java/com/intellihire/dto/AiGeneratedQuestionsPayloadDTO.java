package com.intellihire.dto;

import java.util.List;

/**
 * Structured wrapper schema passed to Spring AI {@code ChatClient.entity(...)} for interview question generation.
 */
public record AiGeneratedQuestionsPayloadDTO(
        List<AiGeneratedQuestionItemDTO> questions
) {
}
