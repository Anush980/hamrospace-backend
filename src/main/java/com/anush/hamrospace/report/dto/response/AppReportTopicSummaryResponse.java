package com.anush.hamrospace.report.dto.response;

import java.time.Instant;

import com.anush.hamrospace.report.enums.AppReportTopic;

public record AppReportTopicSummaryResponse(
        AppReportTopic topic,
        long reportCount,
        long openReportCount,
        Instant latestReportedAt
) {
}
