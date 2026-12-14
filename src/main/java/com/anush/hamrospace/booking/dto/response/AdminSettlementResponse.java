package com.anush.hamrospace.booking.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.enums.SettlementStatus;
import com.anush.hamrospace.common.enums.PaymentMethod;

public record AdminSettlementResponse(
        UUID bookingId,
        UUID listingId,
        String listingTitle,
        UUID guestId,
        String guestName,
        String guestPhone,
        String guestEmail,
        UUID hostId,
        String hostName,
        String hostPhone,
        String hostPayoutKhaltiNumber,
        String hostPayoutAccountDetails,
        BookingStatus bookingStatus,
        BookingFeeStatus bookingFeeStatus,
        PaymentMethod paymentMethod,
        BigDecimal paidAmount,
        BigDecimal guestRefundAmount,
        BigDecimal hostPayoutAmount,
        SettlementStatus guestRefundStatus,
        SettlementStatus hostPayoutStatus,
        String settlementRule,
        String guestRefundReference,
        String hostPayoutReference,
        String settlementNote,
        Instant guestRefundedAt,
        Instant hostPaidAt,
        Instant moveInDate,
        Instant createdAt
) {}
