package com.anush.hamrospace.listing.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.listing.dto.request.ListingImagePresignRequest;
import com.anush.hamrospace.listing.dto.request.ListingImageSyncRequest;
import com.anush.hamrospace.listing.dto.response.ListingImagePresignResponse;
import com.anush.hamrospace.listing.dto.response.ListingImageResponse;
import com.anush.hamrospace.listing.service.ListingImageService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.LISTING + ApiPath.ID + "/images")
public class ListingImageController {

    private final ListingImageService listingImageService;

    @PostMapping("/presign")
    @Operation(summary = "Generate presigned upload URLs for listing images")
    public ApiResponse<ListingImagePresignResponse> generatePresignUrls(
            @PathVariable("id") UUID listingId,
            @Valid @RequestBody ListingImagePresignRequest request) {
        return ApiResponse.ok(
                "Presigned upload URLs generated successfully",
                listingImageService.generatePresignUrls(listingId, request));
    }

    @PutMapping("/sync")
    @Operation(summary = "Sync listing images order, SEO alt text, and storage cleanup")
    public ApiResponse<ListingImageResponse> syncListingImages(
            @PathVariable("id") UUID listingId,
            @Valid @RequestBody ListingImageSyncRequest request) {
        return ApiResponse.ok(
                "Listing images synced successfully",
                listingImageService.syncListingImages(listingId, request));
    }
}