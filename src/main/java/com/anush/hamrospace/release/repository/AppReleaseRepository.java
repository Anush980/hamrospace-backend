package com.anush.hamrospace.release.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.release.entity.AppRelease;
import com.anush.hamrospace.release.enums.ReleaseStatus;

import jakarta.persistence.LockModeType;

public interface AppReleaseRepository extends AbstractRepository<AppRelease> {

    List<AppRelease> findAllByDeletedAtIsNullOrderByCreatedAtDesc();

    Optional<AppRelease> findByIdAndDeletedAtIsNull(UUID id);

    Optional<AppRelease> findFirstByStatusAndDeletedAtIsNullOrderByPublishedAtDesc(ReleaseStatus status);

    boolean existsByStatusAndDeletedAtIsNull(ReleaseStatus status);

    boolean existsByStatusNotAndDeletedAtIsNull(ReleaseStatus status);

    @Query("select coalesce(max(r.versionCode), 0) from AppRelease r where r.deletedAt is null")
    long maxVersionCode();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from AppRelease r where r.status = :status and r.deletedAt is null")
    List<AppRelease> findLockedByStatus(@Param("status") ReleaseStatus status);
}
