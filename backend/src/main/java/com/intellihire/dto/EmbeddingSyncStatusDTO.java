package com.intellihire.dto;

import com.intellihire.entity.EmbeddingSourceType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * Public-safe metadata response summarizing stored document embedding chunks.
 * Intentionally excludes internal raw embedding vectors and raw chunk text.
 */
@Schema(description = "Metadata status summary for stored document embeddings (excludes internal vector arrays).")
public record EmbeddingSyncStatusDTO(
        @Schema(description = "Document source type (RESUME or JOB)", example = "RESUME")
        EmbeddingSourceType sourceType,
        @Schema(description = "Resume ID or Job Description ID", example = "12")
        Long sourceId,
        @Schema(description = "Linked Candidate ID (for RESUME embeddings)", example = "7")
        Long candidateId,
        @Schema(description = "Whether valid embeddings are currently stored for the document", example = "true")
        boolean embedded,
        @Schema(description = "Number of stored text chunks for this document", example = "3")
        int chunkCount,
        @Schema(description = "Vector dimensionality (e.g. 768 for nomic-embed-text)", example = "768")
        Integer dimensions,
        @Schema(description = "Configured Ollama embedding model name", example = "nomic-embed-text")
        String modelName,
        @Schema(description = "SHA-256 hash of the embedded source content")
        String contentHash,
        @Schema(description = "Last synchronization timestamp")
        LocalDateTime lastSyncedAt
) {
}
