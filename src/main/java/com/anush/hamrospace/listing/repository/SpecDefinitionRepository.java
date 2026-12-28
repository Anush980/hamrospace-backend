package com.anush.hamrospace.listing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.entity.SpecDefinition;

public interface SpecDefinitionRepository extends AbstractRepository<SpecDefinition> {

    List<SpecDefinition> findByActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    Optional<SpecDefinition> findByIdAndDeletedAtIsNull(UUID id);

    Optional<SpecDefinition> findByCodeAndDeletedAtIsNull(String code);

    Optional<SpecDefinition> findByCode(String code);

    boolean existsByCode(String code);
}
