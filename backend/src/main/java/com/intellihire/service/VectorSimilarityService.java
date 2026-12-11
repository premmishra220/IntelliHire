package com.intellihire.service;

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
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service performing natural-language vector similarity search over stored MySQL IEEE-754 binary
 * document embeddings ({@code LONGBLOB}) using normalized cosine similarity and Top-K document aggregation.
 */
@Service
public class VectorSimilarityService {

    public static final int DEFAULT_TOP_K = 10;
    public static final int MAX_TOP_K = 100;
    public static final double DEFAULT_MIN_SIMILARITY = 0.0;
    private static final int SNIPPET_MAX_LENGTH = 220;

    private static final Logger log = LoggerFactory.getLogger(VectorSimilarityService.class);

    private final EmbeddingService embeddingService;
    private final DocumentEmbeddingRepository embeddingRepository;
    private final UserRepository userRepository;
    private final RecruiterRepository recruiterRepository;
    private final CandidateRepository candidateRepository;

    @Autowired
    public VectorSimilarityService(
            EmbeddingService embeddingService,
            DocumentEmbeddingRepository embeddingRepository,
            UserRepository userRepository,
            RecruiterRepository recruiterRepository,
            CandidateRepository candidateRepository
    ) {
        this.embeddingService = Objects.requireNonNull(embeddingService, "EmbeddingService must not be null");
        this.embeddingRepository = Objects.requireNonNull(embeddingRepository, "DocumentEmbeddingRepository must not be null");
        this.userRepository = Objects.requireNonNull(userRepository, "UserRepository must not be null");
        this.recruiterRepository = recruiterRepository;
        this.candidateRepository = candidateRepository;
    }

    /**
     * Computes exact cosine similarity between two dense float vectors while strictly validating
     * dimensions, finiteness, and non-zero magnitudes.
     *
     * @param vectorA first embedding vector
     * @param vectorB second embedding vector
     * @return cosine similarity bounded strictly to {@code [-1.0, 1.0]}
     * @throws IllegalArgumentException if either vector is null, empty, mismatched in length, contains NaN/Infinity, or has zero norm
     */
    public static double cosineSimilarity(float[] vectorA, float[] vectorB) {
        double normA = validateAndComputeNorm(vectorA, "First vector");
        double normB = validateAndComputeNorm(vectorB, "Second vector");
        if (vectorA.length != vectorB.length) {
            throw new IllegalArgumentException(
                    "Embedding vector dimensions do not match: " + vectorA.length + " vs " + vectorB.length
            );
        }
        return computeCosineFromValidatedVectors(vectorA, normA, vectorB, normB);
    }

