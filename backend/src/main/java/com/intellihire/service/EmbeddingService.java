package com.intellihire.service;

import com.intellihire.dto.EmbeddingSyncStatusDTO;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.DocumentEmbedding;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.DocumentEmbeddingRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.ResumeRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service responsible for chunking resumes and job descriptions, generating vector embeddings via
 * Spring AI's configured Ollama {@link EmbeddingModel}, validating responses, and synchronizing
 * structured IEEE-754 binary vectors in MySQL.
 */
@Service
public class EmbeddingService {

    public static final int DEFAULT_CHUNK_SIZE = 350;
    public static final int DEFAULT_CHUNK_OVERLAP = 50;
    public static final int DEFAULT_MAX_CHUNKS = 100;
    public static final String DEFAULT_EMBEDDING_MODEL = "nomic-embed-text";

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    private final EmbeddingModel embeddingModel;
    private final DocumentEmbeddingRepository embeddingRepository;
    private final ResumeRepository resumeRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final RecruiterRepository recruiterRepository;
    private final UserRepository userRepository;
    private final String embeddingModelName;
    private final int chunkSize;
    private final int chunkOverlap;
    private final int maxChunksPerDocument;
    private final TokenTextSplitter textSplitter;

    /**
     * Lightweight constructor used in unit tests without controller authorization repositories.
     */
    public EmbeddingService(
            EmbeddingModel embeddingModel,
            DocumentEmbeddingRepository embeddingRepository,
            String embeddingModelName,
            int chunkSize,
            int chunkOverlap,
            int maxChunksPerDocument
    ) {
        this(
                embeddingModel,
                embeddingRepository,
                null,
                null,
                null,
                null,
                embeddingModelName,
                chunkSize,
                chunkOverlap,
                maxChunksPerDocument
        );
    }

    @Autowired
    public EmbeddingService(
            EmbeddingModel embeddingModel,
            DocumentEmbeddingRepository embeddingRepository,
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository,
            RecruiterRepository recruiterRepository,
            UserRepository userRepository,
            @Value("${spring.ai.ollama.embedding.model:" + DEFAULT_EMBEDDING_MODEL + "}") String embeddingModelName,
            @Value("${intellihire.embeddings.chunk-size:" + DEFAULT_CHUNK_SIZE + "}") int chunkSize,
            @Value("${intellihire.embeddings.chunk-overlap:" + DEFAULT_CHUNK_OVERLAP + "}") int chunkOverlap,
            @Value("${intellihire.embeddings.max-chunks-per-document:" + DEFAULT_MAX_CHUNKS + "}") int maxChunksPerDocument
    ) {
        this.embeddingModel = Objects.requireNonNull(embeddingModel, "EmbeddingModel must not be null");
        this.embeddingRepository = Objects.requireNonNull(embeddingRepository, "DocumentEmbeddingRepository must not be null");
        this.resumeRepository = resumeRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
        this.recruiterRepository = recruiterRepository;
        this.userRepository = userRepository;
        this.embeddingModelName = (embeddingModelName == null || embeddingModelName.isBlank())
                ? DEFAULT_EMBEDDING_MODEL
                : embeddingModelName.trim();

        if (chunkSize <= 0) {
            throw new IllegalArgumentException("Embedding chunkSize must be greater than 0");
        }
        if (chunkOverlap < 0 || chunkOverlap >= chunkSize) {
            throw new IllegalArgumentException(
                    "Embedding chunkOverlap must be between 0 (inclusive) and chunkSize (exclusive)"
            );
        }
        if (maxChunksPerDocument <= 0) {
            throw new IllegalArgumentException("Embedding maxChunksPerDocument must be greater than 0");
        }
        this.chunkSize = chunkSize;
        this.chunkOverlap = chunkOverlap;
        this.maxChunksPerDocument = maxChunksPerDocument;
        this.textSplitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withChunkOverlap(chunkOverlap)
                .withMinChunkSizeChars(1)
                .withMinChunkLengthToEmbed(1)
                .withMaxNumChunks(maxChunksPerDocument)
                .withKeepSeparator(true)
                .build();
    }

