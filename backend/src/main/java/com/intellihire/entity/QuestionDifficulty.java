package com.intellihire.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Locale;

/**
 * Supported difficulty levels for AI-generated interview questions.
 */
public enum QuestionDifficulty {
    EASY,
    MEDIUM,
    HARD;

    @JsonCreator
    public static QuestionDifficulty fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Question difficulty must not be null or blank");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (QuestionDifficulty value : values()) {
            if (value.name().equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException(
                "Unsupported difficulty '" + raw + "'. Allowed values: EASY, MEDIUM, HARD"
        );
    }
}
