package com.anush.hamrospace.listing.dto.request;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ListingImagePresignRequest(

                @NotEmpty(message = "At least one file is required") @Size(max = 10, message = "Cannot request more than 10 files at once") @Valid List<FileItem> files) {
        public record FileItem(
                        @NotBlank(message = "File name is required") String fileName,

                        @NotBlank(message = "Content type is required") @Pattern(regexp = "(?i)^image/(jpeg|jpg|png|webp)$", message = "Only JPEG, PNG, and WebP images are allowed") String contentType,

                        @Positive(message = "File size must be greater than 0") long size) {
        }
}