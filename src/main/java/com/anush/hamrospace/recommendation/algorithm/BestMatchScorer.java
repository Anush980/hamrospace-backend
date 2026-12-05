package com.anush.hamrospace.recommendation.algorithm;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Component;

import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.recommendation.config.RecommendationProperties;

import lombok.RequiredArgsConstructor;

/**
 * Pure scoring logic for the BEST_MATCH mode.
 *
 * <p>Every signal is normalised to {@code [0, 1]}, multiplied by its weight,
 * and then divided by the sum of the <em>active</em> weights. This means a
 * request without a keyword or location is not penalised just because those
 * signals are unavailable.</p>
 */
@Component
@RequiredArgsConstructor
public class BestMatchScorer {

    private final RecommendationProperties properties;

    public ScoreBreakdown score(Listing listing, String keyword, Point centerPoint) {
        RecommendationProperties.BestMatchWeights weights = properties.getBestMatch();

        boolean hasKeyword = keyword != null && !keyword.isBlank();
        // Keep the distance weight active for every listing in the request. A listing with no
        // coordinates then receives distance=0 instead of silently dropping the signal.
        boolean hasLocation = centerPoint != null;

        double text = hasKeyword ? textScore(listing, keyword) : 0.0;
        double distance = hasLocation ? distanceScore(listing.getCoordinates(), centerPoint) : 0.0;
        double rating = ratingScore(listing);
        double verified = listing.isVerified() ? 1.0 : 0.0;
        double recency = recencyScore(listing.getCreatedAt());
        double popularity = popularityScore(listing.getReviewCount());

        double weightedSum = 0.0;
        double activeWeight = 0.0;

        if (hasKeyword) {
            weightedSum += text * weights.getText();
            activeWeight += weights.getText();
        }
        if (hasLocation) {
            weightedSum += distance * weights.getDistance();
            activeWeight += weights.getDistance();
        }

        weightedSum += rating * weights.getRating();
        activeWeight += weights.getRating();

        weightedSum += verified * weights.getVerified();
        activeWeight += weights.getVerified();

        weightedSum += recency * weights.getRecency();
        activeWeight += weights.getRecency();

        weightedSum += popularity * weights.getPopularity();
        activeWeight += weights.getPopularity();

        double total = activeWeight > 0.0 ? weightedSum / activeWeight : 0.0;

        return new ScoreBreakdown(text, distance, rating, verified, recency, popularity, clamp(total));
    }

    private double textScore(Listing listing, String keyword) {
        String needle = keyword.trim().toLowerCase(Locale.ROOT);
        if (contains(listing.getTitle(), needle)) {
            return 1.0;
        }
        if (contains(listing.getTagline(), needle)) {
            return 0.75;
        }
        if (contains(listing.getAddress(), needle)) {
            return 0.5;
        }
        if (contains(listing.getDescription(), needle)) {
            return 0.25;
        }
        return 0.0;
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private double distanceScore(Point listingPoint, Point centerPoint) {
        Double distanceKm = GeoDistance.km(listingPoint, centerPoint);
        if (distanceKm == null) {
            return 0.0;
        }
        double decayKm = Math.max(1.0, properties.getBestMatchDistanceDecayKm());
        return clamp(1.0 / (1.0 + distanceKm / decayKm));
    }

    /**
     * Bayesian rating: listings with few reviews are pulled toward a global
     * average, so "5.0 from one review" does not beat "4.8 from 50 reviews".
     */
    private double ratingScore(Listing listing) {
        double reviewCount = listing.getReviewCount() == null ? 0.0 : listing.getReviewCount();
        double averageRating = listing.getAverageRating() == null ? 0.0 : listing.getAverageRating().doubleValue();
        double minimumReviews = Math.max(1.0, properties.getMinimumReviewsForRating());
        double globalAverage = clamp(properties.getGlobalAverageRating() / 5.0, 0.0, 1.0) * 5.0;

        double weightedSum = reviewCount * averageRating + minimumReviews * globalAverage;
        double totalReviews = reviewCount + minimumReviews;
        double bayesianAverage = totalReviews > 0.0 ? weightedSum / totalReviews : 0.0;

        return clamp(bayesianAverage / 5.0);
    }

    private double recencyScore(Instant createdAt) {
        if (createdAt == null) {
            return 0.0;
        }
        long halfLifeDays = Math.max(1L, properties.getRecencyHalfLifeDays());
        Duration age = Duration.between(createdAt, Instant.now());
        if (age.isNegative()) {
            return 1.0;
        }
        if (age.toDays() <= halfLifeDays) {
            return 1.0;
        }
        if (age.toDays() <= halfLifeDays * 3) {
            return 0.5;
        }
        return 0.0;
    }

    private double popularityScore(Integer reviewCountValue) {
        double reviewCount = reviewCountValue == null ? 0.0 : reviewCountValue;
        double cap = Math.max(1.0, properties.getPopularityCapReviews());
        return clamp(Math.log1p(reviewCount) / Math.log1p(cap));
    }

    private double clamp(double value) {
        return clamp(value, 0.0, 1.0);
    }

    private double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }
}
