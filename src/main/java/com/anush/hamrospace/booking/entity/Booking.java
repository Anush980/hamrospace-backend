package com.anush.hamrospace.booking.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.enums.SettlementStatus;
import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.common.enums.PaymentMethod;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.user.entity.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "bookings")
public class Booking extends BaseEntity {
    
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "guest_id", nullable = false)
    private User guest;

    @Column(nullable = false)
    private Integer numberOfGuests=1;

    @Column(name = "move_in_date", nullable = false)
    private Instant moveInDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_type", nullable = false)
    private PricingType pricingType = PricingType.PER_MONTH;

    @Column(name = "monthly_rent", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyRent; // snapshot of nightly/monthly price at booking time

    @Column(name = "total_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPrice;

    @Column(name = "booking_fee_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal bookingFeeAmount;

    @Column(name = "platform_fee_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal platformFeeAmount;

    @Column(name = "owner_credit_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal ownerCreditAmount;

    @Column(name = "amount_due_at_check_in", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountDueAtCheckIn;

    @Column(name = "number_of_nights", nullable = false)
    private Integer numberOfNights = 1;

    @Column(name = "house_rules_accepted", nullable = false)
    private boolean houseRulesAccepted = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "booking_fee_status", nullable = false)
    private BookingFeeStatus bookingFeeStatus = BookingFeeStatus.PENDING;

    @Column(name = "booking_fee_paid_at")
    private Instant bookingFeePaidAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BookingStatus status = BookingStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentMethod paymentMethod= PaymentMethod.OTHER;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "payment_due_at")
    private Instant paymentDueAt;

    @Column(name = "checked_in_at")
    private Instant checkedInAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount = BigDecimal.ZERO;

    @Column(name = "host_payout_amount", precision = 12, scale = 2)
    private BigDecimal hostPayoutAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "guest_refund_status", length = 30)
    private SettlementStatus guestRefundStatus = SettlementStatus.NONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "host_payout_status", length = 30)
    private SettlementStatus hostPayoutStatus = SettlementStatus.NONE;

    @Column(name = "settlement_rule", length = 50)
    private String settlementRule;

    @Column(name = "guest_refund_reference", length = 120)
    private String guestRefundReference;

    @Column(name = "host_payout_reference", length = 120)
    private String hostPayoutReference;

    @Column(name = "settlement_note", length = 500)
    private String settlementNote;

    @Column(name = "guest_refunded_at")
    private Instant guestRefundedAt;

    @Column(name = "host_paid_at")
    private Instant hostPaidAt;

    @Column(name = "offered_price", precision = 12, scale = 2)
    private BigDecimal offeredPrice;

    @Column(name = "counter_price", precision = 12, scale = 2)
    private BigDecimal counterPrice;

    @Column(name = "security_deposit_amount", precision = 12, scale = 2)
    private BigDecimal securityDepositAmount;

    @Column(name = "listing_title_snapshot")
    private String listingTitleSnapshot;

    @Column(name = "listing_address_snapshot")
    private String listingAddressSnapshot;

    @Column(name = "listing_latitude_snapshot")
    private Double listingLatitudeSnapshot;

    @Column(name = "listing_longitude_snapshot")
    private Double listingLongitudeSnapshot;

    @Column(name = "owner_name_snapshot")
    private String ownerNameSnapshot;

    @Column(name = "owner_phone_snapshot")
    private String ownerPhoneSnapshot;

    @Column(name = "owner_whatsapp_snapshot")
    private String ownerWhatsappSnapshot;

    @Column(length = 500)
    private String cancellationReason;

    @Column(columnDefinition = "TEXT")
    private String notes;
}
