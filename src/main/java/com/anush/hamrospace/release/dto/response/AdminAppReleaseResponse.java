package com.anush.hamrospace.release.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.release.enums.ReleaseStatus;

public record AdminAppReleaseResponse(
        UUID id,
        String versionName,
        long versionCode,
        String releaseNotes,
        long fileSizeBytes,
        String sha256,
        String fileName,
        String certificateSha256,
        ReleaseStatus status,
        Instant uploadedAt,
        Instant publishedAt,
        String downloadUrl) {
}
