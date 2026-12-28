package com.anush.hamrospace.payment.event.listener;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.anush.hamrospace.core.email.facade.EmailFacade;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.payment.event.BookingPaymentCompletedEvent;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class PaymentEventListener {

    private final EmailFacade emailFacade;
    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleBookingPaymentCompleted(BookingPaymentCompletedEvent event) {
        emailFacade.sendPaymentReceivedEmail(
                event.guestEmail(),
                event.guestName(),
                event.listingTitle(),
                event.moveInDate(),
                event.amount(),
                event.currency(),
                event.gateway().name(),
                event.gatewayReference(),
                event.bookingId());

        if (event.guestUserId() != null) {
            notificationService.notifyUser(
                    event.guestUserId(),
                    NotificationType.BOOKING_CONFIRMED,
                    "Booking confirmed",
                    "Your payment was received. Your booking for " + event.listingTitle() + " is confirmed.",
                    "BOOKING",
                    event.bookingId());
        }
    }
}
