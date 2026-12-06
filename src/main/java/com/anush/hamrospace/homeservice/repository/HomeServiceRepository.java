package com.anush.hamrospace.homeservice.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.homeservice.entity.HomeService;

public interface HomeServiceRepository extends AbstractRepository<HomeService> {

    Optional<HomeService> findByIdAndDeletedAtIsNull(UUID id);

    // Public/admin search uses Specification (same approach as listing recommendations/specification).
    // See HomeServiceSpecification and HomeServiceServiceImpl.

    @Query("""
            select hs from HomeService hs
            where hs.deletedAt is null and hs.owner.id = :ownerId
            order by hs.createdAt desc
            """)
    Page<HomeService> findMine(@Param("ownerId") UUID ownerId, Pageable pageable);
}
