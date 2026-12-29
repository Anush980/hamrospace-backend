package com.anush.hamrospace.booking.service;

import java.util.UUID;

import com.anush.hamrospace.booking.dto.request.AdminSettlementTransferRequest;
import com.anush.hamrospace.booking.dto.request.BookingCancelRequest;
import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.request.BookingFilterRequest;
import com.anush.hamrospace.booking.dto.response.AdminSettlementResponse;
import com.anush.hamrospace.booking.dto.response.AdminBookingSummaryResponse;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.dto.response.BookingSummaryResponse;
import com.anush.hamrospace.booking.dto.response.CancellationPreviewResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;

public interface BookingService {

    BookingDetailedResponse createBooking(BookingCreateRequest request);

    BookingDetailedResponse cancelBooking(UUID bookingId, BookingCancelRequest request);

    BookingDetailedResponse acceptBooking(UUID bookingId);

    BookingDetailedResponse counterOffer(UUID bookingId, java.math.BigDecimal counterPrice);

    BookingDetailedResponse acceptCounterOffer(UUID bookingId);

    BookingDetailedResponse rejectBooking(UUID bookingId, BookingCancelRequest request);

    BookingDetailedResponse confirmBooking(UUID bookingId);

    BookingDetailedResponse confirmCheckIn(UUID bookingId);

    BookingDetailedResponse markNoShow(UUID bookingId);

    BookingDetailedResponse completeBooking(UUID bookingId);

    PageResponse<BookingSummaryResponse> getMyBookings(BookingFilterRequest filterRequest,
            PaginationRequest paginationRequest);

    PageResponse<AdminBookingSummaryResponse> getAdminBookings(BookingFilterRequest filterRequest,
            PaginationRequest paginationRequest);

    PageResponse<BookingSummaryResponse> getHostRequests(PaginationRequest paginationRequest);

    BookingDetailedResponse getBookingById(UUID bookingId);

    void markBookingFeePaid(UUID bookingId);

    BookingDetailedResponse adminRefundBooking(UUID bookingId, com.anush.hamrospace.booking.dto.request.BookingRefundRequest request);

    com.anush.hamrospace.common.dto.response.PageResponse<BookingSummaryResponse> getRefundRequests(com.anush.hamrospace.common.pagination.PaginationRequest paginationRequest);

    CancellationPreviewResponse getCancellationPreview(UUID bookingId);

    PageResponse<AdminSettlementResponse> getAdminSettlements(boolean pendingOnly, PaginationRequest paginationRequest);

    AdminSettlementResponse markGuestRefundTransferred(UUID bookingId, AdminSettlementTransferRequest request);

    AdminSettlementResponse markHostPayoutTransferred(UUID bookingId, AdminSettlementTransferRequest request);
}
