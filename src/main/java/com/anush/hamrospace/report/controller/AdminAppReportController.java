package com.anush.hamrospace.report.controller;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingReportStatusRequest;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.report.dto.response.AppReportResponse;
import com.anush.hamrospace.report.dto.response.AppReportTopicSummaryResponse;
import com.anush.hamrospace.report.enums.AppReportTopic;
import com.anush.hamrospace.report.service.AppReportService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.ADMIN + "/reports/app")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAppReportController {

    private final AppReportService appReportService;

    @GetMapping("/summary")
    @Operation(summary = "List app report topics sorted by most reports")
    public ApiResponse<PageResponse<AppReportTopicSummaryResponse>> getTopicSummaries(
            @Valid PaginationRequest page) {
        return ApiResponse.ok("App report summaries fetched", appReportService.getTopicSummaries(page));
    }

    @GetMapping("")
    @Operation(summary = "List app reports")
    public ApiResponse<PageResponse<AppReportResponse>> getReports(
            @RequestParam(required = false) AppReportTopic topic,
            @RequestParam(required = false) ListingReportStatus status,
            @Valid PaginationRequest page) {
        return ApiResponse.ok("App reports fetched", appReportService.getReports(topic, status, page));
    }

    @PatchMapping("/{reportId}/status")
    @Operation(summary = "Update app report status")
    public ApiResponse<AppReportResponse> updateStatus(
            @PathVariable("reportId") UUID reportId,
            @Valid @RequestBody ListingReportStatusRequest request) {
        return ApiResponse.ok("App report status updated", appReportService.updateStatus(reportId, request));
    }
}
