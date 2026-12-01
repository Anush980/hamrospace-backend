package com.anush.hamrospace.listing.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ListingImageSyncRequest(

        @NotNull(message = "Listing images list is required")
        List<@NotBlank(message = "Object key cannot be blank") String> objectKeys
    )
        {
}
