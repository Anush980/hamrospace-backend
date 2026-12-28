package com.anush.hamrospace.homeservice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.homeservice.entity.ServiceCategory;

public interface ServiceCategoryRepository extends AbstractRepository<ServiceCategory> {
    Optional<ServiceCategory> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ServiceCategory> findByNameIgnoreCaseAndDeletedAtIsNull(String name);

    Optional<ServiceCategory> findByNameIgnoreCase(String name);

    List<ServiceCategory> findByDeletedAtIsNullOrderByNameAsc();

    List<ServiceCategory> findByActiveTrueAndDeletedAtIsNullOrderByNameAsc();
}
