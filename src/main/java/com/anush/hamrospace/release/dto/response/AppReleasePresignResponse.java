package com.anush.hamrospace.release.dto.response;

public record AppReleasePresignResponse(String uploadUrl, String objectKey, int expiresInSeconds) {
}
