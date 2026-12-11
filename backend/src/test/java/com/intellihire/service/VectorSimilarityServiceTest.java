package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.VectorSearchResultDTO;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.DocumentEmbedding;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.DocumentEmbeddingRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

class VectorSimilarityServiceTest {

    private EmbeddingService embeddingService;
    private DocumentEmbeddingRepository embeddingRepository;
    private UserRepository userRepository;
    private RecruiterRepository recruiterRepository;
    private CandidateRepository candidateRepository;
    private VectorSimilarityService searchService;

    private User cand1User;
    private User recruiterUser;
    private User adminUser;
    private Recruiter recruiterProfile;
    private Candidate cand1;
    private Candidate cand2;

    @BeforeEach
    void setUp() {
        embeddingService = mock(EmbeddingService.class);
        embeddingRepository = mock(DocumentEmbeddingRepository.class);
        userRepository = mock(UserRepository.class);
        recruiterRepository = mock(RecruiterRepository.class);
        candidateRepository = mock(CandidateRepository.class);

        when(embeddingService.getEmbeddingModelName()).thenReturn("nomic-embed-text");

        searchService = new VectorSimilarityService(
                embeddingService,
                embeddingRepository,
                userRepository,
                recruiterRepository,
                candidateRepository
        );

        cand1User = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        cand1User.setId(1L);
        recruiterUser = new User("Recruiter", "rec@acme.com", "hash", Role.RECRUITER);
        recruiterUser.setId(2L);
        adminUser = new User("Admin", "admin@intellihire.com", "hash", Role.ADMIN);
        adminUser.setId(3L);

        cand1 = new Candidate("Prem Mishra", "prem@example.com", null, "Pune", "2 yrs", "Dev", "B.Tech");
        cand1.setId(10L);
        cand1.setUser(cand1User);

        User cand2User = new User("Other", "other@example.com", "hash", Role.CANDIDATE);
        cand2User.setId(4L);
        cand2 = new Candidate("Other", "other@example.com", null, "Delhi", "1 yr", "Dev", "B.Tech");
        cand2.setId(20L);
        cand2.setUser(cand2User);

        recruiterProfile = new Recruiter(recruiterUser, "Acme", null, null, "Tech", "Pune", "Lead", null);
        recruiterProfile.setId(30L);

        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(cand1User));
        when(userRepository.findByEmailIgnoreCase("rec@acme.com")).thenReturn(Optional.of(recruiterUser));
        when(userRepository.findByEmailIgnoreCase("admin@intellihire.com")).thenReturn(Optional.of(adminUser));
        when(recruiterRepository.findByUserEmailIgnoreCase("rec@acme.com")).thenReturn(Optional.of(recruiterProfile));
        when(candidateRepository.findById(10L)).thenReturn(Optional.of(cand1));
        when(candidateRepository.findById(20L)).thenReturn(Optional.of(cand2));
    }

    @Test
    void cosineSimilarity_handlesIdenticalOrthogonalOppositeZeroAndMismatchedVectors() {
        assertThat(VectorSimilarityService.cosineSimilarity(
                new float[]{1.0f, 2.0f, 3.0f},
                new float[]{1.0f, 2.0f, 3.0f}
        )).isEqualTo(1.0);

        assertThat(VectorSimilarityService.cosineSimilarity(
                new float[]{1.0f, 0.0f, 0.0f},
                new float[]{0.0f, 1.0f, 0.0f}
        )).isEqualTo(0.0);

        assertThat(VectorSimilarityService.cosineSimilarity(
                new float[]{1.0f, 0.0f},
                new float[]{-1.0f, 0.0f}
        )).isEqualTo(-1.0);

        assertThat(VectorSimilarityService.cosineSimilarity(
                new float[]{0.6f, 0.8f},
                new float[]{0.8f, 0.6f}
        )).isEqualTo(0.96);

        assertThatThrownBy(() -> VectorSimilarityService.cosineSimilarity(
                new float[]{0.0f, 0.0f}, new float[]{1.0f, 0.0f}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("zero");

        assertThatThrownBy(() -> VectorSimilarityService.cosineSimilarity(
                new float[]{1.0f, 2.0f}, new float[]{1.0f, 2.0f, 3.0f}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dimensions do not match");

        assertThatThrownBy(() -> VectorSimilarityService.cosineSimilarity(
                new float[]{Float.NaN, 1.0f}, new float[]{1.0f, 0.0f}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non-finite");

        assertThatThrownBy(() -> VectorSimilarityService.cosineSimilarity(
                new float[]{}, new float[]{}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void searchResumes_aggregatesChunksRanksTopKAndAppliesSimilarityThreshold() {
        when(embeddingService.embedQueryText("Java Spring Boot developer"))
                .thenReturn(new float[]{1.0f, 0.0f, 0.0f});

        // Resume 101: chunk 0 = 0.0, chunk 1 = 1.0 -> max 1.0 (rank 1)
        DocumentEmbedding r101Chunk0 = emb(EmbeddingSourceType.RESUME, 101L, 10L, 0, 2, "Education B.Tech", new float[]{0.0f, 1.0f, 0.0f}, "prem_cv.pdf");
        DocumentEmbedding r101Chunk1 = emb(EmbeddingSourceType.RESUME, 101L, 10L, 1, 2, "Java 21 Spring Boot MySQL microservices", new float[]{1.0f, 0.0f, 0.0f}, "prem_cv.pdf");
        // Resume 102: 0.8 similarity (rank 2)
        DocumentEmbedding r102Chunk0 = emb(EmbeddingSourceType.RESUME, 102L, 20L, 0, 1, "Java developer", new float[]{0.8f, 0.6f, 0.0f}, "rohan_cv.pdf");
        // Resume 103: 0.2 similarity (excluded by threshold 0.50 and/or topK=2)
        DocumentEmbedding r103Chunk0 = emb(EmbeddingSourceType.RESUME, 103L, 21L, 0, 1, "Python Django", new float[]{0.2f, 0.9797959f, 0.0f}, "other_cv.pdf");

        when(embeddingRepository.findBySourceTypeOrderBySourceIdAscChunkIndexAsc(EmbeddingSourceType.RESUME))
                .thenReturn(List.of(r103Chunk0, r102Chunk0, r101Chunk0, r101Chunk1));

        PagedResponseDTO<VectorSearchResultDTO> result = searchService.searchResumes(
                "rec@acme.com",
                "Java Spring Boot developer",
                2,
                0.50,
                null,
                PageRequest.of(0, 10)
        );

        assertThat(result.getTotalElements()).isEqualTo(2L);
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).sourceId()).isEqualTo(101L);
        assertThat(result.getContent().get(0).rank()).isEqualTo(1);
        assertThat(result.getContent().get(0).similarityScore()).isEqualTo(1.0);
        assertThat(result.getContent().get(0).matchedChunkIndex()).isEqualTo(1);
        assertThat(result.getContent().get(0).totalChunks()).isEqualTo(2);
        assertThat(result.getContent().get(0).matchedSnippet()).contains("Spring Boot");

        assertThat(result.getContent().get(1).sourceId()).isEqualTo(102L);
        assertThat(result.getContent().get(1).rank()).isEqualTo(2);
        assertThat(result.getContent().get(1).similarityScore()).isEqualTo(0.8);
    }

    @Test
    void searchJobs_respectsRecruiterOwnJobsFilterAndTopKCap() {
        when(embeddingService.embedQueryText("Docker and PostgreSQL"))
                .thenReturn(new float[]{0.0f, 1.0f});

        DocumentEmbedding j1 = emb(EmbeddingSourceType.JOB, 50L, null, 0, 1, "Docker Postgres", new float[]{0.0f, 1.0f}, "DevOps Engineer");
        DocumentEmbedding j2 = emb(EmbeddingSourceType.JOB, 51L, null, 0, 1, "Backend", new float[]{0.6f, 0.8f}, "Backend Engineer");

        when(embeddingRepository.findJobEmbeddingsByRecruiterId(30L)).thenReturn(List.of(j2, j1));

        PagedResponseDTO<VectorSearchResultDTO> top1 = searchService.searchJobs(
                "rec@acme.com",
                "Docker and PostgreSQL",
                1,
                0.0,
                true,
                true,
                PageRequest.of(0, 10)
        );

        assertThat(top1.getTotalElements()).isEqualTo(1L);
        assertThat(top1.getContent().get(0).sourceId()).isEqualTo(50L);
        assertThat(top1.getContent().get(0).similarityScore()).isEqualTo(1.0);
    }

    @Test
    void securityAndErrorHandling_blocksUnauthorizedAccessAndPropagatesOllamaFailure() {
        // Candidate cannot search another candidate's ID or request inactive/recruiter-only jobs
        assertThatThrownBy(() -> searchService.searchResumes(
                "prem@example.com", "Java", 5, 0.0, 20L, PageRequest.of(0, 5)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> searchService.searchJobs(
                "prem@example.com", "Java", 5, 0.0, false, true, PageRequest.of(0, 5)))
                .isInstanceOf(AccessDeniedException.class);

        // Candidate searching own resumes calls strict user-owned SQL query
        when(embeddingService.embedQueryText("Java")).thenReturn(new float[]{1.0f, 0.0f});
        when(embeddingRepository.findResumeEmbeddingsOwnedByUser(1L, "prem@example.com"))
                .thenReturn(List.of());
        PagedResponseDTO<VectorSearchResultDTO> empty = searchService.searchResumes(
                "prem@example.com", "Java", 5, 0.0, null, PageRequest.of(0, 5)
        );
        assertThat(empty.getContent()).isEmpty();
        assertThat(empty.getTotalElements()).isZero();
        verify(embeddingRepository).findResumeEmbeddingsOwnedByUser(1L, "prem@example.com");

        // Blank query rejected before calling Ollama
        assertThatThrownBy(() -> searchService.searchResumes(
                "admin@intellihire.com", "   ", 5, 0.0, null, PageRequest.of(0, 5)))
                .isInstanceOf(IllegalArgumentException.class);

        // Ollama unavailable propagates cleanly without generating fake embeddings
        when(embeddingService.embedQueryText("Distributed systems"))
                .thenThrow(new IllegalStateException("Failed to generate embeddings with Ollama model 'nomic-embed-text'"));
        assertThatThrownBy(() -> searchService.searchJobs(
                "admin@intellihire.com", "Distributed systems", 5, 0.0, false, false, PageRequest.of(0, 5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Ollama");

        verifyNoInteractions(recruiterRepository);
    }

    private DocumentEmbedding emb(
            EmbeddingSourceType type,
            Long sourceId,
            Long candidateId,
            int chunkIdx,
            int chunkTotal,
            String text,
            float[] vector,
            String title
    ) {
        double sum = 0.0;
        for (float v : vector) {
            sum += v * v;
        }
        return new DocumentEmbedding(
                type, sourceId, candidateId, chunkIdx, chunkTotal,
                text, "hash-" + sourceId, "nomic-embed-text",
                vector.length, Math.sqrt(sum), vector, title
        );
    }
}
