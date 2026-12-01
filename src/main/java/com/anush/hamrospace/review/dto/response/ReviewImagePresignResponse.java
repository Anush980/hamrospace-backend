package com.anush.hamrospace.review.dto.response;

import java.util.List;

public record ReviewImagePresignResponse(
        List<PresignedFileDto> files) {

    public record PresignedFileDto(
            String fileName,
            String objectKey,
            String uploadUrl,
            String publicUrl) {
    }
}
