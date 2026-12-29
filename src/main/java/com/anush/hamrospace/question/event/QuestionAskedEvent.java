package com.anush.hamrospace.question.event;

import java.util.UUID;

/**
 * Published after a question is stored. The notification module decides how the
 * listing host is told about it, so the Q&A module stays decoupled from notifications.
 */
public record QuestionAskedEvent(
        UUID questionId,
        UUID listingId,
        String listingTitle,
        UUID recipientId,
        String askerName,
        String questionText) {
}
