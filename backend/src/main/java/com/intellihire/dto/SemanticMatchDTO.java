package com.intellihire.dto;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Structured AI semantic matching output comparing a candidate resume against a job description.
 */
public record SemanticMatchDTO(
        Double semanticMatchScore,
        List<String> relevantExperience,
        List<String> matchingStrengths,
        List<String> skillGaps,
        String explanation
) {

    private static final Set<String> PLACEHOLDER_VALUES = Set.of(
            "none",
            "none found",
            "n/a",
            "na",
            "not applicable",
            "no skill gaps",
            "no gaps",
            "nothing found",
            "nil",
            "null"
    );

    public SemanticMatchDTO {
        semanticMatchScore = normalizeScore(semanticMatchScore);
        relevantExperience = sanitizeList(relevantExperience);
        matchingStrengths = sanitizeList(matchingStrengths);
        skillGaps = sanitizeList(skillGaps);
        explanation = sanitizeText(explanation);
    }

    private static Double normalizeScore(Double score) {
        if (score == null || Double.isNaN(score) || Double.isInfinite(score)) {
            return null;
        }
        return Math.round(score * 100.0) / 100.0;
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