    /**
     * Searches stored resume embeddings matching a natural-language query for authorized callers.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<VectorSearchResultDTO> searchResumes(
            String authenticatedEmail,
            String query,
            int topK,
            double minSimilarity,
            Long candidateIdFilter,
            Pageable pageable
    ) {
        return searchSimilarDocuments(
                authenticatedEmail,
                query,
                EmbeddingSourceType.RESUME,
                topK,
                minSimilarity,
                candidateIdFilter,
                false,
                false,
                pageable
        );
    }

    /**
     * Searches stored job description embeddings matching a natural-language query for authorized callers.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<VectorSearchResultDTO> searchJobs(
            String authenticatedEmail,
            String query,
            int topK,
            double minSimilarity,
            boolean ownJobsOnly,
            boolean includeInactive,
            Pageable pageable
    ) {
        return searchSimilarDocuments(
                authenticatedEmail,
                query,
                EmbeddingSourceType.JOB,
                topK,
                minSimilarity,
                null,
                ownJobsOnly,
                includeInactive,
                pageable
        );
    }

    /**
     * Performs Top-K cosine similarity retrieval across resumes, job descriptions, or both,
     * scoped strictly by authenticated user role and ownership rules.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<VectorSearchResultDTO> searchSimilarDocuments(
            String authenticatedEmail,
            String query,
            EmbeddingSourceType sourceType,
            int topK,
            double minSimilarity,
            Long candidateIdFilter,
            boolean ownJobsOnly,
            boolean includeInactive,
            Pageable pageable
    ) {
        validateSearchParameters(query, topK, minSimilarity, candidateIdFilter);
        User caller = getAuthenticatedUser(authenticatedEmail);
        Recruiter callerRecruiter = enforceSearchPermissions(caller, sourceType, candidateIdFilter, ownJobsOnly, includeInactive);

        float[] queryVector = embeddingService.embedQueryText(query);
        double queryNorm = validateAndComputeNorm(queryVector, "Query vector");

        List<DocumentEmbedding> candidateChunks = loadAuthorizedChunks(
                caller, callerRecruiter, sourceType, candidateIdFilter, ownJobsOnly, includeInactive
        );

        if (candidateChunks.isEmpty()) {
            Pageable effectivePageable = pageable != null ? pageable : PageRequest.of(0, 10);
            return new PagedResponseDTO<>(
                    List.of(),
                    effectivePageable.getPageNumber(),
                    effectivePageable.getPageSize(),
                    0L,
                    0,
                    true
            );
        }

        List<VectorSearchResultDTO> rankedResults = scoreAndRankDocuments(
                candidateChunks,
                queryVector,
                queryNorm,
                minSimilarity,
                topK
        );

        Pageable effectivePageable = pageable != null ? pageable : PageRequest.of(0, 10);
        return paginateResults(rankedResults, effectivePageable);
    }

    /**
     * Retrieves and deduplicates the Top-K most relevant authorized document chunks for RAG context building,
     * preserving source metadata, similarity scores, and chunk contents.
     */
    @Transactional(readOnly = true)
    public List<RetrievedChunk> retrieveTopRelevantChunks(
            String authenticatedEmail,
            String query,
            EmbeddingSourceType sourceType,
            int topK,
            double minSimilarity,
            Long candidateIdFilter,
            Long resumeIdFilter,
            Long jobIdFilter,
            boolean ownJobsOnly,
            boolean includeInactive
    ) {
        validateSearchParameters(query, topK, minSimilarity, candidateIdFilter);
        if (resumeIdFilter != null && resumeIdFilter <= 0) {
            throw new IllegalArgumentException("Resume ID must be a positive number");
        }
        if (jobIdFilter != null && jobIdFilter <= 0) {
            throw new IllegalArgumentException("Job ID must be a positive number");
        }

        User caller = getAuthenticatedUser(authenticatedEmail);
        Recruiter callerRecruiter = enforceSearchPermissions(caller, sourceType, candidateIdFilter, ownJobsOnly, includeInactive);

        float[] queryVector = embeddingService.embedQueryText(query);
        double queryNorm = validateAndComputeNorm(queryVector, "Query vector");

        List<DocumentEmbedding> authorizedChunks = loadAuthorizedChunks(
                caller, callerRecruiter, sourceType, candidateIdFilter, ownJobsOnly, includeInactive
        );
        if (authorizedChunks.isEmpty()) {
            return List.of();
        }

        String activeModelName = embeddingService.getEmbeddingModelName();
        List<RetrievedChunk> scored = new ArrayList<>();

        for (DocumentEmbedding chunk : authorizedChunks) {
            if (!matchesDocumentFilter(chunk, resumeIdFilter, jobIdFilter)) {
                continue;
            }
            Double similarity = computeChunkSimilarity(chunk, queryVector, queryNorm, activeModelName);
            if (similarity == null || similarity < minSimilarity) {
                continue;
            }
            String chunkText = chunk.getChunkText() == null ? "" : chunk.getChunkText().trim();
            if (chunkText.isEmpty()) {
                continue;
            }
            String title = chunk.getSourceTitle() != null && !chunk.getSourceTitle().isBlank()
                    ? chunk.getSourceTitle()
                    : (chunk.getSourceType() == EmbeddingSourceType.RESUME
                            ? "Resume #" + chunk.getSourceId()
                            : "Job #" + chunk.getSourceId());
            LocalDateTime indexedAt = chunk.getUpdatedAt() != null ? chunk.getUpdatedAt() : chunk.getCreatedAt();
            scored.add(new RetrievedChunk(
                    chunk.getSourceType(),
                    chunk.getSourceId(),
                    chunk.getCandidateId(),
                    title,
                    chunk.getChunkIndex(),
                    Math.max(chunk.getChunkTotal(), 1),
                    similarity,
                    chunkText,
                    chunk.getContentHash(),
                    chunk.getModelName(),
                    indexedAt
            ));
        }

        scored.sort(
                Comparator.comparingDouble(RetrievedChunk::similarityScore).reversed()
                        .thenComparing(c -> c.sourceType().name())
                        .thenComparingLong(RetrievedChunk::sourceId)
                        .thenComparingInt(RetrievedChunk::chunkIndex)
        );

        Map<ChunkDedupKey, RetrievedChunk> deduplicated = new LinkedHashMap<>();
        for (RetrievedChunk item : scored) {
            String normalizedText = item.chunkText().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            ChunkDedupKey key = new ChunkDedupKey(item.sourceType(), item.sourceId(), normalizedText);
            deduplicated.putIfAbsent(key, item);
            if (deduplicated.size() >= topK) {
                break;
            }
        }
        return List.copyOf(deduplicated.values());
    }

