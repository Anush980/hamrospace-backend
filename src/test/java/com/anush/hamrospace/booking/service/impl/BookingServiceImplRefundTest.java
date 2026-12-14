package com.anush.hamrospace.booking.service.impl;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.core.config.booking.BookingProperties;

class BookingServiceImplRefundTest {

    private static final ZoneId KATHMANDU = ZoneId.of("Asia/Kathmandu");

    private BookingServiceImpl service;

    @BeforeEach
    void setUp() {
        BookingProperties props = new BookingProperties();
        service = new BookingServiceImpl(
                null, null, null, null, props,
                null, null, null, null, null, null);
    }

    private Booking paidBooking(String fee, String platformFee, Instant moveInDate) {
        Booking b = new Booking();
        b.setBookingFeeAmount(new BigDecimal(fee));
        b.setPlatformFeeAmount(new BigDecimal(platformFee));
        b.setMoveInDate(moveInDate);
        b.setBookingFeeStatus(BookingFeeStatus.PAID);
        return b;
    }

    @Test
    void guestCancel_moreThan12HoursBeforeCheckIn_refundsFull() {
        Instant moveIn = LocalDate.now(KATHMANDU).plusDays(3).atStartOfDay(KATHMANDU).toInstant();
        Booking b = paidBooking("1000.00", "0.00", moveIn);
        var split = service.calculateGuestCancellationSplit(b);
        assertEquals(new BigDecimal("1000.00"), split.guestRefundAmount());
        assertEquals(BigDecimal.ZERO, split.hostPayoutAmount());
        assertEquals("BEFORE_12H_FULL", split.rule());
        assertEquals(BookingFeeStatus.REFUND_PENDING, split.feeStatus());
    }

    @Test
    void guestCancel_within12HoursOfCheckIn_refunds80ToGuestAnd20ToHost() {
        Instant moveIn = Instant.now().plus(2, ChronoUnit.HOURS);
        Booking b = paidBooking("1000.00", "0.00", moveIn);
        var split = service.calculateGuestCancellationSplit(b);
        assertEquals(new BigDecimal("800.00"), split.guestRefundAmount());
        assertEquals(new BigDecimal("200.00"), split.hostPayoutAmount());
        assertEquals("WITHIN_12H_80_20", split.rule());
        assertEquals(BookingFeeStatus.REFUND_PENDING, split.feeStatus());
    }

    @Test
    void hostCancel_refundsFullToGuest() {
        Instant moveIn = Instant.now().plus(1, ChronoUnit.HOURS);
        Booking b = paidBooking("1000.00", "200.00", moveIn);
        var split = service.calculateHostCancelSplit(b);
        assertEquals(new BigDecimal("800.00"), split.guestRefundAmount());
        assertEquals(BigDecimal.ZERO, split.hostPayoutAmount());
        assertEquals("HOST_CANCEL_FULL", split.rule());
    }

    @Test
    void noShow_splits5050BetweenGuestAndHost() {
        Instant moveIn = Instant.now().minus(1, ChronoUnit.DAYS);
        Booking b = paidBooking("1000.00", "0.00", moveIn);
        var split = service.calculateNoShowSplit(b);
        assertEquals(new BigDecimal("500.00"), split.guestRefundAmount());
        assertEquals(new BigDecimal("500.00"), split.hostPayoutAmount());
        assertEquals("NO_SHOW_50_50", split.rule());
    }

    @Test
    void checkedIn_credits100PercentToHost() {
        Instant moveIn = Instant.now();
        Booking b = paidBooking("1000.00", "0.00", moveIn);
        var split = service.calculateCheckedInSplit(b);
        assertEquals(BigDecimal.ZERO, split.guestRefundAmount());
        assertEquals(new BigDecimal("1000.00"), split.hostPayoutAmount());
        assertEquals("CHECKED_IN_HOST_100", split.rule());
    }
}
