package com.anush.hamrospace.release.dto.response;

import java.time.Instant;
import java.util.UUID;

public record PublicAppReleaseResponse(
        UUID id,
        String versionName,
        long versionCode,
        String releaseNotes,
        long fileSizeBytes,
        String sha256,
        Instant publishedAt,
        String downloadUrl) {
}
