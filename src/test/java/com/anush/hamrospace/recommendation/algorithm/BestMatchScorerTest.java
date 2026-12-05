package com.anush.hamrospace.recommendation.algorithm;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.recommendation.config.RecommendationProperties;

class BestMatchScorerTest {

    private RecommendationProperties properties;
    private BestMatchScorer scorer;
    private SpatialUtils spatialUtils;

    @BeforeEach
    void setUp() {
        properties = new RecommendationProperties();
        scorer = new BestMatchScorer(properties);
        spatialUtils = new SpatialUtils();
    }

    @Test
    void titleMatchAndExactLocationProduceFullTextAndDistanceSignals() {
        Listing listing = listing();
        listing.setTitle("Sunny Apartment");
        listing.setCoordinates(spatialUtils.createPoint(27.7172, 85.3240));

        ScoreBreakdown breakdown = scorer.score(listing, "sunny",
                spatialUtils.createPoint(27.7172, 85.3240));

        assertThat(breakdown.text()).isEqualTo(1.0);
        assertThat(breakdown.distance()).isEqualTo(1.0);
    }

    @Test
    void textMatchUsesFieldPriority() {
        Listing listing = listing();
        listing.setTitle("Sunny Apartment");
        listing.setDescription("Sunny and quiet");

        assertThat(scorer.score(listing, "sunny", null).text()).isEqualTo(1.0);

        listing.setTitle("Bright Apartment");
        assertThat(scorer.score(listing, "sunny", null).text()).isEqualTo(0.25);
    }

    @Test
    void missingKeywordAndLocationAreRenormalisedInsteadOfPenalised() {
        properties.setMinimumReviewsForRating(1);
        properties.setGlobalAverageRating(5.0);
        properties.setPopularityCapReviews(1.0);

        Listing listing = listing();
        listing.setAverageRating(new BigDecimal("5.0"));
        listing.setReviewCount(1);
        listing.setVerified(true);
        listing.setCreatedAt(Instant.now());

        ScoreBreakdown breakdown = scorer.score(listing, null, null);

        assertThat(breakdown.text()).isZero();
        assertThat(breakdown.distance()).isZero();
        assertThat(breakdown.total()).isEqualTo(1.0);
    }

    @Test
    void listingWithoutCoordinatesIsPenalisedWhenLocationIsRequested() {
        properties.setMinimumReviewsForRating(1);
        properties.setGlobalAverageRating(5.0);
        properties.setPopularityCapReviews(1.0);

        Listing withCoordinates = fullyGoodListing();
        withCoordinates.setCoordinates(spatialUtils.createPoint(27.7172, 85.3240));
        Listing withoutCoordinates = fullyGoodListing();

        double withLocationScore = scorer.score(withCoordinates, null,
                spatialUtils.createPoint(27.7172, 85.3240)).total();
        double withoutLocationScore = scorer.score(withoutCoordinates, null,
                spatialUtils.createPoint(27.7172, 85.3240)).total();

        assertThat(withLocationScore).isGreaterThan(withoutLocationScore);
    }

    @Test
    void manyGoodReviewsBeatOnePerfectReview() {
        Listing onePerfectReview = listing();
        onePerfectReview.setAverageRating(new BigDecimal("5.0"));
        onePerfectReview.setReviewCount(1);

        Listing manyGoodReviews = listing();
        manyGoodReviews.setAverageRating(new BigDecimal("4.8"));
        manyGoodReviews.setReviewCount(50);

        double perfectScore = scorer.score(onePerfectReview, null, null).rating();
        double manyReviewsScore = scorer.score(manyGoodReviews, null, null).rating();

        assertThat(manyReviewsScore).isGreaterThan(perfectScore);
    }

    @Test
    void recencyScoreUsesThreeExplainableBands() {
        Instant now = Instant.now();

        Listing fresh = listing();
        fresh.setCreatedAt(now);

        Listing recent = listing();
        recent.setCreatedAt(now.minus(40, ChronoUnit.DAYS));

        Listing old = listing();
        old.setCreatedAt(now.minus(100, ChronoUnit.DAYS));

        assertThat(scorer.score(fresh, null, null).recency()).isEqualTo(1.0);
        assertThat(scorer.score(recent, null, null).recency()).isEqualTo(0.5);
        assertThat(scorer.score(old, null, null).recency()).isZero();
    }

    private Listing fullyGoodListing() {
        Listing listing = listing();
        listing.setAverageRating(new BigDecimal("5.0"));
        listing.setReviewCount(1);
        listing.setVerified(true);
        return listing;
    }

    private Listing listing() {
        Listing listing = new Listing();
        listing.setId(UUID.randomUUID());
        listing.setCreatedAt(Instant.now());
        listing.setAverageRating(BigDecimal.ZERO);
        listing.setReviewCount(0);
        listing.setVerified(false);
        return listing;
    }
}
