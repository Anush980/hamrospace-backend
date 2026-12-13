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
import com.anush.hamrospace.common.enums.PaymentMethod;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.BookingMode;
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
            BookingStatus.REQUESTED, BookingStatus.PENDING, BookingStatus.ACCEPTED,
            BookingStatus.PAID, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN,
            BookingStatus.COMPLETED, BookingStatus.REJECTED, BookingStatus.EXPIRED,
            BookingStatus.CANCELLED, BookingStatus.NO_SHOW);

    private static final List<BookingStatus> CANCELLABLE_STATUSES = List.of(
            BookingStatus.REQUESTED, BookingStatus.PENDING, BookingStatus.ACCEPTED,
            BookingStatus.CONFIRMED, BookingStatus.PAID);

    private static final List<BookingStatus> ACTIVE_GUEST_BOOKING_STATUSES = List.of(
            BookingStatus.REQUESTED, BookingStatus.PENDING, BookingStatus.ACCEPTED,
            BookingStatus.PAID, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN);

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
    private final com.anush.hamrospace.payment.service.PaymentService paymentService;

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

        if (bookingRepository.existsByListingIdAndGuestIdAndStatusInAndDeletedAtIsNull(
                listing.getId(), guestId, ACTIVE_GUEST_BOOKING_STATUSES)) {
            throw new ConflictException("You already have an active booking for this listing");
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

        BookingMode bookingMode = listing.getBookingMode() == null ? BookingMode.DIRECT : listing.getBookingMode();
        PaymentMethod paymentMethod = request.paymentMethod() == null ? PaymentMethod.CASH : request.paymentMethod();
        if (paymentMethod != PaymentMethod.CASH) {
            throw new BadRequestException("Online payment is currently disabled. Please select cash on door.");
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
        booking.setPaymentMethod(PaymentMethod.CASH);

        // Cash-on-door: no online booking fee is collected.
        booking.setBookingFeeAmount(BigDecimal.ZERO);
        booking.setPlatformFeeAmount(BigDecimal.ZERO);
        booking.setOwnerCreditAmount(BigDecimal.ZERO);
        booking.setAmountDueAtCheckIn(breakdown.totalPrice());
        booking.setBookingFeeStatus(BookingFeeStatus.NOT_REQUIRED);
        booking.setPaymentDueAt(null);
        if (listing.isNegotiable() && request.offeredPrice() != null
                && request.offeredPrice().compareTo(BigDecimal.ZERO) > 0) {
            booking.setOfferedPrice(request.offeredPrice());
        }

        if (bookingMode == BookingMode.DIRECT) {
            // Direct booking: host contact unlocked; guest calls host to confirm.
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setAcceptedAt(Instant.now());
        } else {
            // Request booking: host must approve.
            booking.setStatus(BookingStatus.REQUESTED);
        }

        Booking savedBooking = bookingRepository.save(booking);
        String guestName = savedBooking.getGuest() != null && savedBooking.getGuest().getProfile() != null
                && savedBooking.getGuest().getProfile().getFullName() != null
                ? savedBooking.getGuest().getProfile().getFullName()
                : "A guest";
        String listingTitle = safeListingTitle(savedBooking);
        if (bookingMode == BookingMode.DIRECT) {
            publishToHost(savedBooking, NotificationType.BOOKING_CONFIRMED,
                    "Direct inquiry for " + listingTitle,
                    guestName + " unlocked your contact for " + listingTitle + " and will call to confirm.");
            publishToGuest(savedBooking, NotificationType.BOOKING_CONFIRMED,
                    "Call host to confirm",
                    "Host contact details for " + listingTitle + " are unlocked. Call the host to confirm"
                            + (listing.isNegotiable() ? " or negotiate the price." : "."));
        } else {
            String offerNote = savedBooking.getOfferedPrice() != null
                    ? " Offered price: Rs. " + savedBooking.getOfferedPrice().stripTrailingZeros().toPlainString() + "."
                    : "";
            publishToHost(savedBooking, NotificationType.BOOKING_REQUESTED,
                    "New booking request",
                    guestName + " requested to book " + listingTitle + "." + offerNote + " Tap to review.");
            publishToGuest(savedBooking, NotificationType.BOOKING_REQUESTED,
                    "Booking request sent",
                    "Your request for " + listingTitle + " was sent to the host.");
        }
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
            RefundResult refund = calculateGuestCancellationRefund(booking);
            booking.setRefundAmount(refund.refundAmount());
            booking.setBookingFeeStatus(refund.status());
        } else {
            booking.setRefundAmount(BigDecimal.ZERO);
        }

        Booking savedBooking = bookingRepository.save(booking);
        publishToHost(savedBooking, NotificationType.BOOKING_CANCELLED,
                "Booking cancelled",
                "A booking for " + safeListingTitle(savedBooking) + " was cancelled.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse acceptBooking(UUID bookingId) {
        expireOverdueAcceptedBookings();

        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new ConflictException("Only requested bookings can be accepted");
        }
        if (bookingRepository.existsByListingIdAndStatusIn(booking.getListing().getId(), SECURED_STATUSES)) {
            throw new ConflictException("Listing is already reserved by another booking");
        }

        Instant now = Instant.now();
        booking.setAcceptedAt(now);
        if (booking.getOfferedPrice() != null) {
            booking.setMonthlyRent(booking.getOfferedPrice());
            BookingFeeBreakdown updated = feeCalculator.calculate(
                    booking.getPricingType() != null ? booking.getPricingType() : PricingType.PER_MONTH,
                    booking.getOfferedPrice(),
                    booking.getNumberOfNights() != null ? booking.getNumberOfNights() : 1);
            booking.setTotalPrice(updated.totalPrice());
        }

        // Cash-on-door / no-online-fee: confirm immediately (no Khalti payment window).
        if (booking.getPaymentMethod() == PaymentMethod.CASH
                || booking.getBookingFeeStatus() == BookingFeeStatus.NOT_REQUIRED) {
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setPaymentDueAt(null);
            booking.setBookingFeeStatus(BookingFeeStatus.NOT_REQUIRED);
            booking.setBookingFeeAmount(BigDecimal.ZERO);
            booking.setPlatformFeeAmount(BigDecimal.ZERO);
            booking.setOwnerCreditAmount(BigDecimal.ZERO);
            if (booking.getTotalPrice() != null) {
                booking.setAmountDueAtCheckIn(booking.getTotalPrice());
            }

            Booking savedBooking = bookingRepository.save(booking);
            publishToGuest(savedBooking, NotificationType.BOOKING_CONFIRMED,
                    "Booking request accepted",
                    "Your booking request for " + safeListingTitle(savedBooking) + " was accepted. Pay cash on door.");
            return bookingMapper.toDetailedResponse(savedBooking);
        }

        // Online-payment flow (kept for future use when Khalti is enabled).
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setPaymentDueAt(now.plus(bookingProperties.getPaymentWindowHours(), ChronoUnit.HOURS));

        Booking savedBooking = bookingRepository.save(booking);
        publishToGuest(savedBooking, NotificationType.BOOKING_ACCEPTED,
                "Booking request accepted",
                "Your booking request for " + safeListingTitle(savedBooking) + " was accepted. Please complete payment.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse counterOffer(UUID bookingId, BigDecimal counterPrice) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());
        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new ConflictException("Counter-offer is only allowed for pending requests");
        }
        if (counterPrice == null || counterPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Counter price must be greater than zero");
        }
        booking.setCounterPrice(counterPrice);
        Booking savedBooking = bookingRepository.save(booking);
        publishToGuest(savedBooking, NotificationType.BOOKING_REQUESTED,
                "Host sent a counter-offer",
                "Host offered Rs. " + counterPrice.stripTrailingZeros().toPlainString()
                        + " for " + safeListingTitle(savedBooking) + ". Open the booking to accept or decline.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse acceptCounterOffer(UUID bookingId) {
        UUID guestId = SecurityUtil.getCurrentUserId();
        Booking booking = bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(bookingId, guestId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new ConflictException("Only requested bookings can accept a counter-offer");
        }
        if (booking.getCounterPrice() == null) {
            throw new BadRequestException("No counter-offer available to accept");
        }
        if (bookingRepository.existsByListingIdAndStatusIn(booking.getListing().getId(), SECURED_STATUSES)) {
            throw new ConflictException("Listing is already reserved by another booking");
        }

        booking.setMonthlyRent(booking.getCounterPrice());
        BookingFeeBreakdown updated = feeCalculator.calculate(
                booking.getPricingType() != null ? booking.getPricingType() : PricingType.PER_MONTH,
                booking.getCounterPrice(),
                booking.getNumberOfNights() != null ? booking.getNumberOfNights() : 1);
        booking.setTotalPrice(updated.totalPrice());
        booking.setAmountDueAtCheckIn(updated.totalPrice());
        booking.setAcceptedAt(Instant.now());
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setPaymentDueAt(null);
        booking.setBookingFeeStatus(BookingFeeStatus.NOT_REQUIRED);
        booking.setBookingFeeAmount(BigDecimal.ZERO);
        booking.setPlatformFeeAmount(BigDecimal.ZERO);
        booking.setOwnerCreditAmount(BigDecimal.ZERO);

        Booking savedBooking = bookingRepository.save(booking);
        publishToHost(savedBooking, NotificationType.BOOKING_CONFIRMED,
                "Counter-offer accepted",
                "Guest accepted your offer of Rs. " + booking.getCounterPrice().stripTrailingZeros().toPlainString()
                        + " for " + safeListingTitle(savedBooking) + ".");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse rejectBooking(UUID bookingId, BookingCancelRequest request) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        boolean paid = booking.getBookingFeeStatus() == BookingFeeStatus.PAID;
        if (paid) {
            // Host-initiated cancel after payment: full refundable amount (minus platform fee) to guest.
            if (!CANCELLABLE_STATUSES.contains(booking.getStatus())) {
                throw new ConflictException("Booking cannot be cancelled in its current status");
            }
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancelledAt(Instant.now());
            booking.setCancellationReason(request.cancellationReason());
            RefundResult refund = calculateHostFullRefund(booking);
            booking.setRefundAmount(refund.refundAmount());
            booking.setBookingFeeStatus(refund.status());
            Booking savedBooking = bookingRepository.save(booking);
            String reason = savedBooking.getCancellationReason();
            String reasonSuffix = (reason != null && !reason.isBlank()) ? " Reason: " + reason.trim() : "";
            publishToGuest(savedBooking, NotificationType.BOOKING_CANCELLED,
                    "Booking cancelled by host",
                    "Your booking for " + safeListingTitle(savedBooking)
                            + " was cancelled by the host. A refund will be processed." + reasonSuffix);
            return bookingMapper.toDetailedResponse(savedBooking);
        }

        if (booking.getStatus() != BookingStatus.REQUESTED && booking.getStatus() != BookingStatus.ACCEPTED) {
            throw new ConflictException("Only pending requests can be rejected");
        }

        booking.setStatus(BookingStatus.REJECTED);
        booking.setCancelledAt(Instant.now());
        booking.setCancellationReason(request.cancellationReason());

        Booking savedBooking = bookingRepository.save(booking);
        String reason = savedBooking.getCancellationReason();
        String reasonSuffix = (reason != null && !reason.isBlank()) ? " Reason: " + reason.trim() : "";
        publishToGuest(savedBooking, NotificationType.BOOKING_REJECTED,
                "Booking request rejected",
                "Your booking request for " + safeListingTitle(savedBooking) + " was rejected." + reasonSuffix);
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
        publishToGuest(savedBooking, NotificationType.BOOKING_CONFIRMED,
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
        publishToGuest(savedBooking, NotificationType.BOOKING_CHECKED_IN,
                "Enjoy your stay!",
                "You are checked in for " + safeListingTitle(savedBooking) + ". Feel free to leave a review!");
        return withReviewInfo(bookingMapper.toDetailedResponse(savedBooking), savedBooking);
    }

    @Override
    public BookingDetailedResponse markNoShow(UUID bookingId) {
        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (!NO_SHOW_STATUSES.contains(booking.getStatus())) {
            throw new ConflictException("Booking cannot be marked as no-show in its current status");
        }
        if (booking.getMoveInDate() == null) {
            throw new ConflictException("Move-in date is required before marking no-show");
        }
        java.time.ZoneId zone = java.time.ZoneId.of("Asia/Kathmandu");
        java.time.LocalDate today = java.time.LocalDate.now(zone);
        java.time.LocalDate moveIn = booking.getMoveInDate().atZone(zone).toLocalDate();
        if (!moveIn.isBefore(today)) {
            throw new ConflictException("You can mark no-show only after the move-in date has passed");
        }

        booking.setStatus(BookingStatus.NO_SHOW);
        Booking savedBooking = bookingRepository.save(booking);
        publishToGuest(savedBooking, NotificationType.BOOKING_NO_SHOW,
                "Marked as no-show",
                "Your booking for " + safeListingTitle(savedBooking) + " was marked as no-show.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse adminRefundBooking(UUID bookingId, com.anush.hamrospace.booking.dto.request.BookingRefundRequest request) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (booking.getBookingFeeStatus() == BookingFeeStatus.REFUNDED) {
            throw new ConflictException("Booking fee is already refunded");
        }
        if (booking.getBookingFeeStatus() != BookingFeeStatus.PAID
                && booking.getBookingFeeStatus() != BookingFeeStatus.REFUND_PENDING
                && booking.getBookingFeeStatus() != BookingFeeStatus.FORFEITED) {
            throw new ConflictException("Only paid/refund-pending/forfeited booking fees can be refunded");
        }

        BigDecimal bookingFee = nvl(booking.getBookingFeeAmount());
        BigDecimal platformFee = nvl(booking.getPlatformFeeAmount());
        BigDecimal refundable = bookingFee.subtract(platformFee);
        if (refundable.compareTo(BigDecimal.ZERO) < 0) refundable = BigDecimal.ZERO;

        BigDecimal additionalDeduction = (request != null && request.additionalDeduction() != null)
                ? request.additionalDeduction() : BigDecimal.ZERO;
        if (additionalDeduction.compareTo(BigDecimal.ZERO) < 0) additionalDeduction = BigDecimal.ZERO;
        if (additionalDeduction.compareTo(refundable) > 0) {
            throw new ConflictException("Additional deduction cannot be greater than refundable amount");
        }

        BigDecimal finalRefund = refundable.subtract(additionalDeduction).setScale(2, RoundingMode.HALF_UP);
        if (finalRefund.compareTo(BigDecimal.ZERO) < 0) finalRefund = BigDecimal.ZERO;

        // Attempt gateway refund first (Khalti etc.). Throws on failure so DB rolls back.
        if (finalRefund.compareTo(BigDecimal.ZERO) > 0) {
            paymentService.refundBookingFeePayment(bookingId, finalRefund);
        }

        booking.setRefundAmount(finalRefund);
        booking.setBookingFeeStatus(finalRefund.compareTo(BigDecimal.ZERO) > 0 ? BookingFeeStatus.REFUNDED : BookingFeeStatus.FORFEITED);

        Booking savedBooking = bookingRepository.save(booking);
        publishToGuest(savedBooking, NotificationType.BOOKING_CANCELLED,
                "Booking refund processed",
                "A refund of Rs. " + savedBooking.getRefundAmount() + " for " + safeListingTitle(savedBooking)
                        + " has been processed (platform fee deducted). It can take 2-3 business days to reflect.");
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    @Transactional(readOnly = true)
    public com.anush.hamrospace.common.dto.response.PageResponse<BookingSummaryResponse> getRefundRequests(
            com.anush.hamrospace.common.pagination.PaginationRequest paginationRequest) {
        Pageable pageable = PaginationUtil.of(paginationRequest);
        var page = bookingRepository.findByDeletedAtIsNullAndBookingFeeStatus(
                BookingFeeStatus.REFUND_PENDING, pageable);
        return com.anush.hamrospace.common.dto.response.PageResponse.from(page.map(bookingMapper::toSummaryResponse));
    }

    @Override
    public BookingDetailedResponse completeBooking(UUID bookingId) {
        UUID currentUserId = SecurityUtil.getCurrentUserId();
        Booking booking = bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(bookingId, currentUserId)
                .or(() -> bookingRepository.findById(bookingId))
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        boolean hostAction = isHost(booking, currentUserId);
        boolean guestAction = isGuest(booking, currentUserId);
        if (!hostAction && !guestAction) {
            throw new AccessDeniedException("Only the guest or listing host can perform check-out");
        }

        if (booking.getStatus() != BookingStatus.CHECKED_IN) {
            throw new ConflictException("Only checked-in bookings can be checked out");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        Booking savedBooking = bookingRepository.save(booking);
        if (hostAction) {
            publishToGuest(savedBooking, NotificationType.BOOKING_COMPLETED,
                    "Checked out",
                    "Your stay at " + safeListingTitle(savedBooking) + " has been checked out.");
        } else {
            publishToHost(savedBooking, NotificationType.BOOKING_COMPLETED,
                    "Guest checked out",
                    "Your guest has checked out from " + safeListingTitle(savedBooking) + ".");
        }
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
        List<Booking> overdueBookings = bookingRepository.findByStatusAndPaymentDueAtBefore(
                BookingStatus.ACCEPTED, Instant.now());
        for (Booking booking : overdueBookings) {
            booking.setStatus(BookingStatus.EXPIRED);
            bookingRepository.save(booking);
        }
    }

    record RefundResult(BigDecimal refundAmount, BookingFeeStatus status) {}

    /**
     * Guest cancellation refund rules:
     * - Platform fee is always kept by the app.
     * - Same payment day (Asia/Kathmandu): refund full refundable portion (booking fee - platform fee).
     * - After payment day: 50/50 split of refundable portion between guest and host; app keeps platform fee.
     */
    static RefundResult calculateGuestCancellationRefund(Booking booking) {
        BigDecimal bookingFee = nvl(booking.getBookingFeeAmount());
        BigDecimal platformFee = nvl(booking.getPlatformFeeAmount());
        BigDecimal refundable = bookingFee.subtract(platformFee);
        if (refundable.compareTo(BigDecimal.ZERO) < 0) refundable = BigDecimal.ZERO;

        java.time.ZoneId zone = java.time.ZoneId.of("Asia/Kathmandu");
        boolean samePaymentDay = false;
        if (booking.getBookingFeePaidAt() != null) {
            java.time.LocalDate paidDate = booking.getBookingFeePaidAt().atZone(zone).toLocalDate();
            java.time.LocalDate today = java.time.LocalDate.now(zone);
            samePaymentDay = paidDate.equals(today);
        }

        BigDecimal refund = samePaymentDay
                ? refundable
                : refundable.multiply(new BigDecimal("0.50")).setScale(2, RoundingMode.HALF_UP);

        refund = refund.setScale(2, RoundingMode.HALF_UP);
        BookingFeeStatus status = refund.compareTo(BigDecimal.ZERO) > 0 ? BookingFeeStatus.REFUND_PENDING : BookingFeeStatus.FORFEITED;
        return new RefundResult(refund, status);
    }

    /**
     * Host-initiated cancel/refund: guest gets full refundable portion (booking fee - platform fee).
     * Platform fee is always kept by the app.
     */

    
    static RefundResult calculateHostFullRefund(Booking booking) {
        BigDecimal bookingFee = nvl(booking.getBookingFeeAmount());
        BigDecimal platformFee = nvl(booking.getPlatformFeeAmount());
        BigDecimal refundable = bookingFee.subtract(platformFee);
        if (refundable.compareTo(BigDecimal.ZERO) < 0) refundable = BigDecimal.ZERO;
        refundable = refundable.setScale(2, RoundingMode.HALF_UP);
        BookingFeeStatus status = refundable.compareTo(BigDecimal.ZERO) > 0 ? BookingFeeStatus.REFUND_PENDING : BookingFeeStatus.FORFEITED;
        return new RefundResult(refundable, status);
    }

    // nv1 method what it does is if a some price is null then it will be set default to zero else it will just be the price
    static BigDecimal nvl(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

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
        if ((booking.getStatus() != BookingStatus.CHECKED_IN
                && booking.getStatus() != BookingStatus.COMPLETED)
                || (booking.getBookingFeeStatus() != BookingFeeStatus.PAID
                        && booking.getBookingFeeStatus() != BookingFeeStatus.NOT_REQUIRED)) {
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

    private void publishToHost(Booking booking, NotificationType type, String title, String message) {
        UUID hostId = booking.getListing() != null && booking.getListing().getHost() != null
                ? booking.getListing().getHost().getId()
                : null;
        if (hostId == null) {
            return;
        }
        eventPublisher.publishEvent(new BookingNotificationEvent(hostId, type, title, message, booking.getId()));
    }

    private void publishToGuest(Booking booking, NotificationType type, String title, String message) {
        UUID guestId = booking.getGuest() != null ? booking.getGuest().getId() : null;
        if (guestId == null) {
            return;
        }
        eventPublisher.publishEvent(new BookingNotificationEvent(guestId, type, title, message, booking.getId()));
    }

    private String safeListingTitle(Booking booking) {
        if (booking.getListing() == null || booking.getListing().getTitle() == null
                || booking.getListing().getTitle().isBlank()) {
            return "your listing";
        }
        return booking.getListing().getTitle();
    }
}
