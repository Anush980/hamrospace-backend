package com.anush.hamrospace.inquiry.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.inquiry.entity.ListingInquiry;
import com.anush.hamrospace.inquiry.enums.InquiryStatus;

public interface ListingInquiryRepository extends AbstractRepository<ListingInquiry> {

    Optional<ListingInquiry> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ListingInquiry> findFirstByListingIdAndInquirerIdAndStatusAndDeletedAtIsNull(
            UUID listingId, UUID inquirerId, InquiryStatus status);

    List<ListingInquiry> findByInquirerIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID inquirerId);

    List<ListingInquiry> findByListingHostIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID hostId);

    boolean existsByListingIdAndInquirerIdAndStatusAndDeletedAtIsNull(
            UUID listingId, UUID inquirerId, InquiryStatus status);
}
