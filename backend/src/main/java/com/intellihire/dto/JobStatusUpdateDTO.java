package com.intellihire.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for activating or deactivating a recruiter's job posting.
 */
public class JobStatusUpdateDTO {

    @NotNull(message = "Active status is required")
    private Boolean active;

    public JobStatusUpdateDTO() {
    }

    public JobStatusUpdateDTO(Boolean active) {
        this.active = active;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }
}
