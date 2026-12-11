package com.anush.hamrospace.booking.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.dto.response.BookingSummaryResponse;
import com.anush.hamrospace.booking.entity.Booking;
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
    Booking toEntity(BookingCreateRequest request);

    @Mapping(target = "listingId", source = "listing.id")
    @Mapping(target = "listingTitle", source = "listing.title")
    @Mapping(target = "listingSlug", source = "listing.slug")
    BookingSummaryResponse toSummaryResponse(Booking booking);

    @Mapping(target = "listingId", source = "listing.id")
    @Mapping(target = "listingTitle", source = "listing.title")
    @Mapping(target = "listingAddress", expression = "java(booking.getBookingFeeStatus() == com.anush.hamrospace.booking.enums.BookingFeeStatus.PAID && booking.getListing() != null ? booking.getListing().getAddress() : null)")
    @Mapping(target = "listingLatitude", expression = "java(booking.getBookingFeeStatus() == com.anush.hamrospace.booking.enums.BookingFeeStatus.PAID && booking.getListing() != null ? booking.getListing().getLatitude() : null)")
    @Mapping(target = "listingLongitude", expression = "java(booking.getBookingFeeStatus() == com.anush.hamrospace.booking.enums.BookingFeeStatus.PAID && booking.getListing() != null ? booking.getListing().getLongitude() : null)")
    @Mapping(target = "ownerName", expression = "java(booking.getBookingFeeStatus() == com.anush.hamrospace.booking.enums.BookingFeeStatus.PAID && booking.getListing() != null && booking.getListing().getHost() != null && booking.getListing().getHost().getProfile() != null ? booking.getListing().getHost().getProfile().getFullName() : null)")
    @Mapping(target = "ownerPhone", expression = "java(booking.getBookingFeeStatus() == com.anush.hamrospace.booking.enums.BookingFeeStatus.PAID && booking.getListing() != null && booking.getListing().getHost() != null && booking.getListing().getHost().getProfile() != null ? booking.getListing().getHost().getProfile().getPhoneNumber() : null)")
    @Mapping(target = "guestId", source = "guest.id")
    @Mapping(target = "guestName", source = "guest.profile.fullName")
    @Mapping(target = "guestEmail", expression = "java(booking.getBookingFeeStatus() == com.anush.hamrospace.booking.enums.BookingFeeStatus.PAID && booking.getGuest() != null ? booking.getGuest().getEmail() : null)")
    @Mapping(target = "guestPhone", expression = "java(booking.getBookingFeeStatus() == com.anush.hamrospace.booking.enums.BookingFeeStatus.PAID && booking.getGuest() != null && booking.getGuest().getProfile() != null ? booking.getGuest().getProfile().getPhoneNumber() : null)")
    @Mapping(target = "canReview", ignore = true)
    @Mapping(target = "reviewId", ignore = true)
    BookingDetailedResponse toDetailedResponse(Booking booking);
}
