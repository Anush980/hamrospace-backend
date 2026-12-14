package com.anush.hamrospace.booking.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.enums.SettlementStatus;
import com.anush.hamrospace.common.enums.PaymentMethod;
import com.anush.hamrospace.listing.enums.PricingType;

/**
 * Exact listing address and owner contact are only populated after the booking
 * fee has been paid. Before payment they are null on purpose.
 */
public record BookingDetailedResponse(
    UUID id,
    UUID listingId,
    String listingTitle,
    String listingAddress,
    Double listingLatitude,
    Double listingLongitude,
    String ownerName,
    String ownerPhone,
    String ownerWhatsapp,

    PricingType pricingType,
    BigDecimal totalPrice,
    BigDecimal monthlyRent,
    BigDecimal bookingFeeAmount,
    BigDecimal platformFeeAmount,
    BigDecimal ownerCreditAmount,
    BigDecimal amountDueAtCheckIn,
    BigDecimal securityDepositAmount,

    UUID guestId,
    String guestName,
    String guestEmail,
    String guestPhone,
    String guestWhatsapp,
    Integer numberOfGuests,
    Integer numberOfNights,
    Instant moveInDate,

    BookingStatus status,
    BookingFeeStatus bookingFeeStatus,
    Instant bookingFeePaidAt,
    PaymentMethod paymentMethod,

    boolean houseRulesAccepted,
    Instant acceptedAt,
    Instant paymentDueAt,
    BigDecimal refundAmount,
    BigDecimal hostPayoutAmount,
    SettlementStatus guestRefundStatus,
    SettlementStatus hostPayoutStatus,
    String settlementRule,
    String guestRefundReference,
    String hostPayoutReference,
    String settlementNote,
    Instant guestRefundedAt,
    Instant hostPaidAt,
    BigDecimal offeredPrice,
    BigDecimal counterPrice,
    boolean listingNegotiable,
    String cancellationReason,
    Instant cancelledAt,

    Instant checkedInAt,
    String notes,
    boolean canReview,
    UUID reviewId,

    Instant createdAt,
    Instant updatedAt
) {

    public BookingDetailedResponse(
            UUID id, UUID listingId, String listingTitle, String listingAddress,
            BigDecimal monthlyRent, BigDecimal bookingFeeAmount,
            UUID guestId, String guestName, String guestEmail, Integer numberOfGuests, Instant moveInDate,
            BookingStatus status, BookingFeeStatus bookingFeeStatus, PaymentMethod paymentMethod,
            BigDecimal refundAmount, String cancellationReason, Instant cancelledAt,
            Instant checkedInAt, String notes, Instant createdAt, Instant updatedAt) {
        this(id, listingId, listingTitle, listingAddress, null, null, null, null, null, null, null, monthlyRent, bookingFeeAmount,
                null, null, null, null, guestId, guestName, guestEmail, null, null, numberOfGuests, null, moveInDate,
                status, bookingFeeStatus, null, paymentMethod, false, null, null, refundAmount, BigDecimal.ZERO,
                SettlementStatus.NONE, SettlementStatus.NONE, null, null, null, null, null, null, null, null, false, cancellationReason,
                cancelledAt, checkedInAt, notes, false, null, createdAt, updatedAt);
    }

    public BookingDetailedResponse withReviewInfo(boolean canReview, UUID reviewId) {
        return new BookingDetailedResponse(
                id, listingId, listingTitle, listingAddress, listingLatitude, listingLongitude, ownerName, ownerPhone,
                ownerWhatsapp, pricingType, totalPrice, monthlyRent, bookingFeeAmount, platformFeeAmount,
                ownerCreditAmount, amountDueAtCheckIn, securityDepositAmount, guestId, guestName, guestEmail, guestPhone, guestWhatsapp,
                numberOfGuests, numberOfNights, moveInDate,
                status, bookingFeeStatus, bookingFeePaidAt, paymentMethod, houseRulesAccepted, acceptedAt,
                paymentDueAt, refundAmount, hostPayoutAmount, guestRefundStatus, hostPayoutStatus, settlementRule,
                guestRefundReference, hostPayoutReference, settlementNote, guestRefundedAt, hostPaidAt,
                offeredPrice, counterPrice, listingNegotiable, cancellationReason, cancelledAt, checkedInAt, notes, canReview, reviewId,
                createdAt, updatedAt);
    }
}
