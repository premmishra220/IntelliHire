package com.intellihire.dto;

import java.time.LocalDateTime;

/**
 * Lightweight summary of an uploaded resume associated with a candidate.
 */
public class ResumeSummaryDTO {

    private Long id;
    private String originalFileName;
    private String fileType;
    private Long fileSize;
    private LocalDateTime uploadedAt;
    private boolean textExtracted;

    /**
     * Default no-argument constructor.
     */
    public ResumeSummaryDTO() {
    }

    /**
     * Constructs a {@code ResumeSummaryDTO} from stored resume metadata.
     */
    public ResumeSummaryDTO(
            Long id,
            String originalFileName,
            String fileType,
            Long fileSize,
            LocalDateTime uploadedAt,
            boolean textExtracted
    ) {
        this.id = id;
        this.originalFileName = originalFileName;
        this.fileType = fileType;
        this.fileSize = fileSize;
        this.uploadedAt = uploadedAt;
        this.textExtracted = textExtracted;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public String getFileType() {
        return fileType;
    }

    public void setFileType(String fileType) {
        this.fileType = fileType;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(LocalDateTime uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    public boolean isTextExtracted() {
        return textExtracted;
    }

    public void setTextExtracted(boolean textExtracted) {
        this.textExtracted = textExtracted;
    }
}
