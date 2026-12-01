package com.anush.hamrospace.review.dto.request;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewCreateRequest(
        @NotNull(message = "Booking id is required") UUID bookingId,
        @NotNull(message = "Listing id is required") UUID listingId,
        @NotNull(message = "Rating is required") @Min(1) @Max(5) Integer rating,
        @Size(max = 2000, message = "Comment must not exceed 2000 characters") String comment,
        @Size(max = 3, message = "A review can have at most 3 images") List<String> imageObjectKeys) {

    public ReviewCreateRequest(UUID bookingId, UUID listingId, Integer rating, String comment) {
        this(bookingId, listingId, rating, comment, List.of());
    }
}
