package com.anush.hamrospace.listing.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.ListingStatus;

public record ReportedListingSummaryResponse(
        UUID listingId,
        String listingTitle,
        String listingAddress,
        ListingStatus listingStatus,
        boolean verified,
        boolean active,
        String coverImageUrl,
        long reportCount,
        long openReportCount,
        Instant latestReportedAt
) {
}
