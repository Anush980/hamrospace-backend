package com.anush.hamrospace.homeservice.repository;

import java.util.Collection;
import java.util.List;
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

    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);

    // Public/admin search uses Specification (same approach as listing recommendations/specification).
    // See HomeServiceSpecification and HomeServiceServiceImpl.

    @Query("""
            select hs from HomeService hs
            where hs.deletedAt is null and hs.owner.id = :ownerId
            order by hs.createdAt desc
            """)
    Page<HomeService> findMine(@Param("ownerId") UUID ownerId, Pageable pageable);

    /**
     * Distance is calculated by PostGIS so public search and detail responses use
     * the same spherical distance as the radius filter and nearest-first ordering.
     */
    @Query(value = """
            SELECT hs.id AS "id",
                   ST_DistanceSphere(
                       hs.location,
                       ST_SetSRID(
                           ST_MakePoint(
                               CAST(:longitude AS double precision),
                               CAST(:latitude AS double precision)),
                           4326)
                   ) / 1000.0 AS "distanceKm"
            FROM home_services hs
            WHERE hs.id IN (:ids) AND hs.location IS NOT NULL
            """, nativeQuery = true)
    List<HomeServiceDistanceProjection> findDistanceKmByIds(
            @Param("ids") Collection<UUID> ids,
            @Param("latitude") Double latitude,
            @Param("longitude") Double longitude);

    interface HomeServiceDistanceProjection {
        UUID getId();

        Double getDistanceKm();
    }
}
