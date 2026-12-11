package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.dto.EmbeddingSyncStatusDTO;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.DocumentEmbedding;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.entity.FloatVectorBinaryConverter;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.repository.DocumentEmbeddingRepository;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.web.client.ResourceAccessException;

class EmbeddingServiceTest {

    private EmbeddingModel embeddingModel;
    private DocumentEmbeddingRepository embeddingRepository;
    private EmbeddingService embeddingService;

    @BeforeEach
    void setUp() {
        embeddingModel = mock(EmbeddingModel.class);
        embeddingRepository = mock(DocumentEmbeddingRepository.class);
        embeddingService = new EmbeddingService(
                embeddingModel,
                embeddingRepository,
                "nomic-embed-text",
                120,
                20,
                50
        );
    }

    @Test
    void generateResumeEmbeddings_chunksLongTextAndPersistsVectorsWithMetadata() {
        Candidate candidate = new Candidate("Prem Mishra", "prem@example.com", null, "Pune", "3 yrs", "Java Dev", "B.Tech");
        candidate.setId(7L);

        StringBuilder longResume = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            longResume.append("Built scalable Java 21, Spring Boot microservices, MySQL schemas, and Docker pipelines in sprint ")
                    .append(i).append(". ");
        }

        Resume resume = new Resume("Prem Mishra", "prem@example.com", "prem_cv.pdf", "s1.pdf", "application/pdf", 2048L);
        resume.setId(12L);
        resume.setCandidate(candidate);
        resume.setExtractedText(longResume.toString());

        when(embeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(EmbeddingSourceType.RESUME, 12L))
                .thenReturn(List.of());
        when(embeddingModel.embedForResponse(anyList())).thenAnswer(inv -> {
            List<String> texts = inv.getArgument(0);
            List<Embedding> results = new ArrayList<>();
            for (int i = 0; i < texts.size(); i++) {
                results.add(new Embedding(new float[]{0.25f + i, 0.5f, 0.75f}, i));
            }
            return new EmbeddingResponse(results);
        });
        when(embeddingRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        EmbeddingSyncStatusDTO status = embeddingService.generateResumeEmbeddings(resume);

        assertThat(status.embedded()).isTrue();
        assertThat(status.sourceType()).isEqualTo(EmbeddingSourceType.RESUME);
        assertThat(status.sourceId()).isEqualTo(12L);
        assertThat(status.candidateId()).isEqualTo(7L);
        assertThat(status.chunkCount()).isGreaterThan(1);
        assertThat(status.dimensions()).isEqualTo(3);
        assertThat(status.modelName()).isEqualTo("nomic-embed-text");
        verify(embeddingRepository).saveAll(anyList());
    }

