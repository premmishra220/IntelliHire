package com.intellihire.dto;

import com.intellihire.entity.Role;
import java.time.LocalDateTime;

/**
 * Safe user profile representation excluding credentials.
 */
public class UserResponseDTO {

    private Long id;
    private String fullName;
    private String email;
    private Role role;
    private boolean enabled;
    private boolean emailVerified = true;
    private LocalDateTime createdAt;

    public UserResponseDTO() {
    }

    public UserResponseDTO(
            Long id,
            String fullName,
            String email,
            Role role,
            boolean enabled,
            LocalDateTime createdAt
    ) {
        this(id, fullName, email, role, enabled, true, createdAt);
    }

    public UserResponseDTO(
            Long id,
            String fullName,
            String email,
            Role role,
            boolean enabled,
            boolean emailVerified,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.role = role;
        this.enabled = enabled;
        this.emailVerified = emailVerified;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
