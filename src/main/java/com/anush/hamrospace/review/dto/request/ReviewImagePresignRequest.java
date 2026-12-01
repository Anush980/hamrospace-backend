package com.anush.hamrospace.review.dto.request;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReviewImagePresignRequest(
        @NotEmpty(message = "At least one file is required")
        @Size(max = 3, message = "A review can have at most 3 images")
        List<@Valid FileItem> files) {

    public record FileItem(
            @NotBlank(message = "File name is required") String fileName,

            @NotBlank(message = "Content type is required")
            @Pattern(regexp = "(?i)^image/(jpeg|jpg|png|webp)$",
                    message = "Only JPEG, PNG, and WebP images are allowed")
            String contentType,

            @Positive(message = "File size must be greater than 0") long size) {
    }
}
