package com.anush.hamrospace.listing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.entity.ListingTypeAmenity;

public interface ListingTypeAmenityRepository extends AbstractRepository<ListingTypeAmenity> {

    List<ListingTypeAmenity> findByListingTypeIdAndDeletedAtIsNullOrderByDisplayOrderAsc(UUID listingTypeId);

    List<ListingTypeAmenity> findByListingTypeIdAndAmenityActiveTrueAndAmenityDeletedAtIsNullOrderByDisplayOrderAsc(
            UUID listingTypeId);

    Optional<ListingTypeAmenity> findByListingTypeIdAndAmenityIdAndDeletedAtIsNull(UUID listingTypeId, UUID amenityId);

    Optional<ListingTypeAmenity> findByListingTypeIdAndAmenityId(UUID listingTypeId, UUID amenityId);

    Optional<ListingTypeAmenity> findByIdAndDeletedAtIsNull(UUID id);

    boolean existsByListingTypeIdAndAmenityId(UUID listingTypeId, UUID amenityId);

    boolean existsByAmenityId(UUID amenityId);
}
