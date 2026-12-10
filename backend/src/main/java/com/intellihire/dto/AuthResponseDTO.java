package com.intellihire.dto;

/**
 * Authentication response payload containing a signed JWT access token and user metadata.
 */
public class AuthResponseDTO {

    private String accessToken;
    private String tokenType;
    private long expiresInMs;
    private UserResponseDTO user;

    public AuthResponseDTO() {
    }

    public AuthResponseDTO(String accessToken, String tokenType, long expiresInMs, UserResponseDTO user) {
        this.accessToken = accessToken;
        this.tokenType = tokenType;
        this.expiresInMs = expiresInMs;
        this.user = user;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public long getExpiresInMs() {
        return expiresInMs;
    }

    public void setExpiresInMs(long expiresInMs) {
        this.expiresInMs = expiresInMs;
    }

    public UserResponseDTO getUser() {
        return user;
    }

    public void setUser(UserResponseDTO user) {
        this.user = user;
    }
}
