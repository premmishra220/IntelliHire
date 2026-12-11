package com.intellihire.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/**
 * Supported categories for AI-generated interview questions.
 */
public enum QuestionCategory {

    TECHNICAL("Technical"),
    HR("HR"),
    PROJECT_BASED("Project-Based"),
    EXPERIENCE_BASED("Experience-Based"),
    PROBLEM_SOLVING("Problem-Solving");

    private final String label;

    QuestionCategory(String label) {
        this.label = label;
    }

    @JsonValue
    public String getLabel() {
        return label;
    }

    /**
     * Parses either an enum constant name (e.g., {@code PROJECT_BASED}) or display label
     * (e.g., {@code Project-Based}, {@code Technical}) case-insensitively.
     */
    @JsonCreator
    public static QuestionCategory fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Question category must not be null or blank");
        }
        String normalized = raw.trim()
                .replace('_', '-')
                .replaceAll("\\s+", "-")
                .toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "technical", "tech" -> TECHNICAL;
            case "hr", "behavioral", "behavioural" -> HR;
            case "project-based", "project", "projects" -> PROJECT_BASED;
            case "experience-based", "experience", "work-experience" -> EXPERIENCE_BASED;
            case "problem-solving", "problemsolving", "analytical" -> PROBLEM_SOLVING;
            default -> throw new IllegalArgumentException(
                    "Unsupported question category '" + raw + "'. Allowed: Technical, HR, Project-Based, Experience-Based, Problem-Solving"
            );
        };
    }
}
