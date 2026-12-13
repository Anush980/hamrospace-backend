package com.anush.hamrospace.report.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.report.enums.AppReportTopic;

public record AppReportResponse(
        UUID id,
        UUID reporterId,
        String reporterName,
        String reporterEmail,
        AppReportTopic topic,
        String message,
        String platform,
        String appVersion,
        ListingReportStatus status,
        Instant createdAt
) {
}
