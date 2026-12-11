package com.anush.hamrospace.booking.service.impl;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;

class BookingServiceImplRefundTest {

    private static final ZoneId KATHMANDU = ZoneId.of("Asia/Kathmandu");

    private Booking paidBooking(String fee, String platformFee, Instant paidAt) {
        Booking b = new Booking();
        b.setBookingFeeAmount(new BigDecimal(fee));
        b.setPlatformFeeAmount(new BigDecimal(platformFee));
        b.setBookingFeePaidAt(paidAt);
        b.setBookingFeeStatus(BookingFeeStatus.PAID);
        return b;
    }

    @Test
    void guestCancel_samePaymentDay_refundsFullRefundable_portion_platformFeeKept() {
        Instant paidToday = LocalDate.now(KATHMANDU).atStartOfDay(KATHMANDU).plusHours(10).toInstant();
        Booking b = paidBooking("1000.00", "200.00", paidToday);
        var r = BookingServiceImpl.calculateGuestCancellationRefund(b);
        assertEquals(new BigDecimal("800.00"), r.refundAmount());
        assertEquals(BookingFeeStatus.REFUND_PENDING, r.status());
    }

    @Test
    void guestCancel_afterPaymentDay_refundsFiftyPercentOfRefundable() {
        Instant yesterday = LocalDate.now(KATHMANDU).minusDays(1).atStartOfDay(KATHMANDU).plusHours(10).toInstant();
        Booking b = paidBooking("1000.00", "200.00", yesterday);
        var r = BookingServiceImpl.calculateGuestCancellationRefund(b);
        assertEquals(new BigDecimal("400.00"), r.refundAmount());
        assertEquals(BookingFeeStatus.REFUND_PENDING, r.status());
    }

    @Test
    void guestCancel_zeroPlatformFee_sameDay_fullRefund() {
        Instant paidToday = LocalDate.now(KATHMANDU).atStartOfDay(KATHMANDU).plusHours(9).toInstant();
        Booking b = paidBooking("1000.00", "0.00", paidToday);
        var r = BookingServiceImpl.calculateGuestCancellationRefund(b);
        assertEquals(new BigDecimal("1000.00"), r.refundAmount());
        assertEquals(BookingFeeStatus.REFUND_PENDING, r.status());
    }

    @Test
    void guestCancel_zeroPlatformFee_afterPaymentDay_fiftyFifty() {
        Instant twoDaysAgo = Instant.now().minus(2, ChronoUnit.DAYS);
        Booking b = paidBooking("1000.00", "0.00", twoDaysAgo);
        var r = BookingServiceImpl.calculateGuestCancellationRefund(b);
        assertEquals(new BigDecimal("500.00"), r.refundAmount());
        assertEquals(BookingFeeStatus.REFUND_PENDING, r.status());
    }

    @Test
    void hostCancel_refundsFullRefundable_portion_platformFeeKept() {
        Instant yesterday = Instant.now().minus(3, ChronoUnit.DAYS);
        Booking b = paidBooking("1000.00", "200.00", yesterday);
        var r = BookingServiceImpl.calculateHostFullRefund(b);
        assertEquals(new BigDecimal("800.00"), r.refundAmount());
        assertEquals(BookingFeeStatus.REFUND_PENDING, r.status());
    }

    @Test
    void hostCancel_zeroPlatformFee_fullRefund() {
        Booking b = paidBooking("1000.00", "0.00", Instant.now());
        var r = BookingServiceImpl.calculateHostFullRefund(b);
        assertEquals(new BigDecimal("1000.00"), r.refundAmount());
        assertEquals(BookingFeeStatus.REFUND_PENDING, r.status());
    }

    @Test
    void platformFeeAlwaysKept_evenWhenSameDay() {
        Instant paidToday = LocalDate.now(KATHMANDU).atStartOfDay(KATHMANDU).plusHours(11).toInstant();
        Booking b = paidBooking("500.00", "100.00", paidToday);
        var r = BookingServiceImpl.calculateGuestCancellationRefund(b);
        // guest gets 400, app keeps 100 platform fee
        assertEquals(new BigDecimal("400.00"), r.refundAmount());
    }
}
