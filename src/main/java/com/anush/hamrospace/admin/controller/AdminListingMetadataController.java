package com.anush.hamrospace.admin.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeAmenityRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeSpecificationRequest;
import com.anush.hamrospace.listing.dto.request.SpecificationRequest;
import com.anush.hamrospace.listing.dto.response.ListingTypeAmenityResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSpecificationResponse;
import com.anush.hamrospace.listing.dto.response.SpecificationResponse;
import com.anush.hamrospace.listing.service.ListingMetadataService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.ADMIN + ApiPath.LISTING_TYPES)
@PreAuthorize("hasRole('ADMIN')")
public class AdminListingMetadataController {

    private final ListingMetadataService listingMetadataService;

    @GetMapping
    @Operation(summary = "List listing types")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<ListingTypeResponse>> getListingTypes(
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Listing types fetched successfully",
                listingMetadataService.getListingTypes(paginationRequest));
    }

    @PostMapping
    @Operation(summary = "Create listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ListingTypeResponse> createListingType(@Valid @RequestBody ListingTypeRequest request) {
        return ApiResponse.ok("Listing type created successfully",
                listingMetadataService.createListingType(request));
    }

    @PatchMapping(ApiPath.ID)
    @Operation(summary = "Update listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ListingTypeResponse> updateListingType(@PathVariable("id") UUID id,
            @Valid @RequestBody ListingTypeRequest request) {
        return ApiResponse.ok("Listing type updated successfully",
                listingMetadataService.updateListingType(id, request));
    }

    @PatchMapping(ApiPath.ID + "/toggle-active")
    @Operation(summary = "Toggle listing type active flag")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ListingTypeResponse> toggleListingTypeActive(@PathVariable("id") UUID id) {
        return ApiResponse.ok("Listing type active flag toggled successfully",
                listingMetadataService.toggleListingTypeActive(id));
    }

    @DeleteMapping(ApiPath.ID)
    @Operation(summary = "Soft-disable a listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> disableListingType(@PathVariable("id") UUID id) {
        listingMetadataService.disableListingType(id);
        return ApiResponse.ok("Listing type disabled successfully");
    }

    @GetMapping("/specifications")
    @Operation(summary = "List specifications")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<SpecificationResponse>> getSpecifications(
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Specifications fetched successfully",
                listingMetadataService.getSpecifications(paginationRequest));
    }

    @PostMapping("/specifications")
    @Operation(summary = "Create specification")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<SpecificationResponse> createSpecification(@Valid @RequestBody SpecificationRequest request) {
        return ApiResponse.ok("Specification created successfully",
                listingMetadataService.createSpecification(request));
    }

    @PatchMapping("/specifications" + ApiPath.ID)
    @Operation(summary = "Update specification")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<SpecificationResponse> updateSpecification(@PathVariable("id") UUID id,
            @Valid @RequestBody SpecificationRequest request) {
        return ApiResponse.ok("Specification updated successfully",
                listingMetadataService.updateSpecification(id, request));
    }

    @PatchMapping("/specifications" + ApiPath.ID + "/toggle-active")
    @Operation(summary = "Toggle specification active flag")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<SpecificationResponse> toggleSpecificationActive(@PathVariable("id") UUID id) {
        return ApiResponse.ok("Specification active flag toggled successfully",
                listingMetadataService.toggleSpecificationActive(id));
    }

    @DeleteMapping("/specifications" + ApiPath.ID)
    @Operation(summary = "Soft-disable a specification")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> disableSpecification(@PathVariable("id") UUID id) {
        listingMetadataService.disableSpecification(id);
        return ApiResponse.ok("Specification disabled successfully");
    }

    @PostMapping(ApiPath.ID + "/specifications")
    @Operation(summary = "Link a specification to a listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ListingTypeSpecificationResponse> linkSpecification(@PathVariable("id") UUID listingTypeId,
            @Valid @RequestBody ListingTypeSpecificationRequest request) {
        return ApiResponse.ok("Specification linked successfully",
                listingMetadataService.linkSpecification(new ListingTypeSpecificationRequest(
                        listingTypeId, request.specificationId(), request.required(), request.highlight(),
                        request.displayOrder())));
    }

    @PatchMapping("/specification-links/{linkId}")
    @Operation(summary = "Update a listing type specification link")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ListingTypeSpecificationResponse> updateSpecificationLink(
            @PathVariable("linkId") UUID linkId,
            @Valid @RequestBody ListingTypeSpecificationRequest request) {
        return ApiResponse.ok("Specification link updated successfully",
                listingMetadataService.updateSpecificationLink(linkId, request));
    }

    @DeleteMapping("/specification-links/{linkId}")
    @Operation(summary = "Unlink a specification from a listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> unlinkSpecification(@PathVariable("linkId") UUID linkId) {
        listingMetadataService.unlinkSpecification(linkId);
        return ApiResponse.ok("Specification unlinked successfully");
    }

    @GetMapping(ApiPath.ID + "/specifications")
    @Operation(summary = "List specifications linked to a listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<ListingTypeSpecificationResponse>> getTypeSpecifications(
            @PathVariable("id") UUID listingTypeId) {
        return ApiResponse.ok("Listing type specifications fetched successfully",
                listingMetadataService.getTypeSpecifications(listingTypeId));
    }

    @PostMapping(ApiPath.ID + "/amenities")
    @Operation(summary = "Link an amenity to a listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ListingTypeAmenityResponse> linkAmenity(@PathVariable("id") UUID listingTypeId,
            @Valid @RequestBody ListingTypeAmenityRequest request) {
        return ApiResponse.ok("Amenity linked successfully",
                listingMetadataService.linkAmenity(new ListingTypeAmenityRequest(
                        listingTypeId, request.amenityId(), request.displayOrder())));
    }

    @PatchMapping("/amenities/{linkId}")
    @Operation(summary = "Update a listing type amenity link")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ListingTypeAmenityResponse> updateAmenityLink(@PathVariable("linkId") UUID linkId,
            @Valid @RequestBody ListingTypeAmenityRequest request) {
        return ApiResponse.ok("Amenity link updated successfully",
                listingMetadataService.updateAmenityLink(linkId, request));
    }

    @DeleteMapping("/amenities/{linkId}")
    @Operation(summary = "Unlink an amenity from a listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> unlinkAmenity(@PathVariable("linkId") UUID linkId) {
        listingMetadataService.unlinkAmenity(linkId);
        return ApiResponse.ok("Amenity unlinked successfully");
    }

    @GetMapping(ApiPath.ID + "/amenities")
    @Operation(summary = "List amenities linked to a listing type")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<ListingTypeAmenityResponse>> getTypeAmenities(
            @PathVariable("id") UUID listingTypeId) {
        return ApiResponse.ok("Listing type amenities fetched successfully",
                listingMetadataService.getTypeAmenities(listingTypeId));
    }
}
