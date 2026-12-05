package com.anush.hamrospace.notification.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.anush.hamrospace.notification.service.NotificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookingNotificationListener {

    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingNotification(BookingNotificationEvent event) {
        try {
            notificationService.notifyUser(
                    event.recipientId(),
                    event.type(),
                    event.title(),
                    event.message(),
                    "BOOKING",
                    event.bookingId());
            log.info("Created booking notification type={} recipient={} booking={}",
                    event.type(), event.recipientId(), event.bookingId());
        } catch (Exception ex) {
            // Notification delivery must not roll back the booking action.
            log.warn("Failed to create booking notification for recipient {} booking {}: {}",
                    event.recipientId(), event.bookingId(), ex.getMessage());
        }
    }
}
