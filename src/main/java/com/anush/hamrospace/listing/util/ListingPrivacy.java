package com.anush.hamrospace.listing.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.entity.Listing;

/**
 * Public listing responses hide the exact address and coordinates. Guests see
 * only the area and an approximate pin until the booking fee is paid.
 */
public final class ListingPrivacy {

    private static final int APPROXIMATE_SCALE = 2;

    private ListingPrivacy() {
    }

    public static String address(Listing listing) {
        if (listing == null) {
            return null;
        }
        return isOwner(listing) ? listing.getAddress() : listing.getArea();
    }

    public static Double latitude(Listing listing) {
        if (listing == null || listing.getCoordinates() == null) {
            return null;
        }
        return isOwner(listing)
                ? listing.getCoordinates().getY()
                : round(listing.getCoordinates().getY());
    }

    public static Double longitude(Listing listing) {
        if (listing == null || listing.getCoordinates() == null) {
            return null;
        }
        return isOwner(listing)
                ? listing.getCoordinates().getX()
                : round(listing.getCoordinates().getX());
    }

    public static String areaFromAddress(String address) {
        if (address == null || address.isBlank()) {
            return null;
        }
        String[] parts = address.split(",");
        String candidate = parts.length > 1
                ? parts[parts.length - 1].trim()
                : address.trim();
        return candidate.length() > 150 ? candidate.substring(0, 150) : candidate;
    }

    private static boolean isOwner(Listing listing) {
        UUID currentUserId = SecurityUtil.getCurrentUserIdOrNull();
        return currentUserId != null
                && listing.getHost() != null
                && currentUserId.equals(listing.getHost().getId());
    }

    private static Double round(Double value) {
        if (value == null) {
            return null;
        }
        return BigDecimal.valueOf(value)
                .setScale(APPROXIMATE_SCALE, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