    private List<DocumentEmbedding> loadAuthorizedChunks(
            User caller,
            Recruiter callerRecruiter,
            EmbeddingSourceType sourceType,
            Long candidateIdFilter,
            boolean ownJobsOnly,
            boolean includeInactive
    ) {
        List<DocumentEmbedding> collected = new ArrayList<>();

        boolean includeResumes = sourceType == null || sourceType == EmbeddingSourceType.RESUME;
        boolean includeJobs = sourceType == null || sourceType == EmbeddingSourceType.JOB;

        if (includeResumes) {
            if (caller.getRole() == Role.CANDIDATE) {
                collected.addAll(
                        embeddingRepository.findResumeEmbeddingsOwnedByUser(caller.getId(), caller.getEmail())
                );
            } else if (candidateIdFilter != null) {
                collected.addAll(
                        embeddingRepository.findBySourceTypeAndCandidateIdOrderBySourceIdAscChunkIndexAsc(
                                EmbeddingSourceType.RESUME,
                                candidateIdFilter
                        )
                );
            } else {
                collected.addAll(
                        embeddingRepository.findBySourceTypeOrderBySourceIdAscChunkIndexAsc(EmbeddingSourceType.RESUME)
                );
            }
        }

        if (includeJobs) {
            if (caller.getRole() == Role.ADMIN) {
                collected.addAll(
                        embeddingRepository.findBySourceTypeOrderBySourceIdAscChunkIndexAsc(EmbeddingSourceType.JOB)
                );
            } else if (caller.getRole() == Role.RECRUITER && callerRecruiter != null) {
                if (ownJobsOnly) {
                    collected.addAll(embeddingRepository.findJobEmbeddingsByRecruiterId(callerRecruiter.getId()));
                } else {
                    Map<Long, DocumentEmbedding> mergedJobs = new LinkedHashMap<>();
                    for (DocumentEmbedding activeChunk : embeddingRepository.findActiveJobEmbeddings()) {
                        mergedJobs.put(activeChunk.getId(), activeChunk);
                    }
                    if (includeInactive) {
                        for (DocumentEmbedding ownChunk : embeddingRepository.findJobEmbeddingsByRecruiterId(callerRecruiter.getId())) {
                            mergedJobs.put(ownChunk.getId(), ownChunk);
                        }
                    }
                    collected.addAll(mergedJobs.values());
                }
            } else {
                collected.addAll(embeddingRepository.findActiveJobEmbeddings());
            }
        }

        return collected;
    }

