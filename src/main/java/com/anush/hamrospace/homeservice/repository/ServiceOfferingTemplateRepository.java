package com.anush.hamrospace.homeservice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.anush.hamrospace.homeservice.entity.ServiceOfferingTemplate;

public interface ServiceOfferingTemplateRepository extends JpaRepository<ServiceOfferingTemplate, UUID> {

    List<ServiceOfferingTemplate> findByCategoryIdAndActiveTrueAndDeletedAtIsNullOrderByNameAsc(UUID categoryId);

    List<ServiceOfferingTemplate> findByActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    List<ServiceOfferingTemplate> findByCategoryIdAndDeletedAtIsNullOrderByNameAsc(UUID categoryId);

    List<ServiceOfferingTemplate> findByDeletedAtIsNullOrderByNameAsc();

    Optional<ServiceOfferingTemplate> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ServiceOfferingTemplate> findByCategoryIdAndNameIgnoreCaseAndDeletedAtIsNull(UUID categoryId, String name);
}
