package com.anush.hamrospace.report.dto.request;

import com.anush.hamrospace.report.enums.AppReportTopic;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AppReportCreateRequest(
        @NotNull(message = "Report topic is required")
        AppReportTopic topic,

        @Size(max = 1000, message = "Message must be at most 1000 characters")
        String message,

        @Size(max = 60)
        String platform,

        @Size(max = 40)
        String appVersion
) {
}
