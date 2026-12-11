package com.intellihire.dto;

import com.intellihire.entity.EmbeddingSourceType;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Public-safe source citation referencing a retrieved document chunk used to ground a RAG answer.
 * Excludes raw embedding vectors and private credentials.
 */
@Schema(description = "Retrieved source citation referenced by the RAG recruitment assistant.")
public record AssistantSourceDTO(
        @Schema(description = "Source type (RESUME or JOB)", example = "RESUME")
        EmbeddingSourceType sourceType,
        @Schema(description = "Resume ID or Job ID", example = "12")
        Long sourceId,
        @Schema(description = "Linked Candidate ID when sourceType is RESUME", example = "7")
        Long candidateId,
        @Schema(description = "Document title or filename", example = "prem_cv.pdf")
        String title,
        @Schema(description = "0-based chunk index within the source document", example = "0")
        int chunkIndex,
        @Schema(description = "Cosine similarity score against the user query", example = "0.87421")
        double similarityScore,
        @Schema(description = "Bounded text excerpt (<= 220 chars) from the retrieved chunk")
        String excerpt
) {
}