    @Test
    void generateJobEmbeddings_buildsStructuredTextAndPersistsVector() {
        JobDescription job = new JobDescription(
                "Senior Java Engineer",
                "Acme Corp",
                "Design Spring Boot APIs.",
                "Java 21, Spring Boot, MySQL",
                "3+ years",
                "Pune",
                "FULL_TIME"
        );
        job.setId(40L);

        when(embeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(EmbeddingSourceType.JOB, 40L))
                .thenReturn(List.of());
        when(embeddingModel.embedForResponse(anyList())).thenReturn(
                new EmbeddingResponse(List.of(new Embedding(new float[]{0.3f, 0.4f}, 0)))
        );
        when(embeddingRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        EmbeddingSyncStatusDTO status = embeddingService.generateJobEmbeddings(job);

        assertThat(status.embedded()).isTrue();
        assertThat(status.sourceType()).isEqualTo(EmbeddingSourceType.JOB);
        assertThat(status.sourceId()).isEqualTo(40L);
        assertThat(status.chunkCount()).isEqualTo(1);
        assertThat(status.dimensions()).isEqualTo(2);
    }

    @Test
    void duplicatePrevention_skipsModelInvocationWhenContentHashAndModelMatch() {
        Resume resume = new Resume("Prem", "prem@example.com", "cv.pdf", "s1.pdf", "application/pdf", 512L);
        resume.setId(15L);
        resume.setExtractedText("Java and Spring Boot backend experience");

        String hash = EmbeddingService.sha256Hex("Java and Spring Boot backend experience");
        DocumentEmbedding existing = new DocumentEmbedding(
                EmbeddingSourceType.RESUME, 15L, null, 0, 1,
                "Java and Spring Boot backend experience", hash, "nomic-embed-text",
                2, 1.0, new float[]{0.6f, 0.8f}, "cv.pdf"
        );

        when(embeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(EmbeddingSourceType.RESUME, 15L))
                .thenReturn(List.of(existing));

        EmbeddingSyncStatusDTO status = embeddingService.generateResumeEmbeddings(resume);

        assertThat(status.embedded()).isTrue();
        assertThat(status.chunkCount()).isEqualTo(1);
        verifyNoInteractions(embeddingModel);
        verify(embeddingRepository, never()).deleteBySourceTypeAndSourceId(any(), any());
    }

    @Test
    void updateSynchronization_replacesExistingChunksWhenContentChanges() {
        JobDescription job = new JobDescription("Java Engineer", "Acme", "Updated JD with Kafka", "Java, Kafka", "2 yrs", "Pune", "FULL_TIME");
        job.setId(44L);

        DocumentEmbedding stale = new DocumentEmbedding(
                EmbeddingSourceType.JOB, 44L, null, 0, 1,
                "Old JD text", "stale_hash", "nomic-embed-text",
                2, 1.0, new float[]{0.1f, 0.9f}, "Java Engineer"
        );

        when(embeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(EmbeddingSourceType.JOB, 44L))
                .thenReturn(List.of(stale));
        when(embeddingModel.embedForResponse(anyList())).thenReturn(
                new EmbeddingResponse(List.of(new Embedding(new float[]{0.8f, 0.6f}, 0)))
        );
        when(embeddingRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        EmbeddingSyncStatusDTO updated = embeddingService.generateJobEmbeddings(job);

        assertThat(updated.embedded()).isTrue();
        assertThat(updated.contentHash()).isNotEqualTo("stale_hash");
        verify(embeddingRepository).deleteBySourceTypeAndSourceId(EmbeddingSourceType.JOB, 44L);
        verify(embeddingRepository, times(2)).flush();
        verify(embeddingRepository).saveAll(anyList());
    }

    @Test
    void errorHandling_rejectsEmptyDocumentOllamaDownInvalidVectorsAndDbFailures() {
        Resume emptyResume = new Resume("A", "a@b.com", "empty.pdf", "s2.pdf", "application/pdf", 10L);
        emptyResume.setId(9L);
        emptyResume.setExtractedText("   ");

        assertThatThrownBy(() -> embeddingService.generateResumeEmbeddings(emptyResume))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not contain extracted text");

        // syncResumeEmbeddingsSafely deletes stale chunks on empty resume without throwing
        embeddingService.syncResumeEmbeddingsSafely(emptyResume);
        verify(embeddingRepository).deleteBySourceTypeAndSourceId(EmbeddingSourceType.RESUME, 9L);

        Resume valid = new Resume("A", "a@b.com", "ok.pdf", "s3.pdf", "application/pdf", 100L);
        valid.setId(10L);
        valid.setExtractedText("Spring Boot developer");
        when(embeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(EmbeddingSourceType.RESUME, 10L))
                .thenReturn(List.of());

        // Ollama unavailable
        when(embeddingModel.embedForResponse(anyList()))
                .thenThrow(new ResourceAccessException("Connection refused"));
        assertThatThrownBy(() -> embeddingService.generateResumeEmbeddings(valid))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("nomic-embed-text");

        // Invalid zero-vector response
        doReturn(new EmbeddingResponse(List.of(new Embedding(new float[]{0.0f, 0.0f}, 0))))
                .when(embeddingModel).embedForResponse(anyList());
        assertThatThrownBy(() -> embeddingService.generateResumeEmbeddings(valid))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("zero-magnitude");

        // Invalid NaN value
        doReturn(new EmbeddingResponse(List.of(new Embedding(new float[]{Float.NaN, 1.0f}, 0))))
                .when(embeddingModel).embedForResponse(anyList());
        assertThatThrownBy(() -> embeddingService.generateResumeEmbeddings(valid))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non-finite");

        // DB persistence failure
        doReturn(new EmbeddingResponse(List.of(new Embedding(new float[]{0.5f, 0.5f}, 0))))
                .when(embeddingModel).embedForResponse(anyList());
        when(embeddingRepository.saveAll(anyList()))
                .thenThrow(new DataAccessResourceFailureException("MySQL connection lost"));
        assertThatThrownBy(() -> embeddingService.generateResumeEmbeddings(valid))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Failed to persist document embeddings");
    }

    @Test
    void floatVectorBinaryConverter_roundTripsExactFloatArrays() {
        FloatVectorBinaryConverter converter = new FloatVectorBinaryConverter();
        float[] original = new float[]{-0.125f, 0.0f, 1.75f, 3.1415927f};

        byte[] encoded = converter.convertToDatabaseColumn(original);
        assertThat(encoded).hasSize(original.length * Float.BYTES);

        float[] decoded = converter.convertToEntityAttribute(encoded);
        assertThat(decoded).containsExactly(original);
    }

    @Test
    void deletions_removeAssociatedEmbeddings() {
        embeddingService.deleteResumeEmbeddings(12L);
        verify(embeddingRepository).deleteBySourceTypeAndSourceId(EmbeddingSourceType.RESUME, 12L);

        embeddingService.deleteJobEmbeddings(40L);
        verify(embeddingRepository).deleteBySourceTypeAndSourceId(EmbeddingSourceType.JOB, 40L);
    }
}
