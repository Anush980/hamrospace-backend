package com.anush.hamrospace.recommendation.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.recommendation.dto.RecommendedListingResponse;
import com.anush.hamrospace.recommendation.service.RecommendationService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.RECOMMENDATION)
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping(ApiPath.HOME)
    @Operation(summary = "Get home recommendations (mode=best_match, nearest or all)")
    public ApiResponse<PageResponse<RecommendedListingResponse>> getHomeRecommendations(
            @RequestParam(value = "mode", defaultValue = "best_match") String mode,
            @Valid ListingFilterRequest filterRequest,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Recommendations fetched successfully",
                recommendationService.getHomeRecommendations(mode, filterRequest, paginationRequest));
    }
}
