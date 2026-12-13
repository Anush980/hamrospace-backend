package com.anush.hamrospace.listing.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.entity.ListingReport;
import com.anush.hamrospace.listing.enums.ListingReportReason;
import com.anush.hamrospace.listing.enums.ListingReportStatus;

public interface ListingReportRepository extends AbstractRepository<ListingReport> {

    boolean existsByListingIdAndReporterIdAndDeletedAtIsNull(UUID listingId, UUID reporterId);

    long countByListingIdAndDeletedAtIsNull(UUID listingId);

    @Query("""
            select r from ListingReport r
            join fetch r.listing l
            join fetch r.reporter u
            left join fetch u.profile
            where r.deletedAt is null
              and (:listingId is null or l.id = :listingId)
              and (:status is null or r.status = :status)
              and (:reason is null or r.reason = :reason)
            order by r.createdAt desc
            """)
    Page<ListingReport> findReports(
            @Param("listingId") UUID listingId,
            @Param("status") ListingReportStatus status,
            @Param("reason") ListingReportReason reason,
            Pageable pageable);

    @Query(value = """
            select l.id,
                   l.title,
                   l.address,
                   l.status,
                   l.verified,
                   l.active,
                   count(r.id),
                   sum(case when r.status = com.anush.hamrospace.listing.enums.ListingReportStatus.OPEN then 1 else 0 end),
                   max(r.createdAt)
            from ListingReport r
            join r.listing l
            where r.deletedAt is null
              and l.deletedAt is null
            group by l.id, l.title, l.address, l.status, l.verified, l.active
            order by count(r.id) desc, max(r.createdAt) desc
            """,
            countQuery = """
            select count(distinct l.id)
            from ListingReport r
            join r.listing l
            where r.deletedAt is null
              and l.deletedAt is null
            """)
    Page<Object[]> findReportedListingSummaries(Pageable pageable);
}
