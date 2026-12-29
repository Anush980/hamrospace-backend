package com.anush.hamrospace.booking.controller;

import com.anush.hamrospace.booking.dto.request.BookingCancelRequest;
import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.request.BookingFilterRequest;
import com.anush.hamrospace.booking.dto.request.CounterOfferRequest;
import com.anush.hamrospace.booking.dto.response.AdminBookingSummaryResponse;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.dto.response.BookingSummaryResponse;
import com.anush.hamrospace.booking.service.BookingService;
import com.anush.hamrospace.payment.dto.request.PaymentInitiateRequest;
import com.anush.hamrospace.payment.dto.response.PaymentInitiateResponse;
import com.anush.hamrospace.payment.service.PaymentService;
import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.BOOKING)
public class BookingController {

    private final BookingService bookingService;
    private final PaymentService paymentService;

    @GetMapping(ApiPath.ME)
    @Operation(summary = "Get all bookings")
    public ApiResponse<PageResponse<BookingSummaryResponse>> getMyBookings(
            @Valid BookingFilterRequest filterRequest,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Bookings fetched successfully",
                bookingService.getMyBookings(filterRequest, paginationRequest));
    }

    @PostMapping("/create")
    @Operation(summary = "Create new booking")
    public ApiResponse<BookingDetailedResponse> createBooking(@Valid @RequestBody BookingCreateRequest request) {
        return ApiResponse.ok("Booking created successfully", bookingService.createBooking(request));
    }

    @PatchMapping(ApiPath.ID)
    @Operation(summary = "Cancel existing booking")
    public ApiResponse<BookingDetailedResponse> cancelBooking(
            @PathVariable("id") UUID bookingId,
            @Valid @RequestBody BookingCancelRequest cancelRequest) {
        return ApiResponse.ok("Booking cancelled successfully",
                bookingService.cancelBooking(bookingId, cancelRequest));
    }

    @GetMapping(ApiPath.ID)
    @Operation(summary = "Get booking by id")
    public ApiResponse<BookingDetailedResponse> getBookingById(@PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Booking fetched successfully", bookingService.getBookingById(bookingId));
    }

    @GetMapping("/admin")
    @Operation(summary = "List all bookings for admins")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<AdminBookingSummaryResponse>> getAdminBookings(
            @Valid BookingFilterRequest filterRequest,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Admin bookings fetched successfully",
                bookingService.getAdminBookings(filterRequest, paginationRequest));
    }

    @GetMapping("/requests")
    @Operation(summary = "Get incoming monthly booking requests (host only)")
    public ApiResponse<PageResponse<BookingSummaryResponse>> getHostRequests(
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Booking requests fetched successfully",
                bookingService.getHostRequests(paginationRequest));
    }

    @PatchMapping(ApiPath.ID + "/accept")
    @Operation(summary = "Accept a monthly booking request (host only)")
    public ApiResponse<BookingDetailedResponse> acceptBooking(@PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Booking request accepted successfully", bookingService.acceptBooking(bookingId));
    }

    @PatchMapping(ApiPath.ID + "/counter-offer")
    @Operation(summary = "Send a counter-offer price for a negotiable booking request (host only)")
    public ApiResponse<BookingDetailedResponse> counterOffer(
            @PathVariable("id") UUID bookingId,
            @Valid @RequestBody CounterOfferRequest request) {
        return ApiResponse.ok("Counter-offer sent successfully",
                bookingService.counterOffer(bookingId, request.counterPrice()));
    }

    @PatchMapping(ApiPath.ID + "/accept-counter")
    @Operation(summary = "Accept host counter-offer price (guest only)")
    public ApiResponse<BookingDetailedResponse> acceptCounterOffer(@PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Counter-offer accepted successfully", bookingService.acceptCounterOffer(bookingId));
    }

    @PatchMapping(ApiPath.ID + "/reject")
    @Operation(summary = "Reject a booking request (host only)")
    public ApiResponse<BookingDetailedResponse> rejectBooking(
            @PathVariable("id") UUID bookingId,
            @Valid @RequestBody BookingCancelRequest request) {
        return ApiResponse.ok("Booking request rejected successfully",
                bookingService.rejectBooking(bookingId, request));
    }

    @PatchMapping(ApiPath.ID + "/confirm")
    @Operation(summary = "Confirm a booking (guest cash-on-door or host)")
    public ApiResponse<BookingDetailedResponse> confirmBooking(@PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Booking confirmed successfully", bookingService.confirmBooking(bookingId));
    }

    @PatchMapping(ApiPath.ID + "/check-in")
    @Operation(summary = "Check in a guest (host only)")
    public ApiResponse<BookingDetailedResponse> confirmCheckIn(@PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Check-in confirmed successfully", bookingService.confirmCheckIn(bookingId));
    }

    @PatchMapping(ApiPath.ID + "/no-show")
    @Operation(summary = "Mark a guest as no-show (host only)")
    public ApiResponse<BookingDetailedResponse> markNoShow(@PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Booking marked as no-show successfully", bookingService.markNoShow(bookingId));
    }

    @PatchMapping(ApiPath.ID + "/complete")
    @Operation(summary = "Mark a checked-in booking as completed (host only)")
    public ApiResponse<BookingDetailedResponse> completeBooking(@PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Booking completed successfully", bookingService.completeBooking(bookingId));
    }

    @PatchMapping(ApiPath.ID + "/fee-paid")
    @Operation(summary = "Mark the booking fee as paid (admin only)")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> markBookingFeePaid(@PathVariable("id") UUID bookingId) {
        bookingService.markBookingFeePaid(bookingId);
        return ApiResponse.ok("Booking fee marked as paid successfully");
    }

    @PatchMapping(ApiPath.ID + "/refund")
    @Operation(summary = "Refund booking fee (admin only, platform fee deducted; optional additional deduction)")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<BookingDetailedResponse> adminRefundBooking(
            @PathVariable("id") UUID bookingId,
            @RequestBody(required = false) @Valid com.anush.hamrospace.booking.dto.request.BookingRefundRequest request) {
        return ApiResponse.ok("Booking refund processed (platform fee deducted). It can take 2-3 business days to reflect.",
                bookingService.adminRefundBooking(bookingId, request));
    }

    @GetMapping("/admin/refunds")
    @Operation(summary = "List refund-pending bookings (admin only)")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<com.anush.hamrospace.common.dto.response.PageResponse<BookingSummaryResponse>> getRefundRequests(
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Refund requests fetched successfully",
                bookingService.getRefundRequests(paginationRequest));
    }

    @GetMapping(ApiPath.ID + "/cancellation-preview")
    @Operation(summary = "Preview refund/payout calculation before cancelling")
    public ApiResponse<com.anush.hamrospace.booking.dto.response.CancellationPreviewResponse> getCancellationPreview(
            @PathVariable("id") UUID bookingId) {
        return ApiResponse.ok("Cancellation preview calculated",
                bookingService.getCancellationPreview(bookingId));
    }

    @GetMapping("/admin/settlements")
    @Operation(summary = "List Khalti settlements pending or completed (admin only)")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<com.anush.hamrospace.common.dto.response.PageResponse<com.anush.hamrospace.booking.dto.response.AdminSettlementResponse>> getAdminSettlements(
            @RequestParam(name = "pendingOnly", defaultValue = "true") boolean pendingOnly,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Admin settlements fetched successfully",
                bookingService.getAdminSettlements(pendingOnly, paginationRequest));
    }

    @PatchMapping(ApiPath.ID + "/admin/refund-transferred")
    @Operation(summary = "Mark guest refund as manually transferred (admin only)")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<com.anush.hamrospace.booking.dto.response.AdminSettlementResponse> markGuestRefundTransferred(
            @PathVariable("id") UUID bookingId,
            @RequestBody(required = false) @Valid com.anush.hamrospace.booking.dto.request.AdminSettlementTransferRequest request) {
        return ApiResponse.ok("Guest refund marked as transferred",
                bookingService.markGuestRefundTransferred(bookingId, request));
    }

    @PatchMapping(ApiPath.ID + "/admin/host-payout-transferred")
    @Operation(summary = "Mark host payout as manually transferred (admin only)")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<com.anush.hamrospace.booking.dto.response.AdminSettlementResponse> markHostPayoutTransferred(
            @PathVariable("id") UUID bookingId,
            @RequestBody(required = false) @Valid com.anush.hamrospace.booking.dto.request.AdminSettlementTransferRequest request) {
        return ApiResponse.ok("Host payout marked as transferred",
                bookingService.markHostPayoutTransferred(bookingId, request));
    }

    @PostMapping(ApiPath.ID + "/payments/initiate")
    @Operation(summary = "Initiate booking fee payment")
    public ApiResponse<PaymentInitiateResponse> initiateBookingFeePayment(
            @PathVariable("id") UUID bookingId,
            @Valid @RequestBody PaymentInitiateRequest request) {
        return ApiResponse.ok("Payment initiated successfully",
                paymentService.initiateBookingFeePayment(bookingId, request));
    }
}
