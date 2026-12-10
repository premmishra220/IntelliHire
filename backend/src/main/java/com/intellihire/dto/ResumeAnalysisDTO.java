package com.intellihire.dto;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Structured AI analysis output generated for a candidate resume.
 */
public record ResumeAnalysisDTO(
        String candidateOverview,
        List<String> technicalSkills,
        List<String> education,
        List<String> experience,
        List<String> projects,
        List<String> strengths,
        List<String> improvementAreas,
        List<String> suitableJobRoles,
        String overallAssessment
) {

    private static final Set<String> PLACEHOLDER_VALUES = Set.of(
            "none",
            "none found",
            "n/a",
            "na",
            "not applicable",
            "no improvement areas",
            "no improvement areas found",
            "nothing found",
            "nil",
            "null"
    );

    public ResumeAnalysisDTO {
        candidateOverview = sanitizeText(candidateOverview);
        technicalSkills = sanitizeList(technicalSkills);
        education = sanitizeList(education);
        experience = sanitizeList(experience);
        projects = sanitizeList(projects);
        strengths = sanitizeList(strengths);
        improvementAreas = sanitizeList(improvementAreas);
        suitableJobRoles = sanitizeList(suitableJobRoles);
        overallAssessment = sanitizeText(overallAssessment);
    }

    private static String sanitizeText(String value) {
        return value == null ? "" : value.trim();
    }

    private static List<String> sanitizeList(List<String> items) {
        if (items == null) {
            return List.of();
        }
        Map<String, String> deduplicated = new LinkedHashMap<>();
        items.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .filter(item -> !isPlaceholder(item))
                .forEach(item -> deduplicated.putIfAbsent(item.toLowerCase(Locale.ROOT), item));
        return List.copyOf(deduplicated.values());
    }

    private static boolean isPlaceholder(String value) {
        String normalized = value.replaceAll("[.!]+$", "").trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() || PLACEHOLDER_VALUES.contains(normalized);
    }
}
