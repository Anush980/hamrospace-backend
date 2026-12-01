package com.anush.hamrospace.booking.util;

import java.math.BigDecimal;

/**
 * Snapshot of the money split for one booking.
 *
 * amountDueAtCheckIn = totalPrice - ownerCreditAmount.
 * Guest pays the booking fee online and the remaining amount directly to the owner.
 */
public record BookingFeeBreakdown(
        BigDecimal totalPrice,
        BigDecimal bookingFeeAmount,
        BigDecimal platformFeeAmount,
        BigDecimal ownerCreditAmount,
        BigDecimal amountDueAtCheckIn) {
}
