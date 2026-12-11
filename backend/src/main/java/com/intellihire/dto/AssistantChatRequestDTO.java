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
 * Request payload for asking the RAG-based AI recruitment assistant a natural-language question.
 */
@Schema(description = "Request payload for asking the RAG recruitment assistant a question grounded in authorized documents.")
public class AssistantChatRequestDTO {

    @NotBlank(message = "Question must not be blank")
    @Size(max = 2000, message = "Question must not exceed 2000 characters")
    @Schema(description = "Natural-language recruitment question", example = "Find candidates suitable for Java Spring Boot jobs")
    private String question;

    @Min(value = 1, message = "topK must be between 1 and 20")
    @Max(value = 20, message = "topK must be between 1 and 20")
    @Schema(description = "Maximum number of relevant chunks to retrieve (1-20, defaults to 5)", example = "5")
    private Integer topK;

    @DecimalMin(value = "-1.0", message = "minSimilarity must be between -1.0 and 1.0")
    @DecimalMax(value = "1.0", message = "minSimilarity must be between -1.0 and 1.0")
    @Schema(description = "Minimum cosine similarity threshold (-1.0 to 1.0, defaults to 0.25)", example = "0.25")
    private Double minSimilarity;

    @Schema(description = "Optional filter restricting retrieval to RESUME or JOB chunks")
    private EmbeddingSourceType sourceType;

    @Schema(description = "Optional candidate ID filter")
    private Long candidateId;

    @Schema(description = "Optional resume ID filter")
    private Long resumeId;

    @Schema(description = "Optional job ID filter")
    private Long jobId;

    @Size(max = 64, message = "Conversation ID must not exceed 64 characters")
    @Schema(description = "Optional existing conversation ID owned by the authenticated user for multi-turn continuity")
    private String conversationId;

    public AssistantChatRequestDTO() {
    }

    public AssistantChatRequestDTO(String question, Integer topK) {
        this.question = question;
        this.topK = topK;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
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

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }
}