    /**
     * Generates, validates, and stores chunked embeddings for a persisted {@link Resume}.
     * Avoids duplicate embedding rows when identical content and model are already persisted.
     */
    @Transactional
    public EmbeddingSyncStatusDTO generateResumeEmbeddings(Resume resume) {
        if (resume == null || resume.getId() == null || resume.getId() <= 0) {
            throw new IllegalArgumentException("Persisted Resume with a valid ID is required for embeddings");
        }
        String extractedText = trimToNull(resume.getExtractedText());
        if (extractedText == null) {
            throw new IllegalArgumentException(
                    "Resume with id " + resume.getId() + " does not contain extracted text for embeddings"
            );
        }

        Long candidateId = resume.getCandidate() != null ? resume.getCandidate().getId() : null;
        String sourceTitle = trimToNull(resume.getOriginalFileName());
        return generateAndSynchronize(
                EmbeddingSourceType.RESUME,
                resume.getId(),
                candidateId,
                sourceTitle,
                extractedText
        );
    }

    /**
     * Synchronizes resume embeddings during upload/save lifecycle hooks without failing CRUD
     * if Ollama is offline locally; deletes stale embeddings if resume text is blank.
     */
    public void syncResumeEmbeddingsSafely(Resume resume) {
        if (resume == null || resume.getId() == null || resume.getId() <= 0) {
            return;
        }
        String extractedText = trimToNull(resume.getExtractedText());
        if (extractedText == null) {
            deleteResumeEmbeddings(resume.getId());
            return;
        }
        try {
            generateResumeEmbeddings(resume);
        } catch (RuntimeException ex) {
            log.warn(
                    "Skipping non-blocking resume embedding sync for resumeId={} due to error: {}",
                    resume.getId(),
                    ex.getMessage()
            );
        }
    }

    /**
     * Generates, validates, and stores chunked embeddings for a persisted {@link JobDescription}.
     */
    @Transactional
    public EmbeddingSyncStatusDTO generateJobEmbeddings(JobDescription job) {
        if (job == null || job.getId() == null || job.getId() <= 0) {
            throw new IllegalArgumentException("Persisted JobDescription with a valid ID is required for embeddings");
        }
        String jobDocumentText = buildJobEmbeddingText(job);
        String sourceTitle = trimToNull(job.getJobTitle());
        return generateAndSynchronize(
                EmbeddingSourceType.JOB,
                job.getId(),
                null,
                sourceTitle,
                jobDocumentText
        );
    }

    /**
     * Synchronizes job embeddings during job creation/update lifecycle hooks without failing CRUD
     * if Ollama is temporarily unavailable locally.
     */
    public void syncJobEmbeddingsSafely(JobDescription job) {
        if (job == null || job.getId() == null || job.getId() <= 0) {
            return;
        }
        try {
            generateJobEmbeddings(job);
        } catch (RuntimeException ex) {
            log.warn(
                    "Skipping non-blocking job embedding sync for jobId={} due to error: {}",
                    job.getId(),
                    ex.getMessage()
            );
        }
    }

    /**
     * Deletes all persisted embedding chunks associated with a deleted resume.
     */
    @Transactional
    public void deleteResumeEmbeddings(Long resumeId) {
        requirePositiveId(resumeId, "Resume ID");
        embeddingRepository.deleteBySourceTypeAndSourceId(EmbeddingSourceType.RESUME, resumeId);
    }

    /**
     * Deletes all persisted embedding chunks associated with a deleted job description.
     */
    @Transactional
    public void deleteJobEmbeddings(Long jobId) {
        requirePositiveId(jobId, "Job ID");
        embeddingRepository.deleteBySourceTypeAndSourceId(EmbeddingSourceType.JOB, jobId);
    }

