package com.anush.hamrospace.booking.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.booking.dto.request.BookingCancelRequest;
import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.request.BookingFilterRequest;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.dto.response.BookingSummaryResponse;
import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.mapper.BookingMapper;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.booking.service.BookingService;
import com.anush.hamrospace.booking.specification.BookingSpecification;
import com.anush.hamrospace.booking.util.BookingFeeBreakdown;
import com.anush.hamrospace.booking.util.BookingFeeCalculator;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.config.booking.BookingProperties;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.event.BookingNotificationEvent;
import com.anush.hamrospace.review.entity.Review;
import com.anush.hamrospace.review.repository.ReviewRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {

    private static final BigDecimal EARLY_CANCEL_REFUND_PERCENTAGE = new BigDecimal("80");

    private static final List<BookingStatus> DIRECT_ACTIVE_STATUSES = List.of(
            BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.PAID, BookingStatus.CHECKED_IN);

    private static final List<BookingStatus> SECURED_STATUSES = List.of(
            BookingStatus.ACCEPTED, BookingStatus.PAID, BookingStatus.CHECKED_IN);

    private static final List<BookingStatus> HOST_REQUEST_STATUSES = List.of(
            BookingStatus.REQUESTED, BookingStatus.ACCEPTED);

    private static final List<BookingStatus> CANCELLABLE_STATUSES = List.of(
            BookingStatus.REQUESTED, BookingStatus.PENDING, BookingStatus.ACCEPTED,
            BookingStatus.CONFIRMED, BookingStatus.PAID);

    private static final List<BookingStatus> NO_SHOW_STATUSES = List.of(
            BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.ACCEPTED, BookingStatus.PAID);

    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final BookingMapper bookingMapper;
    private final ListingRepository listingRepository;
    private final BookingProperties bookingProperties;
    private final BookingFeeCalculator feeCalculator;
    private final ReviewRepository reviewRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public BookingDetailedResponse createBooking(BookingCreateRequest request) {
        expireOverdueAcceptedBookings();

        UUID guestId = SecurityUtil.getCurrentUserId();
        User guest = userRepository.findById(guestId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(request.listingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (listing.getHost() != null && guestId.equals(listing.getHost().getId())) {
            throw new BadRequestException("You can't book your own listing");
        }

        PricingType pricingType = supportedPricingType(listing);
        validateListingAvailable(listing, pricingType, request.moveInDate());

        int maxGuests = listing.getMaxGuests() != null ? listing.getMaxGuests() : 1;
        int numberOfGuests = request.numberOfGuests() != null ? request.numberOfGuests() : 1;
        if (numberOfGuests > maxGuests) {
            throw new ConflictException("Number of guests exceeds the maximum allowed for this listing");
        }

        int numberOfNights = pricingType == PricingType.PER_NIGHT && request.numberOfNights() != null
                ? request.numberOfNights()
                : 1;

        boolean hasHouseRules = listing.getHouseRules() != null && listing.getHouseRules().stream()
                .anyMatch(rule -> rule != null && !rule.isBlank());

        if (hasHouseRules && !Boolean.TRUE.equals(request.houseRulesAccepted())) {
            throw new BadRequestException("House rules must be accepted before requesting this booking");
        }

        if (pricingType == PricingType.PER_NIGHT) {
            if (bookingRepository.existsByListingIdAndMoveInDateAndStatusIn(
                    listing.getId(), request.moveInDate(), DIRECT_ACTIVE_STATUSES)) {
                throw new ConflictException("Listing is already booked for the selected date");
            }
        } else if (bookingRepository.existsByListingIdAndStatusIn(listing.getId(), SECURED_STATUSES)) {
            throw new ConflictException("Listing is already reserved");
        }

        BookingFeeBreakdown breakdown = feeCalculator.calculate(pricingType, listing.getRent(), numberOfNights);

        Booking booking = bookingMapper.toEntity(request);
        booking.setGuest(guest);
        booking.setListing(listing);
        booking.setPricingType(pricingType);
        booking.setNumberOfGuests(numberOfGuests);
        booking.setNumberOfNights(numberOfNights);
        booking.setHouseRulesAccepted(Boolean.TRUE.equals(request.houseRulesAccepted()));
        booking.setMonthlyRent(listing.getRent());
        booking.setTotalPrice(breakdown.totalPrice());
        booking.setBookingFeeAmount(breakdown.bookingFeeAmount());
        booking.setPlatformFeeAmount(breakdown.platformFeeAmount());
        booking.setOwnerCreditAmount(breakdown.ownerCreditAmount());
        booking.setAmountDueAtCheckIn(breakdown.amountDueAtCheckIn());
        booking.setStatus(pricingType == PricingType.PER_MONTH
                ? BookingStatus.REQUESTED
                : BookingStatus.PENDING);

        Booking savedBooking = bookingRepository.save(booking);
        publishBookingNotification(savedBooking, NotificationType.BOOKING_REQUESTED,
                "New booking request",
                "You have a new booking request for " + safeListingTitle(savedBooking) + ".");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse cancelBooking(UUID bookingId, BookingCancelRequest request) {
        UUID guestId = SecurityUtil.getCurrentUserId();
        Booking booking = bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(bookingId, guestId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (!CANCELLABLE_STATUSES.contains(booking.getStatus())) {
            throw new ConflictException("Booking cannot be cancelled in its current status");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        booking.setCancellationReason(request.cancellationReason());

        if (booking.getBookingFeeStatus() == BookingFeeStatus.PAID) {
            if (qualifiesForEarlyRefund(booking)) {
                booking.setRefundAmount(booking.getBookingFeeAmount()
                        .multiply(EARLY_CANCEL_REFUND_PERCENTAGE)
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
                booking.setBookingFeeStatus(BookingFeeStatus.REFUNDED);
            } else {
                booking.setRefundAmount(BigDecimal.ZERO);
                booking.setBookingFeeStatus(BookingFeeStatus.FORFEITED);
            }
        } else {
            booking.setRefundAmount(BigDecimal.ZERO);
        }

        Booking savedBooking = bookingRepository.save(booking);
        publishBookingNotification(savedBooking, NotificationType.BOOKING_CANCELLED,
                "Booking cancelled",
                "A booking for " + safeListingTitle(savedBooking) + " was cancelled.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse acceptBooking(UUID bookingId) {
        expireOverdueAcceptedBookings();

        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        PricingType pricingType = supportedPricingType(booking.getListing());
        if (pricingType != PricingType.PER_MONTH) {
            throw new ConflictException("Only monthly rental requests can be accepted");
        }
        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new ConflictException("Only requested bookings can be accepted");
        }
        if (bookingRepository.existsByListingIdAndStatusIn(booking.getListing().getId(), SECURED_STATUSES)) {
            throw new ConflictException("Listing is already reserved by another booking");
        }

        Instant now = Instant.now();
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setAcceptedAt(now);
        booking.setPaymentDueAt(now.plus(bookingProperties.getPaymentWindowHours(), ChronoUnit.HOURS));

        Booking savedBooking = bookingRepository.save(booking);
        publishBookingNotification(savedBooking, NotificationType.BOOKING_ACCEPTED,
                "Booking request accepted",
                "Your booking request for " + safeListingTitle(savedBooking) + " was accepted. Please complete payment.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse rejectBooking(UUID bookingId, BookingCancelRequest request) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (booking.getStatus() != BookingStatus.REQUESTED && booking.getStatus() != BookingStatus.ACCEPTED) {
            throw new ConflictException("Only pending requests can be rejected");
        }
        if (booking.getBookingFeeStatus() == BookingFeeStatus.PAID) {
            throw new ConflictException("A paid booking cannot be rejected. Cancel it instead");
        }

        booking.setStatus(BookingStatus.REJECTED);
        booking.setCancelledAt(Instant.now());
        booking.setCancellationReason(request.cancellationReason());

        Booking savedBooking = bookingRepository.save(booking);
        publishBookingNotification(savedBooking, NotificationType.BOOKING_REJECTED,
                "Booking request rejected",
                "Your booking request for " + safeListingTitle(savedBooking) + " was rejected.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse confirmBooking(UUID bookingId) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Only pending bookings can be confirmed");
        }

        booking.setStatus(BookingStatus.CONFIRMED);
        Booking savedBooking = bookingRepository.save(booking);
        publishBookingNotification(savedBooking, NotificationType.BOOKING_CONFIRMED,
                "Booking confirmed",
                "Your booking for " + safeListingTitle(savedBooking) + " has been confirmed.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse confirmCheckIn(UUID bookingId) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (booking.getStatus() != BookingStatus.CONFIRMED && booking.getStatus() != BookingStatus.PAID) {
            throw new ConflictException("Only paid or confirmed bookings can be checked in");
        }

        booking.setStatus(BookingStatus.CHECKED_IN);
        booking.setCheckedInAt(Instant.now());
        Booking savedBooking = bookingRepository.save(booking);
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse markNoShow(UUID bookingId) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (!NO_SHOW_STATUSES.contains(booking.getStatus())) {
            throw new ConflictException("Booking cannot be marked as no-show in its current status");
        }

        booking.setStatus(BookingStatus.NO_SHOW);
        Booking savedBooking = bookingRepository.save(booking);
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse completeBooking(UUID bookingId) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (booking.getStatus() != BookingStatus.CHECKED_IN) {
            throw new ConflictException("Only checked-in bookings can be completed");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        Booking savedBooking = bookingRepository.save(booking);
        return withReviewInfo(bookingMapper.toDetailedResponse(savedBooking), savedBooking);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingSummaryResponse> getMyBookings(BookingFilterRequest filterRequest,
            PaginationRequest paginationRequest) {
        UUID guestId = SecurityUtil.getCurrentUserId();
        Pageable pageable = PaginationUtil.of(paginationRequest);

        Specification<Booking> spec = BookingSpecification.buildSpecification(guestId, filterRequest);
        Page<Booking> bookingPage = bookingRepository.findAll(spec, pageable);
        Page<BookingSummaryResponse> responsePage = bookingPage.map(bookingMapper::toSummaryResponse);
        return PageResponse.from(responsePage);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingSummaryResponse> getHostRequests(PaginationRequest paginationRequest) {
        UUID hostId = SecurityUtil.getCurrentUserId();
        Pageable pageable = PaginationUtil.of(paginationRequest);
        Page<Booking> bookingPage = bookingRepository.findByListingHostIdAndDeletedAtIsNullAndStatusIn(
                hostId, HOST_REQUEST_STATUSES, pageable);
        return PageResponse.from(bookingPage.map(bookingMapper::toSummaryResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailedResponse getBookingById(UUID bookingId) {
        UUID currentUserId = SecurityUtil.getCurrentUserId();
        Booking booking = bookingRepository.findById(bookingId)
                .or(() -> bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(bookingId, currentUserId))
                .or(() -> bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(bookingId, currentUserId))
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (!isGuest(booking, currentUserId) && !isHost(booking, currentUserId)) {
            throw new AccessDeniedException("You do not have access to this booking");
        }

        return withReviewInfo(bookingMapper.toDetailedResponse(booking), booking);
    }

    @Override
    public void markBookingFeePaid(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (booking.getBookingFeeStatus() != BookingFeeStatus.PENDING) {
            throw new ConflictException("Booking fee has already been processed");
        }

        booking.setBookingFeeStatus(BookingFeeStatus.PAID);
        booking.setBookingFeePaidAt(Instant.now());
        bookingRepository.save(booking);
    }

    private void expireOverdueAcceptedBookings() {
        List<Booking> overdue = bookingRepository.findByStatusAndPaymentDueAtBefore(
                BookingStatus.ACCEPTED, Instant.now());
        for (Booking booking : overdue) {
            booking.setStatus(BookingStatus.EXPIRED);
            bookingRepository.save(booking);
        }
    }

    private boolean qualifiesForEarlyRefund(Booking booking) {
        if (booking.getBookingFeePaidAt() == null || booking.getMoveInDate() == null) {
            return false;
        }
        Instant now = Instant.now();
        boolean paidWithin24Hours = !booking.getBookingFeePaidAt().plus(24, ChronoUnit.HOURS).isBefore(now);
        boolean checkInMoreThan48HoursAway = booking.getMoveInDate().isAfter(now.plus(48, ChronoUnit.HOURS));
        return paidWithin24Hours && checkInMoreThan48HoursAway;
    }

    private PricingType supportedPricingType(Listing listing) {
        PricingType pricingType = listing.getPricingType() == null ? PricingType.PER_MONTH : listing.getPricingType();
        if (pricingType != PricingType.PER_MONTH && pricingType != PricingType.PER_NIGHT) {
            throw new BadRequestException("Only PER_MONTH and PER_NIGHT listings are supported");
        }
        return pricingType;
    }

    private void validateListingAvailable(Listing listing, PricingType pricingType, Instant moveInDate) {
        if (!listing.isActive() || !listing.isAvailable() || listing.getStatus() != ListingStatus.ACTIVE) {
            throw new ConflictException("Listing is not available for booking");
        }
        if (listing.getAvailableFrom() != null && moveInDate.isBefore(listing.getAvailableFrom())) {
            throw new ConflictException("Move-in date is before the listing's available date");
        }
        if (pricingType == PricingType.PER_MONTH) {
            BigDecimal minRent = bookingProperties.getMonthlyMinRent() != null
                    ? bookingProperties.getMonthlyMinRent()
                    : new BigDecimal("1000");
            if (listing.getRent() == null || listing.getRent().compareTo(minRent) < 0) {
                throw new BadRequestException("Monthly rent must be at least NPR " + minRent.toPlainString());
            }
        }
    }

    private Booking findBookingForHost(UUID bookingId, UUID hostId) {
        Booking booking = bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(bookingId, hostId)
                .or(() -> bookingRepository.findById(bookingId))
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (!isHost(booking, hostId)) {
            throw new AccessDeniedException("Only the listing host can perform this action");
        }
        return booking;
    }

    private BookingDetailedResponse withReviewInfo(BookingDetailedResponse response, Booking booking) {
        if (booking.getStatus() != BookingStatus.COMPLETED
                || booking.getBookingFeeStatus() != BookingFeeStatus.PAID) {
            return response;
        }
        UUID reviewId = reviewRepository.findByBookingIdAndDeletedAtIsNull(booking.getId())
                .map(Review::getId)
                .orElse(null);
        boolean canReview = reviewId == null;
        return response.withReviewInfo(canReview, reviewId);
    }

    private boolean isGuest(Booking booking, UUID userId) {
        return booking.getGuest() != null && userId.equals(booking.getGuest().getId());
    }

    private boolean isHost(Booking booking, UUID userId) {
        return booking.getListing() != null
                && booking.getListing().getHost() != null
                && userId.equals(booking.getListing().getHost().getId());
    }

    private void publishBookingNotification(Booking booking, NotificationType type, String title, String message) {
        UUID recipientId = resolveNotificationRecipientId(booking, type);
        if (recipientId == null) {
            return;
        }
        eventPublisher.publishEvent(new BookingNotificationEvent(recipientId, type, title, message, booking.getId()));
    }

    private UUID resolveNotificationRecipientId(Booking booking, NotificationType type) {
        return switch (type) {
            case BOOKING_REQUESTED, BOOKING_CANCELLED ->
                booking.getListing() != null && booking.getListing().getHost() != null
                        ? booking.getListing().getHost().getId()
                        : null;
            default -> booking.getGuest() != null ? booking.getGuest().getId() : null;
        };
    }

    private String safeListingTitle(Booking booking) {
        if (booking.getListing() == null || booking.getListing().getTitle() == null
                || booking.getListing().getTitle().isBlank()) {
            return "your listing";
        }
        return booking.getListing().getTitle();
    }
}
