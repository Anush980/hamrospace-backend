package com.anush.hamrospace.question.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.question.enums.QuestionStatus;

public record QuestionResponse(
        UUID id,
        UUID listingId,
        String listingTitle,
        UUID authorId,
        String authorName,
        String questionText,
        String replyText,
        UUID repliedBy,
        String repliedByName,
        Instant repliedAt,
        boolean answered,
        QuestionStatus status,
        UUID deletedBy,
        Instant deletedAt,
        Instant createdAt,
        Instant updatedAt) {
}