    private List<VectorSearchResultDTO> scoreAndRankDocuments(
            List<DocumentEmbedding> chunks,
            float[] queryVector,
            double queryNorm,
            double minSimilarity,
            int topK
    ) {
        String activeModelName = embeddingService.getEmbeddingModelName();
        Map<SourceKey, DocumentMatchAccumulator> grouped = new LinkedHashMap<>();

        for (DocumentEmbedding chunk : chunks) {
            Double similarity = computeChunkSimilarity(chunk, queryVector, queryNorm, activeModelName);
            if (similarity == null) {
                continue;
            }
            SourceKey key = new SourceKey(chunk.getSourceType(), chunk.getSourceId());
            DocumentMatchAccumulator acc = grouped.computeIfAbsent(key, ignored -> new DocumentMatchAccumulator(chunk));
            acc.recordChunk(chunk, similarity, minSimilarity);
        }

        List<DocumentMatchAccumulator> filtered = grouped.values().stream()
                .filter(acc -> acc.bestSimilarity() >= minSimilarity)
                .sorted(
                        Comparator.comparingDouble(DocumentMatchAccumulator::bestSimilarity).reversed()
                                .thenComparing(Comparator.comparingInt(DocumentMatchAccumulator::matchingChunksCount).reversed())
                                .thenComparing(acc -> acc.sourceType().name())
                                .thenComparingLong(DocumentMatchAccumulator::sourceId)
                )
                .limit(topK)
                .toList();

        List<VectorSearchResultDTO> results = new ArrayList<>(filtered.size());
        for (int i = 0; i < filtered.size(); i++) {
            results.add(filtered.get(i).toDTO(i + 1));
        }
        return results;
    }

    private Double computeChunkSimilarity(
            DocumentEmbedding chunk,
            float[] queryVector,
            double queryNorm,
            String activeModelName
    ) {
        if (chunk == null || chunk.getSourceType() == null || chunk.getSourceId() == null) {
            return null;
        }
        if (chunk.getModelName() != null
                && !chunk.getModelName().isBlank()
                && !chunk.getModelName().equals(activeModelName)) {
            log.debug(
                    "Skipping embedding id={} generated with mismatched model '{}' (active '{}')",
                    chunk.getId(), chunk.getModelName(), activeModelName
            );
            return null;
        }

        float[] storedVector = chunk.getEmbeddingVector();
        if (storedVector == null || storedVector.length == 0) {
            return null;
        }
        if (storedVector.length != queryVector.length) {
            throw new IllegalArgumentException(
                    "Stored embedding dimension (" + storedVector.length
                            + ") does not match query embedding dimension (" + queryVector.length + ")"
            );
        }

        double storedNorm = chunk.getVectorNorm() > 0.0 && Double.isFinite(chunk.getVectorNorm())
                ? validateFiniteVectorWithCachedNorm(storedVector, chunk.getVectorNorm())
                : validateAndComputeNorm(storedVector, "Stored vector");

        return computeCosineFromValidatedVectors(queryVector, queryNorm, storedVector, storedNorm);
    }

    private boolean matchesDocumentFilter(DocumentEmbedding chunk, Long resumeIdFilter, Long jobIdFilter) {
        if (resumeIdFilter != null && chunk.getSourceType() == EmbeddingSourceType.RESUME
                && !resumeIdFilter.equals(chunk.getSourceId())) {
            return false;
        }
        if (resumeIdFilter != null && jobIdFilter == null && chunk.getSourceType() != EmbeddingSourceType.RESUME) {
            return false;
        }
        if (jobIdFilter != null && chunk.getSourceType() == EmbeddingSourceType.JOB
                && !jobIdFilter.equals(chunk.getSourceId())) {
            return false;
        }
        return !(jobIdFilter != null && resumeIdFilter == null && chunk.getSourceType() != EmbeddingSourceType.JOB);
    }

