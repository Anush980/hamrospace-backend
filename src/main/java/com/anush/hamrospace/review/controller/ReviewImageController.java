package com.anush.hamrospace.review.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.review.dto.request.ReviewImagePresignRequest;
import com.anush.hamrospace.review.dto.response.ReviewImagePresignResponse;
import com.anush.hamrospace.review.service.ReviewImageService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.REVIEW)
public class ReviewImageController {

    private final ReviewImageService reviewImageService;

    @PostMapping("/{bookingId}/images/presign")
    @Operation(summary = "Generate presigned upload URLs for review images")
    public ApiResponse<ReviewImagePresignResponse> generatePresignUrls(
            @PathVariable("bookingId") UUID bookingId,
            @Valid @RequestBody ReviewImagePresignRequest request) {
        return ApiResponse.ok("Presigned upload URLs generated successfully",
                reviewImageService.generatePresignUrls(bookingId, request));
    }
}
