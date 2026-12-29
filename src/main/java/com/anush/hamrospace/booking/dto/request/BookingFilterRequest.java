package com.anush.hamrospace.booking.dto.request;

import java.time.LocalDate;
import java.util.UUID;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.enums.BookingUserFilter;
import com.anush.hamrospace.common.enums.PaymentMethod;

public record BookingFilterRequest(
        String keyword,
        BookingFeeStatus bookingFeeStatus,
        BookingStatus bookingStatus,
        PaymentMethod paymentMethod,
        UUID userId,
        BookingUserFilter userMatch,
        LocalDate createdFrom,
        LocalDate createdTo) {

    public BookingFilterRequest(String keyword, BookingFeeStatus bookingFeeStatus,
            BookingStatus bookingStatus, PaymentMethod paymentMethod) {
        this(keyword, bookingFeeStatus, bookingStatus, paymentMethod, null, null, null, null);
    }
}
