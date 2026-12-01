package com.anush.hamrospace.review.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReviewResponse(
        UUID id,
        UUID listingId,
        UUID authorId,
        String authorName,
        Integer rating,
        String comment,
        boolean hidden,
        List<String> imageUrls,
        Instant createdAt) {

    public ReviewResponse(
            UUID id, UUID listingId, UUID authorId, String authorName, Integer rating,
            String comment, boolean hidden, Instant createdAt) {
        this(id, listingId, authorId, authorName, rating, comment, hidden, List.of(), createdAt);
    }
}
