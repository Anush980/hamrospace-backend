package com.anush.hamrospace.report.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.report.entity.AppReport;
import com.anush.hamrospace.report.enums.AppReportTopic;

public interface AppReportRepository extends AbstractRepository<AppReport> {

    long countByTopicAndDeletedAtIsNull(AppReportTopic topic);

    @Query("""
            select r from AppReport r
            join fetch r.reporter u
            left join fetch u.profile
            where r.deletedAt is null
              and (:topic is null or r.topic = :topic)
              and (:status is null or r.status = :status)
            order by r.createdAt desc
            """)
    Page<AppReport> findReports(
            @Param("topic") AppReportTopic topic,
            @Param("status") ListingReportStatus status,
            Pageable pageable);

    @Query(value = """
            select r.topic,
                   count(r.id),
                   sum(case when r.status = com.anush.hamrospace.listing.enums.ListingReportStatus.OPEN then 1 else 0 end),
                   max(r.createdAt)
            from AppReport r
            where r.deletedAt is null
            group by r.topic
            order by count(r.id) desc, max(r.createdAt) desc
            """,
            countQuery = """
            select count(distinct r.topic)
            from AppReport r
            where r.deletedAt is null
            """)
    Page<Object[]> findTopicSummaries(Pageable pageable);
}
