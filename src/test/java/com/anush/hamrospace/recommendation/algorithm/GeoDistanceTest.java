package com.anush.hamrospace.recommendation.algorithm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.anush.hamrospace.listing.util.SpatialUtils;

class GeoDistanceTest {

    private final SpatialUtils spatialUtils = new SpatialUtils();

    @Test
    void samePointHasZeroDistance() {
        Double distance = GeoDistance.km(
                spatialUtils.createPoint(27.7172, 85.3240),
                spatialUtils.createPoint(27.7172, 85.3240));

        assertThat(distance).isZero();
    }

    @Test
    void kathmanduAndPokharaAreRoughlyOneHundredFortyKilometresApartInAStraightLine() {
        Double distance = GeoDistance.km(
                spatialUtils.createPoint(27.7172, 85.3240),
                spatialUtils.createPoint(28.2096, 83.9856));

        assertThat(distance).isBetween(135.0, 150.0);
    }

    @Test
    void missingPointReturnsNull() {
        assertThat(GeoDistance.km(null, spatialUtils.createPoint(27.7172, 85.3240))).isNull();
    }
}
