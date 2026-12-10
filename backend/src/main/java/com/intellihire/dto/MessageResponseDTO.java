package com.intellihire.dto;

/**
 * Generic message response payload for authentication status endpoints.
 */
public class MessageResponseDTO {

    private String message;

    public MessageResponseDTO() {
    }

    public MessageResponseDTO(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
