package com.anush.hamrospace.payment.event.listener;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.anush.hamrospace.core.email.facade.EmailFacade;
import com.anush.hamrospace.payment.event.BookingPaymentCompletedEvent;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class PaymentEventListener {

    private final EmailFacade emailFacade;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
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
    }
}
