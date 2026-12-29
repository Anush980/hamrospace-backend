package com.anush.hamrospace.listing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.entity.Listing;

import jakarta.persistence.LockModeType;

public interface ListingRepository extends AbstractRepository<Listing> {
    

    Optional<Listing> findByIdAndDeletedAtIsNull(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Listing l where l.id = :id and l.deletedAt is null")
    Optional<Listing> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "select count(*) from listing l where jsonb_exists(l.specifications, :code)", nativeQuery = true)
    long countBySpecificationKey(@Param("code") String code);

    @Override
    @EntityGraph(attributePaths = { "listingType" })
    Page<Listing> findAll(Specification<Listing> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = { "listingType" })
    List<Listing> findAll(Specification<Listing> spec);

    Page<Listing> findByHostIdAndDeletedAtIsNull(UUID userId,Pageable pageable);
    long countByHostIdAndDeletedAtIsNull(UUID hostId);
    boolean existsBySlug(String slug);

    Optional<Listing> findByHostIdAndIdempotencyKey(UUID hostId, String idempotencyKey);

    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) l", nativeQuery = true)
    Integer acquireIdempotencyLock(@Param("lockKey") long lockKey);
}
