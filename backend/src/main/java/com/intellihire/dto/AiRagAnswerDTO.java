package com.intellihire.dto;

/**
 * Structured output schema expected from Llama 3.2 when answering a RAG prompt.
 */
public record AiRagAnswerDTO(
        String answer,
        boolean insufficientData
) {
}
