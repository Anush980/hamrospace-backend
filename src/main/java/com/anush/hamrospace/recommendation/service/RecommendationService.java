package com.anush.hamrospace.recommendation.service;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.recommendation.dto.RecommendedListingResponse;

public interface RecommendationService {

    PageResponse<RecommendedListingResponse> getHomeRecommendations(String mode,
            ListingFilterRequest filterRequest,
            PaginationRequest paginationRequest);
}
