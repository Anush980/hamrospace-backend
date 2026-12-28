package com.anush.hamrospace.listing.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.anush.hamrospace.listing.dto.response.ListingTypeAmenityResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSpecificationResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSummaryResponse;
import com.anush.hamrospace.listing.dto.response.SpecificationResponse;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.entity.ListingTypeAmenity;
import com.anush.hamrospace.listing.entity.ListingTypeSpecification;
import com.anush.hamrospace.listing.entity.SpecDefinition;

@Mapper(componentModel = "spring")
public interface ListingMetadataMapper {

    ListingTypeResponse toResponse(ListingType listingType);

    ListingTypeSummaryResponse toSummaryResponse(ListingType listingType);

    SpecificationResponse toResponse(SpecDefinition definition);

    @Mapping(target = "listingTypeId", source = "listingType.id")
    @Mapping(target = "specificationId", source = "specification.id")
    @Mapping(target = "specificationCode", source = "specification.code")
    @Mapping(target = "specificationName", source = "specification.name")
    ListingTypeSpecificationResponse toResponse(ListingTypeSpecification link);

    @Mapping(target = "listingTypeId", source = "listingType.id")
    @Mapping(target = "amenityId", source = "amenity.id")
    @Mapping(target = "amenityName", source = "amenity.name")
    ListingTypeAmenityResponse toResponse(ListingTypeAmenity link);
}
