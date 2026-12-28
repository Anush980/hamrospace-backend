package com.anush.hamrospace.release.dto.response;

public record PublicAppReleaseStatusResponse(
        PublicAppReleaseResponse release,
        boolean everPublished) {
}
