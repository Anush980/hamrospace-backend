package com.anush.hamrospace.question.event;

import java.util.UUID;

/**
 * Published after a listing host replies to (or updates a reply on) a question.
 */
public record QuestionRepliedEvent(
        UUID questionId,
        UUID listingId,
        String listingTitle,
        UUID recipientId,
        String replyText) {
}
