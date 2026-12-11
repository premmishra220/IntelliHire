package com.intellihire.dto;

import com.intellihire.entity.EmbeddingSourceType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * Public-safe response payload for Top-K cosine similarity search across resumes and job descriptions.
 * Intentionally excludes raw embedding vectors and private candidate/user credentials.
 */
@Schema(description = "Semantic vector similarity search hit without exposing internal binary embedding vectors.")
public record VectorSearchResultDTO(
        @Schema(description = "1-based relevance rank within the Top-K search results", example = "1")
        int rank,
        @Schema(description = "Matched document source type (RESUME or JOB)", example = "RESUME")
        EmbeddingSourceType sourceType,
        @Schema(description = "Matched Resume ID or Job Description ID", example = "12")
        Long sourceId,
        @Schema(description = "Associated Candidate ID when sourceType is RESUME", example = "7")
        Long candidateId,
        @Schema(description = "Source filename or job title", example = "Senior Java Backend Engineer")
        String title,
        @Schema(description = "Highest cosine similarity score across stored document chunks (-1.0 to 1.0)", example = "0.892415")
        double similarityScore,
        @Schema(description = "0-based index of the highest-scoring chunk within the document", example = "1")
        int matchedChunkIndex,
        @Schema(description = "Number of chunks in this document meeting minSimilarity", example = "2")
        int matchingChunksCount,
        @Schema(description = "Total stored chunks indexed for this document", example = "3")
        int totalChunks,
        @Schema(description = "Preview excerpt (<= 220 chars) from the best-matching chunk", example = "Built Spring Boot microservices and MySQL schemas...")
        String matchedSnippet,
        @Schema(description = "Ollama embedding model used to index the document", example = "nomic-embed-text")
        String modelName,
        @Schema(description = "Timestamp when the matched document embedding was last updated")
        LocalDateTime indexedAt
) {
}
