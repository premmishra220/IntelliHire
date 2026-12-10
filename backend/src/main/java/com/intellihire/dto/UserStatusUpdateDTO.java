package com.intellihire.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for enabling or disabling a user account by an administrator.
 */
public class UserStatusUpdateDTO {

    @NotNull(message = "Enabled status is required")
    private Boolean enabled;

    public UserStatusUpdateDTO() {
    }

    public UserStatusUpdateDTO(Boolean enabled) {
        this.enabled = enabled;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }
}
