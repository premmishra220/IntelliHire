package com.intellihire.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * JPA entity storing a chunked document embedding vector (IEEE-754 float32 binary payload)
 * and structured source metadata in the {@code document_embeddings} table.
 */
@Entity
@Table(
        name = "document_embeddings",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_doc_embedding_source_chunk",
                columnNames = {"source_type", "source_id", "chunk_index"}
        ),
        indexes = {
                @Index(name = "idx_doc_emb_source", columnList = "source_type, source_id"),
                @Index(name = "idx_doc_emb_candidate", columnList = "candidate_id"),
                @Index(name = "idx_doc_emb_hash", columnList = "content_hash")
        }
)
public class DocumentEmbedding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private EmbeddingSourceType sourceType;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "candidate_id")
    private Long candidateId;

    @Column(name = "chunk_index", nullable = false)
    private int chunkIndex;

    @Column(name = "chunk_total", nullable = false)
    private int chunkTotal;

    @Column(name = "chunk_text", nullable = false, columnDefinition = "LONGTEXT")
    private String chunkText;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "model_name", nullable = false, length = 100)
    private String modelName;

    @Column(name = "dimensions", nullable = false)
    private int dimensions;

    @Column(name = "vector_norm", nullable = false)
    private double vectorNorm;

    @Convert(converter = FloatVectorBinaryConverter.class)
    @Column(name = "embedding_vector", nullable = false, columnDefinition = "LONGBLOB")
    private float[] embeddingVector;

    @Column(name = "source_title", length = 255)
    private String sourceTitle;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public DocumentEmbedding() {
    }

    public DocumentEmbedding(
            EmbeddingSourceType sourceType,
            Long sourceId,
            Long candidateId,
            int chunkIndex,
            int chunkTotal,
            String chunkText,
            String contentHash,
            String modelName,
            int dimensions,
            double vectorNorm,
            float[] embeddingVector,
            String sourceTitle
    ) {
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.candidateId = candidateId;
        this.chunkIndex = chunkIndex;
        this.chunkTotal = chunkTotal;
        this.chunkText = chunkText;
        this.contentHash = contentHash;
        this.modelName = modelName;
        this.dimensions = dimensions;
        this.vectorNorm = vectorNorm;
        this.embeddingVector = embeddingVector;
        this.sourceTitle = sourceTitle;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public EmbeddingSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(EmbeddingSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public void setSourceId(Long sourceId) {
        this.sourceId = sourceId;
    }

    public Long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(Long candidateId) {
        this.candidateId = candidateId;
    }

    public int getChunkIndex() {
        return chunkIndex;
    }

    public void setChunkIndex(int chunkIndex) {
        this.chunkIndex = chunkIndex;
    }

    public int getChunkTotal() {
        return chunkTotal;
    }

    public void setChunkTotal(int chunkTotal) {
        this.chunkTotal = chunkTotal;
    }

    public String getChunkText() {
        return chunkText;
    }

    public void setChunkText(String chunkText) {
        this.chunkText = chunkText;
    }

    public String getContentHash() {
        return contentHash;
    }

    public void setContentHash(String contentHash) {
        this.contentHash = contentHash;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public int getDimensions() {
        return dimensions;
    }

    public void setDimensions(int dimensions) {
        this.dimensions = dimensions;
    }

    public double getVectorNorm() {
        return vectorNorm;
    }

    public void setVectorNorm(double vectorNorm) {
        this.vectorNorm = vectorNorm;
    }

    public float[] getEmbeddingVector() {
        return embeddingVector;
    }

    public void setEmbeddingVector(float[] embeddingVector) {
        this.embeddingVector = embeddingVector;
    }

    public String getSourceTitle() {
        return sourceTitle;
    }

    public void setSourceTitle(String sourceTitle) {
        this.sourceTitle = sourceTitle;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
