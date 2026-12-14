package com.anush.hamrospace.booking.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.dto.response.BookingSummaryResponse;
import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.common.mapper.MapStructMapperHelper;

@Mapper(componentModel = "spring", uses = { MapStructMapperHelper.class },
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface BookingMapper {

    @Mapping(target = "monthlyRent", ignore = true)
    @Mapping(target = "pricingType", ignore = true)
    @Mapping(target = "totalPrice", ignore = true)
    @Mapping(target = "bookingFeeAmount", ignore = true)
    @Mapping(target = "platformFeeAmount", ignore = true)
    @Mapping(target = "ownerCreditAmount", ignore = true)
    @Mapping(target = "amountDueAtCheckIn", ignore = true)
    @Mapping(target = "numberOfGuests", ignore = true)
    @Mapping(target = "numberOfNights", ignore = true)
    @Mapping(target = "houseRulesAccepted", ignore = true)
    @Mapping(target = "acceptedAt", ignore = true)
    @Mapping(target = "paymentDueAt", ignore = true)
    @Mapping(target = "bookingFeeStatus", ignore = true)
    @Mapping(target = "bookingFeePaidAt", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "paymentMethod", ignore = true)
    @Mapping(target = "checkedInAt", ignore = true)
    @Mapping(target = "cancelledAt", ignore = true)
    @Mapping(target = "refundAmount", ignore = true)
    @Mapping(target = "hostPayoutAmount", ignore = true)
    @Mapping(target = "guestRefundStatus", ignore = true)
    @Mapping(target = "hostPayoutStatus", ignore = true)
    @Mapping(target = "settlementRule", ignore = true)
    @Mapping(target = "guestRefundReference", ignore = true)
    @Mapping(target = "hostPayoutReference", ignore = true)
    @Mapping(target = "settlementNote", ignore = true)
    @Mapping(target = "guestRefundedAt", ignore = true)
    @Mapping(target = "hostPaidAt", ignore = true)
    @Mapping(target = "offeredPrice", ignore = true)
    @Mapping(target = "counterPrice", ignore = true)
    @Mapping(target = "cancellationReason", ignore = true)
    @Mapping(target = "securityDepositAmount", ignore = true)
    @Mapping(target = "listingTitleSnapshot", ignore = true)
    @Mapping(target = "listingAddressSnapshot", ignore = true)
    @Mapping(target = "listingLatitudeSnapshot", ignore = true)
    @Mapping(target = "listingLongitudeSnapshot", ignore = true)
    @Mapping(target = "ownerNameSnapshot", ignore = true)
    @Mapping(target = "ownerPhoneSnapshot", ignore = true)
    @Mapping(target = "ownerWhatsappSnapshot", ignore = true)
    @Mapping(target = "listing", ignore = true)
    @Mapping(target = "guest", ignore = true)
    Booking toEntity(BookingCreateRequest request);

    @Mapping(target = "listingId", source = "listing.id")
    @Mapping(target = "listingTitle", expression = "java(booking.getListingTitleSnapshot() != null ? booking.getListingTitleSnapshot() : (booking.getListing() != null ? booking.getListing().getTitle() : null))")
    @Mapping(target = "listingSlug", source = "listing.slug")
    @Mapping(target = "listingNegotiable", expression = "java(booking.getListing() != null && booking.getListing().isNegotiable())")
    BookingSummaryResponse toSummaryResponse(Booking booking);

    @Mapping(target = "listingId", source = "listing.id")
    @Mapping(target = "listingTitle", expression = "java(booking.getListingTitleSnapshot() != null ? booking.getListingTitleSnapshot() : (booking.getListing() != null ? booking.getListing().getTitle() : null))")
    @Mapping(target = "listingAddress", expression = "java(isContactRevealed(booking) ? (booking.getListingAddressSnapshot() != null ? booking.getListingAddressSnapshot() : (booking.getListing() != null ? booking.getListing().getAddress() : null)) : null)")
    @Mapping(target = "listingLatitude", expression = "java(isContactRevealed(booking) ? (booking.getListingLatitudeSnapshot() != null ? booking.getListingLatitudeSnapshot() : (booking.getListing() != null ? booking.getListing().getLatitude() : null)) : null)")
    @Mapping(target = "listingLongitude", expression = "java(isContactRevealed(booking) ? (booking.getListingLongitudeSnapshot() != null ? booking.getListingLongitudeSnapshot() : (booking.getListing() != null ? booking.getListing().getLongitude() : null)) : null)")
    @Mapping(target = "ownerName", expression = "java(isContactRevealed(booking) ? (booking.getOwnerNameSnapshot() != null ? booking.getOwnerNameSnapshot() : (booking.getListing() != null ? booking.getListing().getName() : null)) : null)")
    @Mapping(target = "ownerPhone", expression = "java(isContactRevealed(booking) ? (booking.getOwnerPhoneSnapshot() != null ? booking.getOwnerPhoneSnapshot() : (booking.getListing() != null ? booking.getListing().getPhoneNumber() : null)) : null)")
    @Mapping(target = "ownerWhatsapp", expression = "java(isContactRevealed(booking) ? (booking.getOwnerWhatsappSnapshot() != null ? booking.getOwnerWhatsappSnapshot() : (booking.getListing() != null ? (booking.getListing().getWhatsappNumber() != null && !booking.getListing().getWhatsappNumber().isBlank() ? booking.getListing().getWhatsappNumber() : booking.getListing().getPhoneNumber()) : null)) : null)")
    @Mapping(target = "guestId", source = "guest.id")
    @Mapping(target = "guestName", source = "guest.profile.fullName")
    @Mapping(target = "guestEmail", expression = "java(isContactRevealed(booking) && booking.getGuest() != null ? booking.getGuest().getEmail() : null)")
    @Mapping(target = "guestPhone", expression = "java(isContactRevealed(booking) && booking.getGuest() != null && booking.getGuest().getProfile() != null ? booking.getGuest().getProfile().getPhoneNumber() : null)")
    @Mapping(target = "guestWhatsapp", expression = "java(isContactRevealed(booking) && booking.getGuest() != null && booking.getGuest().getProfile() != null ? (booking.getGuest().getProfile().getWhatsappNumber() != null && !booking.getGuest().getProfile().getWhatsappNumber().isBlank() ? booking.getGuest().getProfile().getWhatsappNumber() : booking.getGuest().getProfile().getPhoneNumber()) : null)")
    @Mapping(target = "listingNegotiable", expression = "java(booking.getListing() != null && booking.getListing().isNegotiable())")
    @Mapping(target = "canReview", ignore = true)
    @Mapping(target = "reviewId", ignore = true)
    BookingDetailedResponse toDetailedResponse(Booking booking);

    default boolean isContactRevealed(Booking booking) {
        if (booking == null || booking.getStatus() == null || booking.getBookingFeeStatus() == null) {
            return false;
        }
        boolean feeOk = booking.getBookingFeeStatus() == BookingFeeStatus.PAID
                || booking.getBookingFeeStatus() == BookingFeeStatus.NOT_REQUIRED;
        boolean statusOk = booking.getStatus() == BookingStatus.CONFIRMED
                || booking.getStatus() == BookingStatus.PAID
                || booking.getStatus() == BookingStatus.CHECKED_IN
                || booking.getStatus() == BookingStatus.COMPLETED;
        return feeOk && statusOk;
    }
}
