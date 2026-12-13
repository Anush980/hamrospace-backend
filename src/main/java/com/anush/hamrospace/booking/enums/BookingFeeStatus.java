package com.anush.hamrospace.booking.enums;

public enum BookingFeeStatus {
   PENDING,
    PAID,
    /** No online booking fee collected (e.g. cash/pay-on-door). */
    NOT_REQUIRED,
    REFUND_PENDING,
    REFUNDED,
    FORFEITED
}
