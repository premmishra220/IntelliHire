package com.intellihire.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Response payload returned by {@code POST /api/assistant/search}.
 */
@Schema(description = "Retrieved authorized source chunks matching the semantic search query.")
public record AssistantSearchResponseDTO(
        @Schema(description = "Normalized search query", example = "Java Spring Boot microservices")
        String query,
        @Schema(description = "Number of deduplicated authorized chunks retrieved", example = "3")
        int retrievedChunks,
        @Schema(description = "Ordered list of retrieved source references")
        List<AssistantSourceDTO> sources
) {
}