    private Recruiter enforceSearchPermissions(
            User caller,
            EmbeddingSourceType sourceType,
            Long candidateIdFilter,
            boolean ownJobsOnly,
            boolean includeInactive
    ) {
        Role role = caller.getRole();
        if (role == Role.ADMIN) {
            return null;
        }
        if (role == Role.CANDIDATE) {
            if (ownJobsOnly || includeInactive) {
                throw new AccessDeniedException("Candidates cannot filter by recruiter-owned or inactive jobs");
            }
            if (candidateIdFilter != null) {
                if (candidateRepository == null) {
                    throw new AccessDeniedException("Candidates can only search their own resumes");
                }
                Candidate candidate = candidateRepository.findById(candidateIdFilter).orElse(null);
                boolean ownsCandidate = candidate != null
                        && candidate.getUser() != null
                        && candidate.getUser().getId().equals(caller.getId());
                if (!ownsCandidate) {
                    throw new AccessDeniedException("You do not have permission to search another candidate's resumes");
                }
            }
            return null;
        }
        if (role == Role.RECRUITER) {
            boolean needsRecruiterProfile = ownJobsOnly || includeInactive || sourceType == null || sourceType == EmbeddingSourceType.JOB;
            if (!needsRecruiterProfile || recruiterRepository == null) {
                return null;
            }
            Recruiter recruiter = recruiterRepository.findByUserEmailIgnoreCase(caller.getEmail()).orElse(null);
            if (ownJobsOnly && recruiter == null) {
                throw new EntityNotFoundException("Recruiter profile not found for user: " + caller.getEmail());
            }
            return recruiter;
        }
        throw new AccessDeniedException("Unsupported role for vector similarity search");
    }

