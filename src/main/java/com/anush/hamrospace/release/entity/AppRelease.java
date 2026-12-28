package com.anush.hamrospace.release.entity;

import java.time.Instant;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.release.enums.ReleaseStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "app_releases", indexes = {
        @Index(name = "idx_app_releases_status", columnList = "status"),
        @Index(name = "idx_app_releases_version_code", columnList = "version_code")
})
public class AppRelease extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReleaseStatus status;

    @Column(name = "version_name", nullable = false, length = 100)
    private String versionName;

    @Column(name = "version_code", nullable = false)
    private long versionCode;

    @Column(name = "release_notes", columnDefinition = "TEXT")
    private String releaseNotes;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    @Column(name = "object_key", nullable = false, length = 500)
    private String objectKey;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "certificate_sha256", length = 64)
    private String certificateSha256;

    @Column(name = "published_at")
    private Instant publishedAt;
}
