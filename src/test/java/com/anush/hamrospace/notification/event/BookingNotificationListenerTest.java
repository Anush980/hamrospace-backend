package com.anush.hamrospace.notification.event;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;

@ExtendWith(MockitoExtension.class)
class BookingNotificationListenerTest {

    @Mock
    private NotificationService notificationService;

    @Test
    void createsImportantNotificationForBookingEvent() {
        BookingNotificationListener listener = new BookingNotificationListener(notificationService);
        UUID recipientId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        listener.onBookingNotification(new BookingNotificationEvent(
                recipientId,
                NotificationType.BOOKING_CONFIRMED,
                "Booking confirmed",
                "Your booking has been confirmed.",
                bookingId));

        verify(notificationService).notifyUser(
                recipientId,
                NotificationType.BOOKING_CONFIRMED,
                "Booking confirmed",
                "Your booking has been confirmed.",
                "BOOKING",
                bookingId);
    }

    @Test
    void swallowsNotificationFailuresSoBookingFlowIsNotBroken() {
        BookingNotificationListener listener = new BookingNotificationListener(notificationService);
        UUID recipientId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        BookingNotificationEvent event = new BookingNotificationEvent(
                recipientId, NotificationType.BOOKING_CONFIRMED, "t", "m", bookingId);

        doThrow(new RuntimeException("boom")).when(notificationService)
                .notifyUser(recipientId, NotificationType.BOOKING_CONFIRMED, "t", "m", "BOOKING", bookingId);

        // Should not throw.
        listener.onBookingNotification(event);
    }
}
