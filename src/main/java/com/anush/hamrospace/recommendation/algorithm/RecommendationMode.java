package com.anush.hamrospace.recommendation.algorithm;

import java.util.Optional;

public enum RecommendationMode {
    BEST_MATCH("best_match"),
    NEAREST("nearest"),
    ALL("all");

    private final String value;

    RecommendationMode(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<RecommendationMode> fromValue(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }

        for (RecommendationMode mode : values()) {
            if (mode.value.equalsIgnoreCase(value.trim())) {
                return Optional.of(mode);
            }
        }
        return Optional.empty();
    }
}
