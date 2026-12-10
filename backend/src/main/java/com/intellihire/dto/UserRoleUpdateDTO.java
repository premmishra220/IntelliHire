package com.intellihire.dto;

import com.intellihire.entity.Role;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for updating a user's assigned {@link Role} by an administrator.
 */
public class UserRoleUpdateDTO {

    @NotNull(message = "Role is required")
    private Role role;

    public UserRoleUpdateDTO() {
    }

    public UserRoleUpdateDTO(Role role) {
        this.role = role;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }
}
