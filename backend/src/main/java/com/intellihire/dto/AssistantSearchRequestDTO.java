package com.intellihire.dto;

import com.intellihire.entity.EmbeddingSourceType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for retrieving authorized document chunks via {@code POST /api/assistant/search}.
 */
@Schema(description = "Request payload for semantic chunk retrieval without LLM generation.")
public class AssistantSearchRequestDTO {

    @NotBlank(message = "Query must not be blank")
    @Size(max = 2000, message = "Query must not exceed 2000 characters")
    @Schema(description = "Natural-language search query", example = "Microservices with Java Spring Boot and Docker")
    private String query;

    @Min(value = 1, message = "topK must be between 1 and 20")
    @Max(value = 20, message = "topK must be between 1 and 20")
    @Schema(description = "Maximum chunks to retrieve (1-20, defaults to 5)", example = "5")
    private Integer topK;

    @DecimalMin(value = "-1.0", message = "minSimilarity must be between -1.0 and 1.0")
    @DecimalMax(value = "1.0", message = "minSimilarity must be between -1.0 and 1.0")
    @Schema(description = "Minimum cosine similarity threshold (-1.0 to 1.0, defaults to 0.0)", example = "0.25")
    private Double minSimilarity;

    @Schema(description = "Optional document filter (RESUME or JOB)")
    private EmbeddingSourceType sourceType;

    @Schema(description = "Optional candidate ID filter")
    private Long candidateId;

    @Schema(description = "Optional resume ID filter")
    private Long resumeId;

    @Schema(description = "Optional job ID filter")
    private Long jobId;

    public AssistantSearchRequestDTO() {
    }

    public AssistantSearchRequestDTO(String query, Integer topK) {
        this.query = query;
        this.topK = topK;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public Integer getTopK() {
        return topK;
    }

    public void setTopK(Integer topK) {
        this.topK = topK;
    }

    public Double getMinSimilarity() {
        return minSimilarity;
    }

    public void setMinSimilarity(Double minSimilarity) {
        this.minSimilarity = minSimilarity;
    }

    public EmbeddingSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(EmbeddingSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public Long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(Long candidateId) {
        this.candidateId = candidateId;
    }

    public Long getResumeId() {
        return resumeId;
    }

    public void setResumeId(Long resumeId) {
        this.resumeId = resumeId;
    }

    public Long getJobId() {
        return jobId;
    }

    public void setJobId(Long jobId) {
        this.jobId = jobId;
    }
}
