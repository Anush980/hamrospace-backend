package com.anush.hamrospace.report.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.report.dto.request.AppReportCreateRequest;
import com.anush.hamrospace.report.dto.response.AppReportResponse;
import com.anush.hamrospace.report.service.AppReportService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + "/reports/app")
public class AppReportController {

    private final AppReportService appReportService;

    @PostMapping("")
    @Operation(summary = "Report an app issue")
    public ApiResponse<AppReportResponse> submitAppReport(
            @Valid @RequestBody AppReportCreateRequest request) {
        return ApiResponse.ok("App issue reported successfully", appReportService.submitReport(request));
    }
}
