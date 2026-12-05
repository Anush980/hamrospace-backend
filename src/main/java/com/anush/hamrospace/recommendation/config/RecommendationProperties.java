package com.anush.hamrospace.recommendation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * Tunable inputs for the recommendation algorithm. Keeping these values in
 * configuration (instead of hard-coding them in the scorer) makes the viva
 * explanation simple: the algorithm is fixed, the weights are adjustable.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.recommendation")
public class RecommendationProperties {

    /** A listing needs this many reviews before its rating is fully trusted. */
    private int minimumReviewsForRating = 5;

    /** Prior rating used for listings with very few or no reviews. */
    private double globalAverageRating = 3.8;

    /** New listings stay in the top recency band for this many days. */
    private long recencyHalfLifeDays = 30;

    /** Distance at which the distance score is 0.5. This is a soft signal, not a cutoff. */
    private double bestMatchDistanceDecayKm = 20.0;

    /** Radius used by nearest mode when the client sends latitude/longitude but no radiusKm. */
    private double nearestDefaultRadiusKm = 25.0;

    /** Review count where popularity reaches 1.0. */
    private double popularityCapReviews = 100.0;

    private BestMatchWeights bestMatch = new BestMatchWeights();

    @Getter
    @Setter
    public static class BestMatchWeights {
        private double text = 0.30;
        private double distance = 0.20;
        private double rating = 0.25;
        private double verified = 0.05;
        private double recency = 0.10;
        private double popularity = 0.10;
    }
}
