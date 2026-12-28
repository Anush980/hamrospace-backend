package com.anush.hamrospace.inquiry.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.anush.hamrospace.inquiry.dto.response.InquiryResponse;
import com.anush.hamrospace.inquiry.entity.ListingInquiry;

@Mapper(componentModel = "spring")
public interface InquiryMapper {

    @Mapping(target = "listingId", source = "listing.id")
    @Mapping(target = "listingTitle", source = "listing.title")
    @Mapping(target = "inquirerId", source = "inquirer.id")
    @Mapping(target = "inquirerName", source = "inquirer.profile.fullName")
    InquiryResponse toResponse(ListingInquiry inquiry);
}
