package com.anush.hamrospace.recommendation.algorithm;

/**
 * The individual signals and the final weighted score for one listing.
 * Exposing this makes the recommendation decision explainable in the API and
 * in the viva: every number can be traced back to one rule.
 */
public record ScoreBreakdown(
        double text,
        double distance,
        double rating,
        double verified,
        double recency,
        double popularity,
        double total) {
}
