package com.anush.hamrospace.listing.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.anush.hamrospace.common.mapper.MapStructMapperHelper;
import com.anush.hamrospace.common.storage.util.DefaultImageMapper;
import com.anush.hamrospace.listing.dto.request.ListingCreateRequest;
import com.anush.hamrospace.listing.dto.request.ListingUpdateRequest;
import com.anush.hamrospace.listing.dto.response.ListingDetailedResponse;
import com.anush.hamrospace.listing.dto.response.ListingImageResponse.ListingImageDto;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingImage;

import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring", uses = { DefaultImageMapper.class,
        MapStructMapperHelper.class }, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface ListingMapper {

    @Mapping(target = "coverImageUrl", source = "coverImageObjectKey", qualifiedByName = "toListingImageUrl")
    @Mapping(target = "address", expression = "java(com.anush.hamrospace.listing.util.ListingPrivacy.address(list))")
    ListingSummaryResponse toSummaryResponse(Listing list);

    @Mapping(target = "host.userId", source = "host.id")
    @Mapping(target = "host.fullName", source = "host.profile.fullName")
    @Mapping(target = "host.profileImageUrl", source = "host.profile.profileImageUrl")
    @Mapping(target = "coverImageUrl", source = "coverImageObjectKey", qualifiedByName = "toListingImageUrl")
    @Mapping(target = "address", expression = "java(com.anush.hamrospace.listing.util.ListingPrivacy.address(list))")
    @Mapping(target = "latitude", expression = "java(com.anush.hamrospace.listing.util.ListingPrivacy.latitude(list))")
    @Mapping(target = "longitude", expression = "java(com.anush.hamrospace.listing.util.ListingPrivacy.longitude(list))")
    ListingDetailedResponse toDetailedResponse(Listing list);

    @Mapping(target = "amenities", ignore = true)
    Listing toEntity(ListingCreateRequest request);

    @Mapping(target = "amenities", ignore = true)
    void updateListing(ListingUpdateRequest request, @MappingTarget Listing listing);

    @Mapping(target = "publicUrl", source = "objectKey", qualifiedByName = "toPublicUrl")
    ListingImageDto toListingImageDto(ListingImage image);
}
