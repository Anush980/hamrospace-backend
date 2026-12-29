package com.anush.hamrospace.notification.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.question.event.QuestionAskedEvent;
import com.anush.hamrospace.question.event.QuestionRepliedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Turns listing Q&A events into user notifications. Listeners run after the Q&A
 * transaction commits, so a rolled back or soft-deleted question never notifies anyone.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class QuestionNotificationListener {

    private static final String REFERENCE_TYPE = "LISTING";
    private static final int SNIPPET_LENGTH = 140;

    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onQuestionAsked(QuestionAskedEvent event) {
        try {
            String title = "New question on your listing";
            String message = event.askerName() + " asked about \"" + listingLabel(event.listingTitle())
                    + "\": " + snippet(event.questionText());

            notificationService.notifyUser(
                    event.recipientId(),
                    NotificationType.LISTING_QUESTION_ASKED,
                    title,
                    message,
                    REFERENCE_TYPE,
                    event.listingId());

            log.info("Created question notification recipient={} question={} listing={}",
                    event.recipientId(), event.questionId(), event.listingId());
        } catch (Exception ex) {
            // Notification delivery must not roll back the question.
            log.warn("Failed to notify host {} about question {}: {}",
                    event.recipientId(), event.questionId(), ex.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onQuestionReplied(QuestionRepliedEvent event) {
        try {
            String title = "The host answered your question";
            String message = "Your question about \"" + listingLabel(event.listingTitle())
                    + "\" was answered: " + snippet(event.replyText());

            notificationService.notifyUser(
                    event.recipientId(),
                    NotificationType.LISTING_QUESTION_REPLIED,
                    title,
                    message,
                    REFERENCE_TYPE,
                    event.listingId());

            log.info("Created question reply notification recipient={} question={} listing={}",
                    event.recipientId(), event.questionId(), event.listingId());
        } catch (Exception ex) {
            log.warn("Failed to notify asker {} about reply on question {}: {}",
                    event.recipientId(), event.questionId(), ex.getMessage());
        }
    }

    private String listingLabel(String listingTitle) {
        return listingTitle == null || listingTitle.isBlank() ? "a listing" : listingTitle;
    }

    private String snippet(String text) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        return trimmed.length() <= SNIPPET_LENGTH
                ? trimmed
                : trimmed.substring(0, SNIPPET_LENGTH - 1) + "…";
    }
}
