package com.anush.hamrospace.listing.dto.request;

import com.anush.hamrospace.listing.enums.ListingReportReason;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ListingReportCreateRequest(
        @NotNull(message = "Report reason is required")
        ListingReportReason reason,

        @Size(max = 1000, message = "Message must be at most 1000 characters")
        String message
) {
}