    /**
     * Updates the {@code candidateId} metadata on stored resume embeddings when a resume is linked or unlinked.
     */
    @Transactional
    public void updateResumeCandidateAssociation(Long resumeId, Long candidateId) {
        requirePositiveId(resumeId, "Resume ID");
        embeddingRepository.updateCandidateIdBySource(EmbeddingSourceType.RESUME, resumeId, candidateId);
    }

    /**
     * Explicitly triggers resume embedding synchronization for an authorized candidate owner or administrator.
     */
    @Transactional
    public EmbeddingSyncStatusDTO syncResumeEmbeddingsById(String authenticatedEmail, Long resumeId) {
        Long validId = requirePositiveId(resumeId, "Resume ID");
        if (resumeRepository == null || userRepository == null) {
            throw new IllegalStateException("Required repositories are not configured");
        }
        User caller = getAuthenticatedUser(authenticatedEmail);
        Resume resume = resumeRepository.findById(validId)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + validId));
        enforceResumeAccess(caller, resume);
        return generateResumeEmbeddings(resume);
    }

    /**
     * Explicitly triggers job embedding synchronization for an authorized owning recruiter or administrator.
     */
    @Transactional
    public EmbeddingSyncStatusDTO syncJobEmbeddingsById(String authenticatedEmail, Long jobId) {
        Long validId = requirePositiveId(jobId, "Job ID");
        if (jobDescriptionRepository == null || userRepository == null) {
            throw new IllegalStateException("Required repositories are not configured");
        }
        User caller = getAuthenticatedUser(authenticatedEmail);
        JobDescription job = jobDescriptionRepository.findById(validId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + validId));
        enforceJobAccess(caller, job);
        return generateJobEmbeddings(job);
    }

    /**
     * Returns metadata-only embedding synchronization status for an authorized caller without exposing vectors.
     */
    @Transactional(readOnly = true)
    public EmbeddingSyncStatusDTO getEmbeddingStatus(
            String authenticatedEmail,
            EmbeddingSourceType sourceType,
            Long sourceId
    ) {
        if (sourceType == null) {
            throw new IllegalArgumentException("Source type is required (RESUME or JOB)");
        }
        Long validId = requirePositiveId(sourceId, sourceType == EmbeddingSourceType.RESUME ? "Resume ID" : "Job ID");
        User caller = getAuthenticatedUser(authenticatedEmail);

        if (sourceType == EmbeddingSourceType.RESUME) {
            if (resumeRepository == null) {
                throw new IllegalStateException("ResumeRepository is not configured");
            }
            Resume resume = resumeRepository.findById(validId)
                    .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + validId));
            enforceResumeAccess(caller, resume);
        } else {
            if (jobDescriptionRepository == null) {
                throw new IllegalStateException("JobDescriptionRepository is not configured");
            }
            JobDescription job = jobDescriptionRepository.findById(validId)
                    .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + validId));
            enforceJobAccess(caller, job);
        }

        List<DocumentEmbedding> stored = embeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(sourceType, validId);
        return toStatusDTO(sourceType, validId, stored);
    }

    /**
     * Generates and validates a dense float embedding vector for a natural-language search query
     * without persisting the query text as a stored document chunk.
     */
    public float[] embedQueryText(String queryText) {
        String normalized = normalizeDocumentText(queryText);
        if (normalized == null) {
            throw new IllegalArgumentException("Search query must not be null or blank");
        }
        List<ValidatedVector> vectors = generateAndValidateVectors(List.of(normalized));
        return vectors.get(0).values();
    }

    /**
     * Splits source text into overlapping token chunks while preserving source metadata on every chunk
     * and ensuring non-blank input never loses content.
     */
    public List<Document> chunkDocument(
            EmbeddingSourceType sourceType,
            Long sourceId,
            Long candidateId,
            String sourceTitle,
            String text
    ) {
        String normalized = normalizeDocumentText(text);
        if (normalized == null) {
            throw new IllegalArgumentException("Document content must not be null or blank for chunking");
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", sourceType.name());
        metadata.put("sourceId", sourceId);
        if (candidateId != null) {
            metadata.put("candidateId", candidateId);
        }
        if (sourceTitle != null) {
            metadata.put("sourceTitle", sourceTitle);
        }

        Document sourceDocument = new Document(normalized, metadata);
        List<Document> splitChunks = textSplitter.apply(List.of(sourceDocument));

        List<Document> validChunks = new ArrayList<>();
        if (splitChunks != null) {
            for (Document chunk : splitChunks) {
                if (chunk != null && chunk.getText() != null && !chunk.getText().isBlank()) {
                    validChunks.add(chunk);
                }
            }
        }
        if (validChunks.isEmpty()) {
            validChunks.add(sourceDocument);
        }

        int total = validChunks.size();
        List<Document> enriched = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            Document chunk = validChunks.get(i);
            Map<String, Object> chunkMetadata = new LinkedHashMap<>(chunk.getMetadata());
            chunkMetadata.put("chunkIndex", i);
            chunkMetadata.put("chunkTotal", total);
            enriched.add(new Document(chunk.getText().trim(), chunkMetadata));
        }
        return List.copyOf(enriched);
    }

    /**
     * Builds a canonical text document from job title, description, required skills, and experience requirements.
     */
    public String buildJobEmbeddingText(JobDescription job) {
        if (job == null) {
            throw new IllegalArgumentException("Job description must not be null for embeddings");
        }
        String title = trimToNull(job.getJobTitle());
        String description = trimToNull(job.getJobDescription());
        String skills = trimToNull(job.getRequiredSkills());
        String experience = trimToNull(job.getExperienceRequired());
        String company = trimToNull(job.getCompanyName());
        String location = trimToNull(job.getLocation());

        if (title == null && description == null && skills == null) {
            throw new IllegalArgumentException(
                    "Job description with id " + job.getId() + " does not contain text or skills for embeddings"
            );
        }

        StringBuilder sb = new StringBuilder();
        if (title != null) {
            sb.append("Job Title: ").append(title).append("\n");
        }
        if (company != null) {
            sb.append("Company: ").append(company).append("\n");
        }
        if (location != null) {
            sb.append("Location: ").append(location).append("\n");
        }
        if (experience != null) {
            sb.append("Experience Required: ").append(experience).append("\n");
        }
        if (skills != null) {
            sb.append("Required Skills: ").append(skills).append("\n");
        }
        if (description != null) {
            sb.append("Job Description:\n").append(description);
        }
        return sb.toString().trim();
    }

    private EmbeddingSyncStatusDTO generateAndSynchronize(
            EmbeddingSourceType sourceType,
            Long sourceId,
            Long candidateId,
            String sourceTitle,
            String rawText
    ) {
        String normalizedText = normalizeDocumentText(rawText);
        if (normalizedText == null) {
            throw new IllegalArgumentException("Document content must not be null or blank for embeddings");
        }
        String contentHash = sha256Hex(normalizedText);

        List<DocumentEmbedding> existing = embeddingRepository
                .findBySourceTypeAndSourceIdOrderByChunkIndexAsc(sourceType, sourceId);
        if (isExistingUpToDate(existing, contentHash, embeddingModelName)) {
            syncMetadataIfNeeded(existing, candidateId, sourceTitle);
            return toStatusDTO(sourceType, sourceId, existing);
        }

        List<Document> chunks = chunkDocument(sourceType, sourceId, candidateId, sourceTitle, normalizedText);
        List<String> chunkTexts = chunks.stream().map(Document::getText).toList();

        List<ValidatedVector> vectors = generateAndValidateVectors(chunkTexts);

        List<DocumentEmbedding> entitiesToSave = new ArrayList<>(chunks.size());
        int totalChunks = chunks.size();
        for (int i = 0; i < totalChunks; i++) {
            ValidatedVector vec = vectors.get(i);
            entitiesToSave.add(new DocumentEmbedding(
                    sourceType,
                    sourceId,
                    candidateId,
                    i,
                    totalChunks,
                    chunkTexts.get(i),
                    contentHash,
                    embeddingModelName,
                    vec.dimensions(),
                    vec.norm(),
                    vec.values(),
                    sourceTitle
            ));
        }

        try {
            if (!existing.isEmpty()) {
                embeddingRepository.deleteBySourceTypeAndSourceId(sourceType, sourceId);
                embeddingRepository.flush();
            }
            List<DocumentEmbedding> saved = embeddingRepository.saveAll(entitiesToSave);
            embeddingRepository.flush();
            return toStatusDTO(sourceType, sourceId, saved);
        } catch (DataAccessException | IllegalStateException ex) {
            log.error("Failed to persist embeddings for {} id {}: {}", sourceType, sourceId, ex.getMessage(), ex);
            throw new IllegalStateException(
                    "Failed to persist document embeddings in database: " + ex.getMessage(),
                    ex
            );
        }
    }

    private List<ValidatedVector> generateAndValidateVectors(List<String> chunkTexts) {
        EmbeddingResponse response;
        try {
            response = embeddingModel.embedForResponse(chunkTexts);
        } catch (RuntimeException ex) {
            log.error("Ollama embedding generation failed with model '{}': {}", embeddingModelName, ex.getMessage(), ex);
            throw new IllegalStateException(
                    "Failed to generate embeddings with Ollama model '" + embeddingModelName
                            + "'. Ensure Ollama is running and the model is installed (ollama pull "
                            + embeddingModelName + "): " + ex.getMessage(),
                    ex
            );
        }

        if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
            throw new IllegalStateException(
                    "Embedding model '" + embeddingModelName + "' returned an empty embedding response"
            );
        }

        List<Embedding> results = response.getResults();
        if (results.size() != chunkTexts.size()) {
            throw new IllegalStateException(
                    "Embedding model returned " + results.size() + " vectors for " + chunkTexts.size() + " text chunks"
            );
        }

        List<ValidatedVector> validated = new ArrayList<>(results.size());
        int expectedDimensions = -1;

        for (Embedding result : results) {
            if (result == null || result.getOutput() == null || result.getOutput().length == 0) {
                throw new IllegalStateException("Embedding model returned a null or zero-length vector");
            }
            float[] vector = result.getOutput();
            if (expectedDimensions < 0) {
                expectedDimensions = vector.length;
            } else if (vector.length != expectedDimensions) {
                throw new IllegalStateException(
                        "Inconsistent embedding vector dimensions: expected " + expectedDimensions
                                + " but got " + vector.length
                );
            }

            double sumSquares = 0.0;
            for (float v : vector) {
                if (!Float.isFinite(v)) {
                    throw new IllegalStateException("Embedding model returned non-finite vector value (NaN/Infinity)");
                }
                sumSquares += (double) v * (double) v;
            }
            double norm = Math.sqrt(sumSquares);
            if (norm <= 0.0) {
                throw new IllegalStateException("Embedding model returned a zero-magnitude vector");
            }
            validated.add(new ValidatedVector(vector.length, norm, vector));
        }

        return validated;
    }

    private boolean isExistingUpToDate(
            List<DocumentEmbedding> existing,
            String contentHash,
            String modelName
    ) {
        if (existing == null || existing.isEmpty()) {
            return false;
        }
        int expectedTotal = existing.size();
        for (int i = 0; i < expectedTotal; i++) {
            DocumentEmbedding chunk = existing.get(i);
            if (chunk.getChunkIndex() != i
                    || chunk.getChunkTotal() != expectedTotal
                    || !contentHash.equals(chunk.getContentHash())
                    || !modelName.equals(chunk.getModelName())) {
                return false;
            }
        }
        return true;
    }

    private void syncMetadataIfNeeded(List<DocumentEmbedding> existing, Long candidateId, String sourceTitle) {
        boolean changed = false;
        for (DocumentEmbedding item : existing) {
            if (!Objects.equals(item.getCandidateId(), candidateId)) {
                item.setCandidateId(candidateId);
                changed = true;
            }
            if (!Objects.equals(item.getSourceTitle(), sourceTitle)) {
                item.setSourceTitle(sourceTitle);
                changed = true;
            }
        }
        if (changed) {
            embeddingRepository.saveAll(existing);
        }
    }

    private EmbeddingSyncStatusDTO toStatusDTO(
            EmbeddingSourceType sourceType,
            Long sourceId,
            List<DocumentEmbedding> chunks
    ) {
        if (chunks == null || chunks.isEmpty()) {
            return new EmbeddingSyncStatusDTO(
                    sourceType,
                    sourceId,
                    null,
                    false,
                    0,
                    null,
                    embeddingModelName,
                    null,
                    null
            );
        }
        DocumentEmbedding first = chunks.get(0);
        LocalDateTime latestUpdated = chunks.stream()
                .map(DocumentEmbedding::getUpdatedAt)
                .filter(Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(first.getCreatedAt());

        return new EmbeddingSyncStatusDTO(
                sourceType,
                sourceId,
                first.getCandidateId(),
                true,
                chunks.size(),
                first.getDimensions(),
                first.getModelName(),
                first.getContentHash(),
                latestUpdated
        );
    }

    private void enforceResumeAccess(User caller, Resume resume) {
        if (caller.getRole() == Role.ADMIN) {
            return;
        }
        if (caller.getRole() == Role.CANDIDATE) {
            Candidate owner = resume.getCandidate();
            boolean ownsByCandidateUser = owner != null && owner.getUser() != null
                    && owner.getUser().getId().equals(caller.getId());
            boolean ownsByEmail = resume.getEmail() != null && resume.getEmail().equalsIgnoreCase(caller.getEmail());
            if (!ownsByCandidateUser && !ownsByEmail) {
                throw new AccessDeniedException("You do not have permission to access embeddings for another candidate's resume");
            }
            return;
        }
        throw new AccessDeniedException("You do not have permission to access resume embeddings directly");
    }

    private void enforceJobAccess(User caller, JobDescription job) {
        if (caller.getRole() == Role.ADMIN) {
            return;
        }
        if (caller.getRole() == Role.RECRUITER && recruiterRepository != null) {
            Recruiter recruiter = recruiterRepository.findByUserEmailIgnoreCase(caller.getEmail())
                    .orElseThrow(() -> new EntityNotFoundException("Recruiter profile not found for user: " + caller.getEmail()));
            if (job.getRecruiter() == null || !job.getRecruiter().getId().equals(recruiter.getId())) {
                throw new AccessDeniedException("You do not have permission to access embeddings for another recruiter's job");
            }
            return;
        }
        throw new AccessDeniedException("You do not have permission to access job embeddings");
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        String email = trimToNull(authenticatedEmail);
        if (email == null) {
            throw new IllegalArgumentException("Authenticated user email must not be null or blank");
        }
        return userRepository.findByEmailIgnoreCase(email.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new EntityNotFoundException("User not found for email: " + email));
    }

    private static Long requirePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(label + " must be a positive number");
        }
        return id;
    }

    private static String normalizeDocumentText(String text) {
        if (text == null) {
            return null;
        }
        String normalized = text.replace("\r\n", "\n").replace("\r", "\n").trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    public int getChunkSize() {
        return chunkSize;
    }

    public int getChunkOverlap() {
        return chunkOverlap;
    }

    public int getMaxChunksPerDocument() {
        return maxChunksPerDocument;
    }

    public String getEmbeddingModelName() {
        return embeddingModelName;
    }

    private record ValidatedVector(int dimensions, double norm, float[] values) {
    }
}
