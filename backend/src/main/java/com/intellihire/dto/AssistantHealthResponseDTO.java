package com.intellihire.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Health and index readiness summary returned by {@code GET /api/assistant/health}.
 */
@Schema(description = "RAG recruitment assistant configuration and vector index readiness status.")
public record AssistantHealthResponseDTO(
        @Schema(description = "Service status (UP when dependencies and models are configured)", example = "UP")
        String status,
        @Schema(description = "Configured Ollama chat model", example = "llama3.2:3b")
        String chatModel,
        @Schema(description = "Configured Ollama embedding model", example = "nomic-embed-text")
        String embeddingModel,
        @Schema(description = "Total indexed document chunks stored in MySQL", example = "42")
        long indexedChunksCount,
        @Schema(description = "Total indexed resume chunks", example = "30")
        long indexedResumeChunksCount,
        @Schema(description = "Total indexed job description chunks", example = "12")
        long indexedJobChunksCount,
        @Schema(description = "Whether bounded per-user conversation continuity is enabled", example = "true")
        boolean conversationHistoryEnabled
) {
}
