package com.anush.hamrospace.listing.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Query("""
            select l from ListingTypeSpecification l
            join fetch l.specification s
            where l.listingType.id in :listingTypeIds
              and l.deletedAt is null
              and s.active = true
              and s.deletedAt is null
              and s.code = :code
            order by l.displayOrder asc
            """)
    List<ListingTypeSpecification> findActiveByListingTypeIdsAndSpecCode(
            @Param("listingTypeIds") Collection<UUID> listingTypeIds,
            @Param("code") String code);

    boolean existsByListingTypeIdAndSpecificationId(UUID listingTypeId, UUID specificationId);
}
