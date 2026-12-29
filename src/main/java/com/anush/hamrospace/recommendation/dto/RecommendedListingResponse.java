package com.anush.hamrospace.recommendation.dto;

import com.anush.hamrospace.listing.dto.response.PublicListingSummaryResponse;
import com.anush.hamrospace.recommendation.algorithm.ScoreBreakdown;

/**
 * One item in the recommendation feed.
 *
 * <p>{@code score}, {@code distanceKm} and {@code breakdown} are null for
 * {@code mode=all}, because that mode intentionally performs no ranking.</p>
 */
public record RecommendedListingResponse(
        PublicListingSummaryResponse listing,
        Double score,
        Double distanceKm,
        ScoreBreakdown breakdown) {
}
