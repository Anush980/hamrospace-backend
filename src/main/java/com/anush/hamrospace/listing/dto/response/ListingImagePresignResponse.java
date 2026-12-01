package com.anush.hamrospace.listing.dto.response;

import java.util.List;

public record ListingImagePresignResponse(
        List<PresignedFileDto> files
) {
    public record PresignedFileDto(
            String fileName,
            String objectKey,
            String uploadUrl,
            String publicUrl
    ) {}
}