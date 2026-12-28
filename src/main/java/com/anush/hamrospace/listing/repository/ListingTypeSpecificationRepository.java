package com.anush.hamrospace.listing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.entity.ListingTypeSpecification;

public interface ListingTypeSpecificationRepository extends AbstractRepository<ListingTypeSpecification> {

    List<ListingTypeSpecification> findByListingTypeIdAndDeletedAtIsNullOrderByDisplayOrderAsc(UUID listingTypeId);

    List<ListingTypeSpecification> findByListingTypeIdAndSpecificationActiveTrueAndSpecificationDeletedAtIsNullOrderByDisplayOrderAsc(
            UUID listingTypeId);

    Optional<ListingTypeSpecification> findByListingTypeIdAndSpecificationIdAndDeletedAtIsNull(
            UUID listingTypeId, UUID specificationId);

    Optional<ListingTypeSpecification> findByListingTypeIdAndSpecificationId(UUID listingTypeId, UUID specificationId);

    Optional<ListingTypeSpecification> findByIdAndDeletedAtIsNull(UUID id);

    boolean existsByListingTypeIdAndSpecificationId(UUID listingTypeId, UUID specificationId);
}
