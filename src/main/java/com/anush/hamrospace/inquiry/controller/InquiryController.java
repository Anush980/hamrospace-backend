package com.anush.hamrospace.inquiry.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.inquiry.dto.request.InquiryCreateRequest;
import com.anush.hamrospace.inquiry.dto.request.InquiryDecisionRequest;
import com.anush.hamrospace.inquiry.dto.response.InquiryResponse;
import com.anush.hamrospace.inquiry.service.InquiryService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.INQUIRY)
public class InquiryController {

    private final InquiryService inquiryService;

    @PostMapping
    @Operation(summary = "Send an inquiry or visit request")
    public ApiResponse<InquiryResponse> createInquiry(@Valid @RequestBody InquiryCreateRequest request) {
        return ApiResponse.ok("Inquiry sent successfully", inquiryService.createInquiry(request));
    }

    @GetMapping(ApiPath.ME)
    @Operation(summary = "Get inquiries sent by me")
    public ApiResponse<List<InquiryResponse>> getMyInquiries() {
        return ApiResponse.ok("Inquiries fetched successfully", inquiryService.getMyInquiries());
    }

    @GetMapping("/requests")
    @Operation(summary = "Get incoming inquiries for my listings")
    public ApiResponse<List<InquiryResponse>> getHostRequests() {
        return ApiResponse.ok("Inquiry requests fetched successfully", inquiryService.getHostRequests());
    }

    @PatchMapping(ApiPath.ID + "/accept")
    @Operation(summary = "Accept an inquiry (host only)")
    public ApiResponse<InquiryResponse> acceptInquiry(@PathVariable("id") UUID inquiryId,
            @Valid @RequestBody(required = false) InquiryDecisionRequest request) {
        return ApiResponse.ok("Inquiry accepted successfully",
                inquiryService.acceptInquiry(inquiryId, request));
    }

    @PatchMapping(ApiPath.ID + "/reject")
    @Operation(summary = "Reject an inquiry (host only)")
    public ApiResponse<InquiryResponse> rejectInquiry(@PathVariable("id") UUID inquiryId,
            @Valid @RequestBody(required = false) InquiryDecisionRequest request) {
        return ApiResponse.ok("Inquiry rejected successfully",
                inquiryService.rejectInquiry(inquiryId, request));
    }

    @PatchMapping(ApiPath.ID + "/cancel")
    @Operation(summary = "Cancel my inquiry")
    public ApiResponse<InquiryResponse> cancelInquiry(@PathVariable("id") UUID inquiryId) {
        return ApiResponse.ok("Inquiry cancelled successfully", inquiryService.cancelInquiry(inquiryId));
    }
}