    private void validateSearchParameters(
            String query,
            int topK,
            double minSimilarity,
            Long candidateIdFilter
    ) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query must not be null or blank");
        }
        if (topK <= 0 || topK > MAX_TOP_K) {
            throw new IllegalArgumentException("topK must be between 1 and " + MAX_TOP_K);
        }
        if (Double.isNaN(minSimilarity) || Double.isInfinite(minSimilarity) || minSimilarity < -1.0 || minSimilarity > 1.0) {
            throw new IllegalArgumentException("minSimilarity must be between -1.0 and 1.0");
        }
        if (candidateIdFilter != null && candidateIdFilter <= 0) {
            throw new IllegalArgumentException("Candidate ID must be a positive number");
        }
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        String email = authenticatedEmail == null ? "" : authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty()) {
            throw new IllegalArgumentException("Authenticated user email must not be null or blank");
        }
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("User not found for email: " + email));
    }

    private PagedResponseDTO<VectorSearchResultDTO> paginateResults(
            List<VectorSearchResultDTO> results,
            Pageable pageable
    ) {
        long totalElements = results.size();
        int pageSize = pageable.getPageSize();
        int pageNumber = pageable.getPageNumber();
        int fromIndex = pageNumber * pageSize;

        List<VectorSearchResultDTO> slice;
        if (fromIndex >= results.size()) {
            slice = List.of();
        } else {
            int toIndex = Math.min(fromIndex + pageSize, results.size());
            slice = results.subList(fromIndex, toIndex);
        }

        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / pageSize);
        boolean last = totalPages == 0 || pageNumber >= totalPages - 1;
        return new PagedResponseDTO<>(slice, pageNumber, pageSize, totalElements, totalPages, last);
    }

    private static double validateFiniteVectorWithCachedNorm(float[] vector, double cachedNorm) {
        for (float v : vector) {
            if (!Float.isFinite(v)) {
                throw new IllegalArgumentException("Embedding vector contains non-finite value (NaN or Infinity)");
            }
        }
        return cachedNorm;
    }

    private static double validateAndComputeNorm(float[] vector, String label) {
        if (vector == null || vector.length == 0) {
            throw new IllegalArgumentException(label + " must not be null or empty");
        }
        double sumSquares = 0.0;
        for (float v : vector) {
            if (!Float.isFinite(v)) {
                throw new IllegalArgumentException(label + " contains non-finite value (NaN or Infinity)");
            }
            sumSquares += (double) v * (double) v;
        }
        double norm = Math.sqrt(sumSquares);
        if (norm <= 0.0 || !Double.isFinite(norm)) {
            throw new IllegalArgumentException(label + " magnitude must not be zero");
        }
        return norm;
    }

    private static double computeCosineFromValidatedVectors(
            float[] vectorA,
            double normA,
            float[] vectorB,
            double normB
    ) {
        double dot = 0.0;
        for (int i = 0; i < vectorA.length; i++) {
            dot += (double) vectorA[i] * (double) vectorB[i];
        }
        double similarity = dot / (normA * normB);
        double clamped = Math.max(-1.0, Math.min(1.0, similarity));
        return Math.round(clamped * 1_000_000.0) / 1_000_000.0;
    }

    private static String buildSnippet(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "";
        }
        String collapsed = rawText.trim().replaceAll("\\s+", " ");
        if (collapsed.length() <= SNIPPET_MAX_LENGTH) {
            return collapsed;
        }
        return collapsed.substring(0, SNIPPET_MAX_LENGTH - 3).trim() + "...";
    }

    private record SourceKey(EmbeddingSourceType sourceType, Long sourceId) {
    }

    private record ChunkDedupKey(EmbeddingSourceType sourceType, Long sourceId, String normalizedText) {
    }

    /**
     * Retrieved authorized chunk metadata and text passed to RAG context assembly.
     */
    public record RetrievedChunk(
            EmbeddingSourceType sourceType,
            Long sourceId,
            Long candidateId,
            String title,
            int chunkIndex,
            int chunkTotal,
            double similarityScore,
            String chunkText,
            String contentHash,
            String modelName,
            LocalDateTime indexedAt
    ) {
    }

    private static final class DocumentMatchAccumulator {

        private final EmbeddingSourceType sourceType;
        private final Long sourceId;
        private final Long candidateId;
        private final String title;
        private final int totalChunks;
        private final String modelName;
        private double bestSimilarity = Double.NEGATIVE_INFINITY;
        private int bestChunkIndex = 0;
        private String bestSnippet = "";
        private int matchingChunksCount = 0;
        private LocalDateTime latestIndexedAt;

        private DocumentMatchAccumulator(DocumentEmbedding first) {
            this.sourceType = first.getSourceType();
            this.sourceId = first.getSourceId();
            this.candidateId = first.getCandidateId();
            this.title = first.getSourceTitle() != null && !first.getSourceTitle().isBlank()
                    ? first.getSourceTitle()
                    : (sourceType == EmbeddingSourceType.RESUME ? "Resume #" + sourceId : "Job #" + sourceId);
            this.totalChunks = Math.max(first.getChunkTotal(), 1);
            this.modelName = first.getModelName();
            this.latestIndexedAt = first.getUpdatedAt() != null ? first.getUpdatedAt() : first.getCreatedAt();
        }

        private void recordChunk(DocumentEmbedding chunk, double similarity, double minSimilarity) {
            if (similarity >= minSimilarity) {
                matchingChunksCount++;
            }
            if (similarity > bestSimilarity) {
                bestSimilarity = similarity;
                bestChunkIndex = chunk.getChunkIndex();
                bestSnippet = buildSnippet(chunk.getChunkText());
            }
            LocalDateTime ts = chunk.getUpdatedAt() != null ? chunk.getUpdatedAt() : chunk.getCreatedAt();
            if (ts != null && (latestIndexedAt == null || ts.isAfter(latestIndexedAt))) {
                latestIndexedAt = ts;
            }
        }

        private double bestSimilarity() {
            return bestSimilarity;
        }

        private int matchingChunksCount() {
            return matchingChunksCount;
        }

        private EmbeddingSourceType sourceType() {
            return sourceType;
        }

        private Long sourceId() {
            return sourceId;
        }

        private VectorSearchResultDTO toDTO(int rank) {
            return new VectorSearchResultDTO(
                    rank,
                    sourceType,
                    sourceId,
                    candidateId,
                    title,
                    bestSimilarity,
                    bestChunkIndex,
                    matchingChunksCount,
                    totalChunks,
                    bestSnippet,
                    modelName,
                    latestIndexedAt
            );
        }
    }
}
