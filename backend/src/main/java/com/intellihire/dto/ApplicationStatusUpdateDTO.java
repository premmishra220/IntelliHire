package com.intellihire.dto;

import com.intellihire.entity.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for updating an application's status.
 */
public class ApplicationStatusUpdateDTO {

    @NotNull(message = "Application status must not be null")
    private ApplicationStatus status;

    /**
     * Default no-argument constructor.
     */
    public ApplicationStatusUpdateDTO() {
    }

    /**
     * Constructs an {@code ApplicationStatusUpdateDTO} with the target status.
     */
    public ApplicationStatusUpdateDTO(ApplicationStatus status) {
        this.status = status;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }
}
