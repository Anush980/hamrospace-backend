package com.anush.hamrospace.listing.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.ListingReportReason;
import com.anush.hamrospace.listing.enums.ListingReportStatus;

public record ListingReportResponse(
        UUID id,
        UUID listingId,
        String listingTitle,
        String listingAddress,
        UUID reporterId,
        String reporterName,
        String reporterEmail,
        ListingReportReason reason,
        String message,
        ListingReportStatus status,
        Instant createdAt
) {
}
