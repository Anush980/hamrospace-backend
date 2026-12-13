package com.anush.hamrospace.report.service;

import java.util.UUID;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingReportStatusRequest;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.report.dto.request.AppReportCreateRequest;
import com.anush.hamrospace.report.dto.response.AppReportResponse;
import com.anush.hamrospace.report.dto.response.AppReportTopicSummaryResponse;
import com.anush.hamrospace.report.enums.AppReportTopic;

public interface AppReportService {

    AppReportResponse submitReport(AppReportCreateRequest request);

    PageResponse<AppReportTopicSummaryResponse> getTopicSummaries(PaginationRequest paginationRequest);

    PageResponse<AppReportResponse> getReports(
            AppReportTopic topic,
            ListingReportStatus status,
            PaginationRequest paginationRequest);

    AppReportResponse updateStatus(UUID reportId, ListingReportStatusRequest request);
}
