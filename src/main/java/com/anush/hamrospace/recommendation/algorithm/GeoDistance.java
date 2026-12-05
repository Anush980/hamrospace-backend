package com.anush.hamrospace.recommendation.algorithm;

import org.locationtech.jts.geom.Point;

/**
 * Small, dependency-free Haversine implementation used by the recommendation
 * algorithm. JTS stores longitude in X and latitude in Y.
 */
public final class GeoDistance {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    private GeoDistance() {
    }

    public static Double km(Point from, Point to) {
        if (from == null || to == null) {
            return null;
        }
        return km(from.getY(), from.getX(), to.getY(), to.getX());
    }

    public static double km(double latitude1, double longitude1, double latitude2, double longitude2) {
        double lat1 = Math.toRadians(latitude1);
        double lat2 = Math.toRadians(latitude2);
        double deltaLat = lat2 - lat1;
        double deltaLon = Math.toRadians(longitude2 - longitude1);

        double sinLat = Math.sin(deltaLat / 2.0);
        double sinLon = Math.sin(deltaLon / 2.0);
        double a = sinLat * sinLat + Math.cos(lat1) * Math.cos(lat2) * sinLon * sinLon;
        a = Math.min(1.0, Math.max(0.0, a));
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));

        return EARTH_RADIUS_KM * c;
    }
}
