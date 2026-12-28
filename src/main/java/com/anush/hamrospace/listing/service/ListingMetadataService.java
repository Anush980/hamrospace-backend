package com.anush.hamrospace.listing.service;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeAmenityRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeSpecificationRequest;
import com.anush.hamrospace.listing.dto.request.SpecificationRequest;
import com.anush.hamrospace.listing.dto.response.ListingFormConfigResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeAmenityResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSpecificationResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSummaryResponse;
import com.anush.hamrospace.listing.dto.response.SpecificationResponse;

public interface ListingMetadataService {

    PageResponse<ListingTypeResponse> getListingTypes(PaginationRequest paginationRequest);

    ListingTypeResponse createListingType(ListingTypeRequest request);

    ListingTypeResponse updateListingType(UUID id, ListingTypeRequest request);

    ListingTypeResponse toggleListingTypeActive(UUID id);

    void disableListingType(UUID id);

    PageResponse<SpecificationResponse> getSpecifications(PaginationRequest paginationRequest);

    SpecificationResponse createSpecification(SpecificationRequest request);

    SpecificationResponse updateSpecification(UUID id, SpecificationRequest request);

    SpecificationResponse toggleSpecificationActive(UUID id);

    void disableSpecification(UUID id);

    ListingTypeSpecificationResponse linkSpecification(ListingTypeSpecificationRequest request);

    ListingTypeSpecificationResponse updateSpecificationLink(UUID linkId, ListingTypeSpecificationRequest request);

    void unlinkSpecification(UUID linkId);

    List<ListingTypeSpecificationResponse> getTypeSpecifications(UUID listingTypeId);

    ListingTypeAmenityResponse linkAmenity(ListingTypeAmenityRequest request);

    ListingTypeAmenityResponse updateAmenityLink(UUID linkId, ListingTypeAmenityRequest request);

    void unlinkAmenity(UUID linkId);

    List<ListingTypeAmenityResponse> getTypeAmenities(UUID listingTypeId);

    List<ListingTypeSummaryResponse> getActiveListingTypes();

    ListingFormConfigResponse getFormConfig(UUID listingTypeId);
}
