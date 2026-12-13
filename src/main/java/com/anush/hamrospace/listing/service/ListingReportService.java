package com.anush.hamrospace.listing.service;

import java.util.UUID;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingReportCreateRequest;
import com.anush.hamrospace.listing.dto.request.ListingReportStatusRequest;
import com.anush.hamrospace.listing.dto.response.ListingReportResponse;
import com.anush.hamrospace.listing.dto.response.ReportedListingSummaryResponse;
import com.anush.hamrospace.listing.enums.ListingReportReason;
import com.anush.hamrospace.listing.enums.ListingReportStatus;

public interface ListingReportService {

    ListingReportResponse reportListing(UUID listingId, ListingReportCreateRequest request);

    PageResponse<ReportedListingSummaryResponse> getReportedListingSummaries(PaginationRequest paginationRequest);

    PageResponse<ListingReportResponse> getReports(
            UUID listingId,
            ListingReportStatus status,
            ListingReportReason reason,
            PaginationRequest paginationRequest);

    ListingReportResponse updateReportStatus(UUID reportId, ListingReportStatusRequest request);
}
