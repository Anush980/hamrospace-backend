package com.anush.hamrospace.admin.dto.request;

import java.util.UUID;

/**
 * Admin Q&A moderation filters. All fields optional; by default soft-deleted
 * questions are included so admins can review the full history.
 */
public record AdminQuestionFilterRequest(
        UUID listingId,
        UUID authorId,
        Boolean deleted,
        Boolean answered,
        String keyword
) {
}
