package com.anush.hamrospace.booking.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.booking.dto.request.AdminSettlementTransferRequest;
import com.anush.hamrospace.booking.dto.request.BookingCancelRequest;
import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.request.BookingFilterRequest;
import com.anush.hamrospace.booking.dto.response.AdminBookingSummaryResponse;
import com.anush.hamrospace.booking.dto.response.AdminSettlementResponse;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.dto.response.BookingSummaryResponse;
import com.anush.hamrospace.booking.dto.response.CancellationPreviewResponse;
import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.enums.SettlementStatus;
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
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.event.BookingNotificationEvent;
import com.anush.hamrospace.payment.entity.Payment;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;
import com.anush.hamrospace.payment.repository.PaymentRepository;
import com.anush.hamrospace.review.entity.Review;
import com.anush.hamrospace.review.repository.ReviewRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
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
            BookingStatus.ACCEPTED, BookingStatus.CONFIRMED, BookingStatus.PAID, BookingStatus.CHECKED_IN);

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
    private final com.anush.hamrospace.payment.config.KhaltiProperties khaltiProperties;
    private final PaymentRepository paymentRepository;

    @Override
    public BookingDetailedResponse createBooking(BookingCreateRequest request) {
        expireOverdueAcceptedBookings();

        UUID guestId = SecurityUtil.getCurrentUserId();
        User guest = userRepository.findById(guestId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // Lock the listing row so concurrent booking requests for the same listing are serialized.
        Listing listing = listingRepository.findByIdForUpdate(request.listingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (listing.getHost() != null && guestId.equals(listing.getHost().getId())) {
            throw new BadRequestException("You can't book your own listing");
        }
        if (listing.getPurpose() == ListingPurpose.FOR_SALE || listing.getBookingMode() == BookingMode.INQUIRY) {
            throw new BadRequestException(
                    "This listing does not accept bookings. Please send an inquiry instead.");
        }

        if (bookingRepository.existsByListingIdAndGuestIdAndStatusInAndDeletedAtIsNull(
                listing.getId(), guestId, ACTIVE_GUEST_BOOKING_STATUSES)) {
            throw new ConflictException("You already have an active booking for this listing");
        }

        if (bookingRepository.existsByListingIdAndStatusIn(listing.getId(), SECURED_STATUSES)) {
            throw new ConflictException("Listing is already reserved by another booking");
        }

        PricingType pricingType = supportedPricingType(listing);
        validateListingAvailable(listing, pricingType, request.moveInDate());

        BigDecimal maxGuests = listing.getSpecificationNumber("max_guests");
        int numberOfGuests = request.numberOfGuests() != null ? request.numberOfGuests() : 1;
        if (maxGuests != null && BigDecimal.valueOf(numberOfGuests).compareTo(maxGuests) > 0) {
            throw new ConflictException("Number of guests exceeds the maximum allowed for this listing");
        }

        int numberOfNights = (pricingType == PricingType.PER_NIGHT || pricingType == PricingType.PER_DAY)
                && request.numberOfNights() != null
                        ? request.numberOfNights()
                        : 1;

        boolean hasHouseRules = listing.getHouseRules() != null && listing.getHouseRules().stream()
                .anyMatch(rule -> rule != null && !rule.isBlank());

        if (hasHouseRules && !Boolean.TRUE.equals(request.houseRulesAccepted())) {
            throw new BadRequestException("House rules must be accepted before requesting this booking");
        }

        BookingMode bookingMode = listing.getBookingMode() == null ? BookingMode.DIRECT : listing.getBookingMode();
        PaymentMethod paymentMethod = request.paymentMethod() == null ? PaymentMethod.CASH : request.paymentMethod();
        if (paymentMethod == PaymentMethod.KHALTI) {
            if (!khaltiProperties.isEnabled()) {
                throw new BadRequestException("Online Khalti payment is currently disabled. Please select cash on door.");
            }
        } else if (paymentMethod != PaymentMethod.CASH) {
            throw new BadRequestException("Only Cash on door or Khalti payment is supported.");
        }

        BookingFeeBreakdown breakdown = feeCalculator.calculate(
                pricingType, listing.getRent(), numberOfNights, listing.getDeposit());
        if (paymentMethod == PaymentMethod.KHALTI
                && breakdown.bookingFeeAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(
                    "No upfront security deposit or platform fee is due for this listing. Please select cash on door.");
        }

        Booking booking = bookingMapper.toEntity(request);
        booking.setGuest(guest);
        booking.setListing(listing);
        booking.setPricingType(pricingType);
        booking.setNumberOfGuests(numberOfGuests);
        booking.setNumberOfNights(numberOfNights);
        booking.setHouseRulesAccepted(Boolean.TRUE.equals(request.houseRulesAccepted()));
        booking.setMonthlyRent(listing.getRent());
        booking.setTotalPrice(breakdown.totalPrice());
        booking.setPaymentMethod(paymentMethod);

        if (paymentMethod == PaymentMethod.KHALTI) {
            booking.setBookingFeeAmount(breakdown.bookingFeeAmount());
            booking.setPlatformFeeAmount(breakdown.platformFeeAmount());
            booking.setOwnerCreditAmount(breakdown.ownerCreditAmount());
            booking.setAmountDueAtCheckIn(breakdown.amountDueAtCheckIn());
            booking.setBookingFeeStatus(BookingFeeStatus.PENDING);
        } else {
            // Cash-on-door: no online booking fee is collected.
            booking.setBookingFeeAmount(BigDecimal.ZERO);
            booking.setPlatformFeeAmount(BigDecimal.ZERO);
            booking.setOwnerCreditAmount(BigDecimal.ZERO);
            booking.setAmountDueAtCheckIn(breakdown.totalPrice());
            booking.setBookingFeeStatus(BookingFeeStatus.NOT_REQUIRED);
            booking.setPaymentDueAt(null);
        }
        if (listing.isNegotiable() && request.offeredPrice() != null
                && request.offeredPrice().compareTo(BigDecimal.ZERO) > 0) {
            booking.setOfferedPrice(request.offeredPrice());
        }

        if (bookingMode == BookingMode.DIRECT) {
            if (paymentMethod == PaymentMethod.KHALTI) {
                booking.setStatus(BookingStatus.ACCEPTED);
                booking.setAcceptedAt(Instant.now());
                booking.setPaymentDueAt(Instant.now().plus(bookingProperties.getPaymentWindowHours(), ChronoUnit.HOURS));
            } else {
                // Direct booking: host contact unlocked; guest calls host to confirm.
                booking.setStatus(BookingStatus.CONFIRMED);
                booking.setAcceptedAt(Instant.now());
            }
        } else {
            // Request booking: host must approve.
            booking.setStatus(BookingStatus.REQUESTED);
        }

        snapshotListing(booking);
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
        UUID currentUserId = SecurityUtil.getCurrentUserId();
        Booking booking = bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(bookingId, currentUserId)
                .or(() -> bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(bookingId, currentUserId))
                .or(() -> bookingRepository.findById(bookingId))
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        boolean guestAction = isGuest(booking, currentUserId);
        boolean hostAction = isHost(booking, currentUserId);
        if (!guestAction && !hostAction) {
            throw new AccessDeniedException("You do not have access to this booking");
        }

        if (!CANCELLABLE_STATUSES.contains(booking.getStatus())) {
            throw new ConflictException("Booking cannot be cancelled in its current status");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        booking.setCancellationReason(request != null ? request.cancellationReason() : null);

        if (booking.getBookingFeeStatus() == BookingFeeStatus.PAID) {
            SettlementSplit split = hostAction
                    ? calculateHostCancelSplit(booking)
                    : calculateGuestCancellationSplit(booking);
            applySettlementSplit(booking, split);
        } else {
            booking.setRefundAmount(BigDecimal.ZERO);
            booking.setHostPayoutAmount(BigDecimal.ZERO);
        }

        Booking savedBooking = bookingRepository.save(booking);
        if (hostAction) {
            String reason = savedBooking.getCancellationReason();
            String reasonSuffix = (reason != null && !reason.isBlank()) ? " Reason: " + reason.trim() : "";
            publishToGuest(savedBooking, NotificationType.BOOKING_CANCELLED,
                    "Booking cancelled by host",
                    "Your booking for " + safeListingTitle(savedBooking) + " was cancelled by the host." + reasonSuffix);
        } else {
            publishToHost(savedBooking, NotificationType.BOOKING_CANCELLED,
                    "Booking cancelled",
                    "A booking for " + safeListingTitle(savedBooking) + " was cancelled.");
        }
        return bookingMapper.toDetailedResponse(savedBooking);
    }

    @Override
    public BookingDetailedResponse acceptBooking(UUID bookingId) {
        expireOverdueAcceptedBookings();

        Booking booking = findBookingForHost(bookingId, SecurityUtil.getCurrentUserId());

        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new ConflictException("Only requested bookings can be accepted");
        }
        // Serialize concurrent accepts for the same listing.
        listingRepository.findByIdForUpdate(booking.getListing().getId());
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
                    booking.getNumberOfNights() != null ? booking.getNumberOfNights() : 1,
                    booking.getSecurityDepositAmount() != null
                            ? booking.getSecurityDepositAmount()
                            : (booking.getListing() != null ? booking.getListing().getDeposit() : null));
            booking.setTotalPrice(updated.totalPrice());
            if (booking.getPaymentMethod() == PaymentMethod.KHALTI) {
                booking.setBookingFeeAmount(updated.bookingFeeAmount());
                booking.setPlatformFeeAmount(updated.platformFeeAmount());
                booking.setOwnerCreditAmount(updated.ownerCreditAmount());
                booking.setAmountDueAtCheckIn(updated.amountDueAtCheckIn());
            } else {
                booking.setAmountDueAtCheckIn(updated.totalPrice());
            }
        }

        // Host approval is only step one. The guest now chooses how to pay and
        // confirms the booking from their booking details screen.
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setPaymentDueAt(now.plus(bookingProperties.getPaymentWindowHours(), ChronoUnit.HOURS));

        snapshotListing(booking);
        Booking savedBooking = bookingRepository.save(booking);
        publishToGuest(savedBooking, NotificationType.BOOKING_ACCEPTED,
                "Booking request accepted",
                "Your booking request for " + safeListingTitle(savedBooking)
                        + " was accepted. Choose a payment method and confirm your booking.");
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
        if (booking.getListing() == null || !booking.getListing().isNegotiable()) {
            throw new BadRequestException("Counter-offers are not allowed for non-negotiable listings");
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
                booking.getNumberOfNights() != null ? booking.getNumberOfNights() : 1,
                booking.getSecurityDepositAmount() != null
                        ? booking.getSecurityDepositAmount()
                        : (booking.getListing() != null ? booking.getListing().getDeposit() : null));
        booking.setTotalPrice(updated.totalPrice());
        booking.setAcceptedAt(Instant.now());
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setPaymentDueAt(Instant.now().plus(bookingProperties.getPaymentWindowHours(), ChronoUnit.HOURS));
        if (booking.getPaymentMethod() == PaymentMethod.KHALTI && khaltiProperties.isEnabled()) {
            booking.setBookingFeeStatus(BookingFeeStatus.PENDING);
            booking.setBookingFeeAmount(updated.bookingFeeAmount());
            booking.setPlatformFeeAmount(updated.platformFeeAmount());
            booking.setOwnerCreditAmount(updated.ownerCreditAmount());
            booking.setAmountDueAtCheckIn(updated.amountDueAtCheckIn());
        } else {
            booking.setAmountDueAtCheckIn(updated.totalPrice());
            booking.setBookingFeeStatus(BookingFeeStatus.NOT_REQUIRED);
            booking.setBookingFeeAmount(BigDecimal.ZERO);
            booking.setPlatformFeeAmount(BigDecimal.ZERO);
            booking.setOwnerCreditAmount(BigDecimal.ZERO);
        }

        snapshotListing(booking);
        Booking savedBooking = bookingRepository.save(booking);
        publishToHost(savedBooking, NotificationType.BOOKING_ACCEPTED,
                "Counter-offer accepted",
                "Guest accepted your offer of Rs. " + booking.getCounterPrice().stripTrailingZeros().toPlainString()
                        + " for " + safeListingTitle(savedBooking)
                        + ". Waiting for the guest to confirm payment.");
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
            applySettlementSplit(booking, calculateHostCancelSplit(booking));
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
        UUID currentUserId = SecurityUtil.getCurrentUserId();

        // Guest: confirm an accepted booking with cash on door. Online gateways
        // confirm their own bookings through the payment verification flow.
        Booking guestBooking = bookingRepository
                .findByIdAndGuestIdAndDeletedAtIsNull(bookingId, currentUserId)
                .orElse(null);
        if (guestBooking != null) {
            if (guestBooking.getStatus() != BookingStatus.ACCEPTED) {
                throw new ConflictException("Only accepted bookings can be confirmed");
            }
            if (guestBooking.getBookingFeeStatus() == BookingFeeStatus.PAID) {
                throw new ConflictException("This booking is already paid online");
            }

            // Guest can always fall back to cash on door while the booking is
            // awaiting confirmation, even if a Khalti payment was started but not completed.
            cancelActiveOnlinePayments(guestBooking.getId());

            guestBooking.setPaymentMethod(PaymentMethod.CASH);
            guestBooking.setStatus(BookingStatus.CONFIRMED);
            guestBooking.setPaymentDueAt(null);
            guestBooking.setBookingFeeStatus(BookingFeeStatus.NOT_REQUIRED);
            guestBooking.setBookingFeeAmount(BigDecimal.ZERO);
            guestBooking.setPlatformFeeAmount(BigDecimal.ZERO);
            guestBooking.setOwnerCreditAmount(BigDecimal.ZERO);
            if (guestBooking.getTotalPrice() != null) {
                guestBooking.setAmountDueAtCheckIn(guestBooking.getTotalPrice());
            }
            snapshotListing(guestBooking);
            Booking savedBooking = bookingRepository.save(guestBooking);
            publishToHost(savedBooking, NotificationType.BOOKING_CONFIRMED,
                    "Booking confirmed",
                    "Guest confirmed the booking for " + safeListingTitle(savedBooking)
                            + ". Payment: cash on door.");
            return bookingMapper.toDetailedResponse(savedBooking);
        }

        Booking booking = findBookingForHost(bookingId, currentUserId);

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Only pending bookings can be confirmed");
        }

        booking.setStatus(BookingStatus.CONFIRMED);
        snapshotListing(booking);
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
        if (booking.getBookingFeeStatus() == BookingFeeStatus.PAID) {
            applySettlementSplit(booking, calculateCheckedInSplit(booking));
        }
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
        if (booking.getBookingFeeStatus() == BookingFeeStatus.PAID) {
            applySettlementSplit(booking, calculateNoShowSplit(booking));
        }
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

        booking.setRefundAmount(finalRefund);
        booking.setBookingFeeStatus(finalRefund.compareTo(BigDecimal.ZERO) > 0 ? BookingFeeStatus.REFUNDED : BookingFeeStatus.FORFEITED);
        booking.setGuestRefundStatus(finalRefund.compareTo(BigDecimal.ZERO) > 0 ? SettlementStatus.COMPLETED : SettlementStatus.NONE);
        booking.setGuestRefundedAt(Instant.now());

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
    public PageResponse<AdminBookingSummaryResponse> getAdminBookings(BookingFilterRequest filterRequest,
            PaginationRequest paginationRequest) {
        Pageable pageable = PaginationUtil.of(paginationRequest);
        Specification<Booking> spec = BookingSpecification.buildSpecification(null, filterRequest);
        Page<Booking> bookingPage = bookingRepository.findAll(spec, pageable);
        return PageResponse.from(bookingPage, this::toAdminBookingSummary);
    }

    private AdminBookingSummaryResponse toAdminBookingSummary(Booking booking) {
        var guest = booking.getGuest();
        var listing = booking.getListing();
        var profile = guest != null ? guest.getProfile() : null;
        return new AdminBookingSummaryResponse(
                booking.getId(),
                listing != null ? listing.getId() : null,
                booking.getListingTitleSnapshot() != null ? booking.getListingTitleSnapshot()
                        : (listing != null ? listing.getTitle() : null),
                profile != null ? profile.getFullName() : null,
                guest != null ? guest.getEmail() : null,
                listing != null ? listing.getName() : null,
                listing != null ? listing.getPhoneNumber() : null,
                booking.getTotalPrice(),
                booking.getBookingFeeAmount(),
                booking.getStatus(),
                booking.getBookingFeeStatus(),
                booking.getPaymentMethod(),
                booking.getMoveInDate(),
                booking.getCreatedAt());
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

        boolean admin = SecurityUtil.getCurrentUser().getRole() == UserRole.ADMIN;
        if (!admin && !isGuest(booking, currentUserId) && !isHost(booking, currentUserId)) {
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

    @Override
    @Transactional(readOnly = true)
    public CancellationPreviewResponse getCancellationPreview(UUID bookingId) {
        UUID currentUserId = SecurityUtil.getCurrentUserId();
        Booking booking = bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(bookingId, currentUserId)
                .or(() -> bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(bookingId, currentUserId))
                .or(() -> bookingRepository.findById(bookingId))
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (!isGuest(booking, currentUserId) && !isHost(booking, currentUserId)) {
            throw new AccessDeniedException("You do not have access to this booking");
        }
        if (booking.getBookingFeeStatus() != BookingFeeStatus.PAID) {
            return new CancellationPreviewResponse(
                    false,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    0,
                    "NO_ONLINE_PAYMENT",
                    "No online payment was made for this booking.");
        }
        SettlementSplit split = isHost(booking, currentUserId)
                ? calculateHostCancelSplit(booking)
                : calculateGuestCancellationSplit(booking);
        BigDecimal paid = nvl(booking.getBookingFeeAmount());
        String msg = switch (split.rule()) {
            case "BEFORE_12H_FULL" -> "Cancelled more than " + bookingProperties.getLateCancelHours()
                    + " hours before check-in: 100% refund (" + split.guestRefundAmount() + ") will be transferred by admin.";
            case "WITHIN_12H_80_20" -> "Cancelled within " + bookingProperties.getLateCancelHours()
                    + " hours of check-in: " + bookingProperties.getLateCancelGuestRefundPercent()
                    + "% refund (" + split.guestRefundAmount() + ") to guest and remaining to host.";
            default -> "Host cancellation: 100% refund (" + split.guestRefundAmount() + ") will be transferred by admin.";
        };
        return new CancellationPreviewResponse(
                true,
                paid,
                split.guestRefundAmount(),
                split.hostPayoutAmount(),
                split.refundPercent(),
                split.rule(),
                msg);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminSettlementResponse> getAdminSettlements(boolean pendingOnly, PaginationRequest paginationRequest) {
        Pageable pageable = PaginationUtil.of(paginationRequest);
        List<SettlementStatus> statuses = pendingOnly
                ? List.of(SettlementStatus.PENDING_ADMIN)
                : List.of(SettlementStatus.PENDING_ADMIN, SettlementStatus.COMPLETED);
        var page = bookingRepository.findSettlements(statuses, pageable);
        return PageResponse.from(page.map(this::toAdminSettlementResponse));
    }

    @Override
    public AdminSettlementResponse markGuestRefundTransferred(UUID bookingId, AdminSettlementTransferRequest request) {
        Booking booking = bookingRepository.findById(bookingId)
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (booking.getGuestRefundStatus() != SettlementStatus.PENDING_ADMIN) {
            throw new ConflictException("No pending guest refund for this booking");
        }
        booking.setGuestRefundStatus(SettlementStatus.COMPLETED);
        booking.setGuestRefundedAt(Instant.now());
        booking.setBookingFeeStatus(BookingFeeStatus.REFUNDED);
        if (request != null) {
            if (request.reference() != null && !request.reference().isBlank()) {
                booking.setGuestRefundReference(request.reference().trim());
            }
            if (request.note() != null && !request.note().isBlank()) {
                booking.setSettlementNote(request.note().trim());
            }
        }
        Booking saved = bookingRepository.save(booking);
        publishToGuest(saved, NotificationType.BOOKING_CANCELLED,
                "Refund transferred",
                "Your refund of Rs. " + nvl(saved.getRefundAmount()).stripTrailingZeros().toPlainString()
                        + " for " + safeListingTitle(saved) + " has been transferred.");
        return toAdminSettlementResponse(saved);
    }

    @Override
    public AdminSettlementResponse markHostPayoutTransferred(UUID bookingId, AdminSettlementTransferRequest request) {
        Booking booking = bookingRepository.findById(bookingId)
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (booking.getHostPayoutStatus() != SettlementStatus.PENDING_ADMIN) {
            throw new ConflictException("No pending host payout for this booking");
        }
        booking.setHostPayoutStatus(SettlementStatus.COMPLETED);
        booking.setHostPaidAt(Instant.now());
        if (request != null) {
            if (request.reference() != null && !request.reference().isBlank()) {
                booking.setHostPayoutReference(request.reference().trim());
            }
            if (request.note() != null && !request.note().isBlank()) {
                booking.setSettlementNote(request.note().trim());
            }
        }
        Booking saved = bookingRepository.save(booking);
        publishToHost(saved, NotificationType.BOOKING_CONFIRMED,
                "Payout transferred",
                "Your payout of Rs. " + nvl(saved.getHostPayoutAmount()).stripTrailingZeros().toPlainString()
                        + " for " + safeListingTitle(saved) + " has been transferred.");
        return toAdminSettlementResponse(saved);
    }

    private AdminSettlementResponse toAdminSettlementResponse(Booking b) {
        var guest = b.getGuest();
        var guestProfile = guest != null ? guest.getProfile() : null;
        var host = b.getListing() != null ? b.getListing().getHost() : null;
        var hostProfile = host != null ? host.getProfile() : null;
        return new AdminSettlementResponse(
                b.getId(),
                b.getListing() != null ? b.getListing().getId() : null,
                safeListingTitle(b),
                guest != null ? guest.getId() : null,
                guestProfile != null ? guestProfile.getFullName() : null,
                guestProfile != null ? guestProfile.getPhoneNumber() : null,
                guest != null ? guest.getEmail() : null,
                host != null ? host.getId() : null,
                hostProfile != null ? hostProfile.getFullName() : null,
                hostProfile != null ? hostProfile.getPhoneNumber() : null,
                hostProfile != null ? hostProfile.getPayoutKhaltiNumber() : null,
                hostProfile != null ? hostProfile.getPayoutAccountDetails() : null,
                b.getStatus(),
                b.getBookingFeeStatus(),
                b.getPaymentMethod(),
                nvl(b.getBookingFeeAmount()),
                nvl(b.getRefundAmount()),
                nvl(b.getHostPayoutAmount()),
                b.getGuestRefundStatus() != null ? b.getGuestRefundStatus() : SettlementStatus.NONE,
                b.getHostPayoutStatus() != null ? b.getHostPayoutStatus() : SettlementStatus.NONE,
                b.getSettlementRule(),
                b.getGuestRefundReference(),
                b.getHostPayoutReference(),
                b.getSettlementNote(),
                b.getGuestRefundedAt(),
                b.getHostPaidAt(),
                b.getMoveInDate(),
                b.getCreatedAt());
    }

    record SettlementSplit(
            BigDecimal guestRefundAmount,
            BigDecimal hostPayoutAmount,
            int refundPercent,
            String rule,
            BookingFeeStatus feeStatus) {}

    private void applySettlementSplit(Booking booking, SettlementSplit split) {
        booking.setRefundAmount(split.guestRefundAmount());
        booking.setHostPayoutAmount(split.hostPayoutAmount());
        booking.setGuestRefundStatus(split.guestRefundAmount().compareTo(BigDecimal.ZERO) > 0
                ? SettlementStatus.PENDING_ADMIN
                : SettlementStatus.NONE);
        booking.setHostPayoutStatus(split.hostPayoutAmount().compareTo(BigDecimal.ZERO) > 0
                ? SettlementStatus.PENDING_ADMIN
                : SettlementStatus.NONE);
        booking.setSettlementRule(split.rule());
        if (split.feeStatus() != null) {
            booking.setBookingFeeStatus(split.feeStatus());
        }
    }

    private BigDecimal refundableBase(Booking booking) {
        BigDecimal bookingFee = nvl(booking.getBookingFeeAmount());
        BigDecimal platformFee = nvl(booking.getPlatformFeeAmount());
        BigDecimal base = bookingFee.subtract(platformFee);
        return base.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : base.setScale(2, RoundingMode.HALF_UP);
    }

    SettlementSplit calculateGuestCancellationSplit(Booking booking) {
        BigDecimal base = refundableBase(booking);
        java.time.ZoneId zone = java.time.ZoneId.of("Asia/Kathmandu");
        long cutoffHours = bookingProperties.getLateCancelHours();
        boolean beforeCutoff = true;
        if (booking.getMoveInDate() != null) {
            java.time.LocalDate moveInLocal = booking.getMoveInDate().atZone(zone).toLocalDate();
            Instant checkInStart = moveInLocal.atStartOfDay(zone).toInstant();
            Instant cutoff = checkInStart.minus(cutoffHours, ChronoUnit.HOURS);
            beforeCutoff = Instant.now().isBefore(cutoff);
        }

        if (beforeCutoff) {
            BookingFeeStatus status = base.compareTo(BigDecimal.ZERO) > 0
                    ? BookingFeeStatus.REFUND_PENDING
                    : BookingFeeStatus.FORFEITED;
            return new SettlementSplit(base, BigDecimal.ZERO, 100, "BEFORE_12H_FULL", status);
        }

        int pct = bookingProperties.getLateCancelGuestRefundPercent();
        BigDecimal guestRefund = base.multiply(BigDecimal.valueOf(pct))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal hostPayout = base.subtract(guestRefund).setScale(2, RoundingMode.HALF_UP);
        BookingFeeStatus status = guestRefund.compareTo(BigDecimal.ZERO) > 0
                ? BookingFeeStatus.REFUND_PENDING
                : BookingFeeStatus.FORFEITED;
        return new SettlementSplit(guestRefund, hostPayout, pct, "WITHIN_12H_80_20", status);
    }

    SettlementSplit calculateHostCancelSplit(Booking booking) {
        BigDecimal base = refundableBase(booking);
        BookingFeeStatus status = base.compareTo(BigDecimal.ZERO) > 0
                ? BookingFeeStatus.REFUND_PENDING
                : BookingFeeStatus.FORFEITED;
        return new SettlementSplit(base, BigDecimal.ZERO, 100, "HOST_CANCEL_FULL", status);
    }

    SettlementSplit calculateNoShowSplit(Booking booking) {
        BigDecimal base = refundableBase(booking);
        int pct = bookingProperties.getNoShowGuestRefundPercent();
        BigDecimal guestRefund = base.multiply(BigDecimal.valueOf(pct))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal hostPayout = base.subtract(guestRefund).setScale(2, RoundingMode.HALF_UP);
        BookingFeeStatus status = guestRefund.compareTo(BigDecimal.ZERO) > 0
                ? BookingFeeStatus.REFUND_PENDING
                : BookingFeeStatus.FORFEITED;
        return new SettlementSplit(guestRefund, hostPayout, pct, "NO_SHOW_50_50", status);
    }

    SettlementSplit calculateCheckedInSplit(Booking booking) {
        BigDecimal base = refundableBase(booking);
        return new SettlementSplit(BigDecimal.ZERO, base, 0, "CHECKED_IN_HOST_100", BookingFeeStatus.PAID);
    }

    // nv1 method what it does is if a some price is null then it will be set default to zero else it will just be the price
    static BigDecimal nvl(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    private PricingType supportedPricingType(Listing listing) {
        PricingType pricingType = listing.getPricingType() == null ? PricingType.PER_MONTH : listing.getPricingType();
        if (pricingType != PricingType.PER_MONTH
                && pricingType != PricingType.PER_NIGHT
                && pricingType != PricingType.PER_DAY) {
            throw new BadRequestException("Only PER_MONTH, PER_NIGHT and PER_DAY listings can be booked");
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
        // A review that an admin removed (soft-deleted) still occupies the booking:
        // the guest cannot review that booking again.
        Optional<Review> existingReview = reviewRepository.findByBookingId(booking.getId());
        UUID reviewId = existingReview
                .filter(review -> review.getDeletedAt() == null)
                .map(Review::getId)
                .orElse(null);
        boolean canReview = existingReview.isEmpty();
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

    private void snapshotListing(Booking booking) {
        Listing listing = booking.getListing();
        if (listing == null) {
            return;
        }
        if (booking.getListingTitleSnapshot() == null) {
            booking.setListingTitleSnapshot(listing.getTitle());
        }
        if (booking.getListingAddressSnapshot() == null) {
            booking.setListingAddressSnapshot(listing.getAddress());
        }
        if (booking.getListingLatitudeSnapshot() == null) {
            booking.setListingLatitudeSnapshot(listing.getLatitude());
        }
        if (booking.getListingLongitudeSnapshot() == null) {
            booking.setListingLongitudeSnapshot(listing.getLongitude());
        }
        if (booking.getOwnerNameSnapshot() == null) {
            booking.setOwnerNameSnapshot(listing.getName());
        }
        if (booking.getOwnerPhoneSnapshot() == null) {
            booking.setOwnerPhoneSnapshot(listing.getPhoneNumber());
        }
        if (booking.getOwnerWhatsappSnapshot() == null) {
            String whatsapp = listing.getWhatsappNumber();
            booking.setOwnerWhatsappSnapshot((whatsapp != null && !whatsapp.isBlank()) ? whatsapp : listing.getPhoneNumber());
        }
        if (booking.getSecurityDepositAmount() == null) {
            booking.setSecurityDepositAmount(
                    listing.getDeposit() != null ? listing.getDeposit() : BigDecimal.ZERO);
        }
    }

    private void cancelActiveOnlinePayments(UUID bookingId) {
        List<Payment> activePayments = paymentRepository.findByBookingIdAndPurposeAndStatusInAndDeletedAtIsNull(
                bookingId,
                PaymentPurpose.BOOKING_FEE,
                List.of(PaymentTransactionStatus.INITIATED, PaymentTransactionStatus.PENDING));
        for (Payment payment : activePayments) {
            payment.setStatus(PaymentTransactionStatus.CANCELLED);
            payment.setFailureReason("Guest switched to cash on door");
        }
        if (!activePayments.isEmpty()) {
            paymentRepository.saveAll(activePayments);
        }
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
