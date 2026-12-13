package com.anush.hamrospace.listing.dto.request;

import com.anush.hamrospace.listing.enums.ListingReportStatus;

import jakarta.validation.constraints.NotNull;

public record ListingReportStatusRequest(
        @NotNull(message = "Status is required")
        ListingReportStatus status
) {
}
