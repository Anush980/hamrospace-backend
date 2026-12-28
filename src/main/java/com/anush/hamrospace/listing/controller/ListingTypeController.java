package com.anush.hamrospace.listing.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.listing.dto.response.ListingFormConfigResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSummaryResponse;
import com.anush.hamrospace.listing.service.ListingMetadataService;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.LISTING_TYPES)
public class ListingTypeController {

    private final ListingMetadataService listingMetadataService;

    @GetMapping
    @Operation(summary = "Get active listing types")
    public ApiResponse<List<ListingTypeSummaryResponse>> getListingTypes() {
        return ApiResponse.ok("Listing types fetched successfully",
                listingMetadataService.getActiveListingTypes());
    }

    @GetMapping(ApiPath.ID + "/form-config")
    @Operation(summary = "Get dynamic form config for a listing type")
    public ApiResponse<ListingFormConfigResponse> getFormConfig(@PathVariable("id") UUID listingTypeId) {
        return ApiResponse.ok("Listing form config fetched successfully",
                listingMetadataService.getFormConfig(listingTypeId));
    }
}
