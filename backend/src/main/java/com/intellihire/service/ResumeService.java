package com.intellihire.service;

import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.Resume;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Service layer encapsulating business logic and file storage for {@link Resume} entities.
 */
@Service
public class ResumeService {

    private static final Logger log = LoggerFactory.getLogger(ResumeService.class);

    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;

    private static final Map<String, String> ALLOWED_FILE_TYPES = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );

    private final ResumeRepository resumeRepository;
    private final ResumeParserService resumeParserService;
    private final CandidateRepository candidateRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final AuditService auditService;
    private final EmbeddingService embeddingService;
    private final Path storageDirectory;

    /**
     * Constructs a {@code ResumeService} with its repository, parser, and configurable upload directory.
     */
    public ResumeService(
            ResumeRepository resumeRepository,
            ResumeParserService resumeParserService,
            @Value("${intellihire.storage.resume-dir:${user.home}/intellihire/uploads/resumes}") String resumeUploadDir
    ) {
        this(resumeRepository, resumeParserService, null, null, null, null, resumeUploadDir);
    }

    /**
     * Constructs a {@code ResumeService} with candidate repository integration for optional resume linking.
     */
    public ResumeService(
            ResumeRepository resumeRepository,
            ResumeParserService resumeParserService,
            CandidateRepository candidateRepository,
            @Value("${intellihire.storage.resume-dir:${user.home}/intellihire/uploads/resumes}") String resumeUploadDir
    ) {
        this(resumeRepository, resumeParserService, candidateRepository, null, null, null, resumeUploadDir);
    }

    /**
     * Constructs a {@code ResumeService} with candidate, application, and audit dependencies.
     */
    public ResumeService(
            ResumeRepository resumeRepository,
            ResumeParserService resumeParserService,
            CandidateRepository candidateRepository,
            JobApplicationRepository jobApplicationRepository,
            AuditService auditService,
            @Value("${intellihire.storage.resume-dir:${user.home}/intellihire/uploads/resumes}") String resumeUploadDir
    ) {
        this(resumeRepository, resumeParserService, candidateRepository, jobApplicationRepository, auditService, null, resumeUploadDir);
    }

    /**
     * Constructs a {@code ResumeService} with candidate, application, audit, and embedding synchronization dependencies.
     */
    @Autowired
    public ResumeService(
            ResumeRepository resumeRepository,
            ResumeParserService resumeParserService,
            CandidateRepository candidateRepository,
            JobApplicationRepository jobApplicationRepository,
            AuditService auditService,
            EmbeddingService embeddingService,
            @Value("${intellihire.storage.resume-dir:${user.home}/intellihire/uploads/resumes}") String resumeUploadDir
    ) {
        this.resumeRepository = resumeRepository;
        this.resumeParserService = resumeParserService;
        this.candidateRepository = candidateRepository;
        this.jobApplicationRepository = jobApplicationRepository;
        this.auditService = auditService;
        this.embeddingService = embeddingService;
        this.storageDirectory = Paths.get(resumeUploadDir).toAbsolutePath().normalize();
    }

    /**
     * Validates an uploaded resume file (PDF/DOCX, non-empty, max 5 MB), stores it on disk
     * with a UUID-based filename, and persists its metadata in the database.
     *
     * @param file          uploaded multipart file
     * @param candidateName optional candidate name
     * @param email         optional candidate email
     * @return the persisted {@link Resume} metadata entity
     */
    @Transactional
    public Resume uploadResume(MultipartFile file, String candidateName, String email) {
        return uploadResume(file, candidateName, email, null);
    }

    /**
     * Validates an uploaded resume file, optionally links it to a {@link Candidate} (by explicit
     * {@code candidateId} or matching email when present), and persists its metadata in the database.
     *
     * @param file          uploaded multipart file
     * @param candidateName optional candidate name
     * @param email         optional candidate email
     * @param candidateId   optional candidate ID to associate with the uploaded resume
     * @return the persisted {@link Resume} metadata entity
     */
    @Transactional
    public Resume uploadResume(MultipartFile file, String candidateName, String email, Long candidateId) {
        Candidate linkedCandidate = resolveCandidateForUpload(candidateId, email);
        ValidatedFile validatedFile = validateUploadedFile(file);
        String storedFileName = UUID.randomUUID() + "." + validatedFile.extension();
        Path targetLocation = resolveStoragePath(storedFileName);

        storeFile(file, targetLocation);

        String resolvedName = trimToNull(candidateName);
        if (resolvedName == null && linkedCandidate != null) {
            resolvedName = linkedCandidate.getFullName();
        }
        String resolvedEmail = normalizeEmail(email);
        if (resolvedEmail == null && linkedCandidate != null) {
            resolvedEmail = linkedCandidate.getEmail();
        }

        Resume resume = new Resume(
                resolvedName,
                resolvedEmail,
                validatedFile.originalFileName(),
                storedFileName,
                validatedFile.contentType(),
                file.getSize()
        );
        resume.setCandidate(linkedCandidate);

        String extractedText = extractAndLogResumeText(targetLocation, resume);
        resume.setExtractedText(extractedText);

        try {
            Resume saved = resumeRepository.save(resume);
            if (embeddingService != null) {
                embeddingService.syncResumeEmbeddingsSafely(saved);
            }
            if (auditService != null) {
                auditService.record(
                        AuditAction.RESUME_UPLOADED,
                        "Resume",
                        saved.getId(),
                        "Uploaded resume '" + saved.getOriginalFileName() + "'"
                );
            }
            return saved;
        } catch (RuntimeException ex) {
            deleteQuietly(targetLocation);
            throw ex;
        }
    }

    /**
     * Deletes a persisted resume record and its stored file on disk if not attached to job applications.
     */
    @Transactional
    public void deleteResume(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Resume ID must be a positive number");
        }
        Resume existing = resumeRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + id));
        enforceResumeOwnershipIfCandidateRole(existing);

        if (jobApplicationRepository != null && jobApplicationRepository.existsByResumeId(id)) {
            throw new IllegalArgumentException(
                    "Cannot delete resume with id " + id + " because it is attached to existing job applications"
            );
        }

        String originalFileName = existing.getOriginalFileName();
        String storedFileName = existing.getStoredFileName();
        resumeRepository.delete(existing);
        if (embeddingService != null) {
            embeddingService.deleteResumeEmbeddings(id);
        }
        if (storedFileName != null && !storedFileName.isBlank()) {
            deleteQuietly(resolveStoragePath(storedFileName));
        }

        if (auditService != null) {
            auditService.record(
                    AuditAction.RESUME_DELETED,
                    "Resume",
                    id,
                    "Deleted resume '" + originalFileName + "'"
            );
        }
    }

    private void enforceResumeOwnershipIfCandidateRole(Resume resume) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return;
        }
        boolean isPrivileged = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth.getAuthority()) || "ROLE_RECRUITER".equals(auth.getAuthority()));
        if (isPrivileged) {
            return;
        }
        boolean isCandidate = authentication.getAuthorities().stream()
                .anyMatch(auth -> "ROLE_CANDIDATE".equals(auth.getAuthority()));
        if (!isCandidate) {
            return;
        }
        Candidate owner = resume.getCandidate();
        String callerEmail = authentication.getName();
        boolean ownsByCandidateUser = owner != null && owner.getUser() != null
                && owner.getUser().getEmail().equalsIgnoreCase(callerEmail);
        boolean ownsByResumeEmail = resume.getEmail() != null && resume.getEmail().equalsIgnoreCase(callerEmail);
        if (!ownsByCandidateUser && !ownsByResumeEmail) {
            throw new AccessDeniedException("You do not have permission to delete another candidate's resume");
        }
    }

    private Candidate resolveCandidateForUpload(Long candidateId, String email) {
        if (candidateId != null) {
            if (candidateId <= 0) {
                throw new IllegalArgumentException("Candidate ID must be a positive number");
            }
            if (candidateRepository == null) {
                throw new IllegalStateException("Candidate repository is not configured");
            }
            return candidateRepository.findById(candidateId)
                    .orElseThrow(() -> new EntityNotFoundException("Candidate not found with id: " + candidateId));
        }
        if (candidateRepository != null) {
            String normalizedEmail = normalizeEmail(email);
            if (normalizedEmail != null) {
                return candidateRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
            }
        }
        return null;
    }

    /**
     * Normalizes candidate metadata and persists the given {@link Resume} entity.
     *
     * @param resume the resume entity to persist
     * @return the persisted {@link Resume} with generated identifiers and timestamps
     * @throws IllegalArgumentException if {@code resume} is {@code null}
     */
    @Transactional
    public Resume saveResume(Resume resume) {
        if (resume == null) {
            throw new IllegalArgumentException("Resume must not be null");
        }
        resume.setCandidateName(trimToNull(resume.getCandidateName()));
        resume.setEmail(normalizeEmail(resume.getEmail()));
        Resume saved = resumeRepository.save(resume);
        if (embeddingService != null) {
            embeddingService.syncResumeEmbeddingsSafely(saved);
        }
        return saved;
    }

    /**
     * Finds a resume matching the given candidate email address.
     *
     * @param email the candidate email to search for
     * @return an {@link Optional} containing the matching {@link Resume}, or empty if not found
     * @throws IllegalArgumentException if {@code email} is {@code null} or blank
     */
    @Transactional(readOnly = true)
    public Optional<Resume> findResumeByEmail(String email) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null) {
            throw new IllegalArgumentException("Candidate email must not be null or blank");
        }
        return resumeRepository.findByEmail(normalizedEmail);
    }

    /**
     * Retrieves a resume matching the given candidate email address or fails if none exists.
     *
     * @param email the candidate email to search for
     * @return the matching {@link Resume}
     * @throws IllegalArgumentException if {@code email} is {@code null} or blank
     * @throws EntityNotFoundException if no resume exists for the given email
     */
    @Transactional(readOnly = true)
    public Resume getResumeByEmail(String email) {
        return findResumeByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Resume not found for candidate email: " + email.trim()
                ));
    }

    public Path getStorageDirectory() {
        return storageDirectory;
    }

    private ValidatedFile validateUploadedFile(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new IllegalArgumentException("Uploaded resume file must not be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new IllegalArgumentException("Uploaded file size exceeds the maximum allowed limit of 5 MB");
        }

        String rawFilename = file.getOriginalFilename();
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new IllegalArgumentException("Uploaded file must have a valid filename");
        }

        String cleanedPath = StringUtils.cleanPath(rawFilename);
        if (cleanedPath.contains("..")) {
            throw new IllegalArgumentException("Filename contains an invalid path sequence: " + rawFilename);
        }

        String originalFileName = Paths.get(cleanedPath).getFileName().toString().trim();
        String extension = extractExtension(originalFileName);
        String expectedContentType = ALLOWED_FILE_TYPES.get(extension);
        if (expectedContentType == null) {
            throw new IllegalArgumentException("Only PDF and DOCX files are supported");
        }

        String normalizedContentType = normalizeContentType(file.getContentType());
        if (!expectedContentType.equals(normalizedContentType)) {
            throw new IllegalArgumentException(
                    "Invalid content type '" + file.getContentType() + "' for ." + extension + " file"
            );
        }

        return new ValidatedFile(originalFileName, extension, normalizedContentType);
    }

    private String extractExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot <= 0 || lastDot == filename.length() - 1) {
            return "";
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
    }

    private String normalizeContentType(String contentType) {
        if (contentType == null) {
            return "";
        }
        int parameterSeparator = contentType.indexOf(';');
        String baseType = parameterSeparator >= 0 ? contentType.substring(0, parameterSeparator) : contentType;
        return baseType.trim().toLowerCase(Locale.ROOT);
    }

    private Path resolveStoragePath(String storedFileName) {
        try {
            Files.createDirectories(storageDirectory);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize resume storage directory: " + storageDirectory, ex);
        }

        Path targetLocation = storageDirectory.resolve(storedFileName).normalize();
        if (!targetLocation.startsWith(storageDirectory)) {
            throw new IllegalStateException("Cannot store file outside configured storage directory");
        }
        return targetLocation;
    }

    private void storeFile(MultipartFile file, Path targetLocation) {
        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, targetLocation, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded resume file", ex);
        }
    }

    private String extractAndLogResumeText(Path storedFilePath, Resume savedResume) {
        try {
            String extractedText = resumeParserService.extractText(storedFilePath);
            if (extractedText == null || extractedText.isBlank()) {
                log.warn(
                        "No readable text extracted from resume '{}' (stored as '{}'). The document may be empty or scanned.",
                        savedResume.getOriginalFileName(),
                        savedResume.getStoredFileName()
                );
                System.out.println("=== Extracted Resume Text (" + savedResume.getOriginalFileName()
                        + ") ===\n[No readable text found]");
                return null;
            }
            System.out.println("=== Extracted Resume Text (" + savedResume.getOriginalFileName()
                    + ") ===\n" + extractedText + "\n=== End of Extracted Resume Text ===");
            return extractedText;
        } catch (RuntimeException ex) {
            log.warn(
                    "Unable to extract text from stored resume '{}' ({}): {}",
                    savedResume.getOriginalFileName(),
                    savedResume.getStoredFileName(),
                    ex.getMessage()
            );
            return null;
        }
    }

    private void deleteQuietly(Path targetLocation) {
        try {
            Files.deleteIfExists(targetLocation);
        } catch (IOException ignored) {
            // Best-effort cleanup to avoid orphaned files when DB persistence fails.
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeEmail(String email) {
        String trimmed = trimToNull(email);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private record ValidatedFile(String originalFileName, String extension, String contentType) {
    }
}
