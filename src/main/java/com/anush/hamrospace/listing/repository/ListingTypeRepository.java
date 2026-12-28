package com.anush.hamrospace.listing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.entity.ListingType;

public interface ListingTypeRepository extends AbstractRepository<ListingType> {

    List<ListingType> findByActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    Optional<ListingType> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ListingType> findByCodeAndDeletedAtIsNull(String code);

    Optional<ListingType> findByCode(String code);

    boolean existsByCode(String code);
}
