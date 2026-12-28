package com.anush.hamrospace.inquiry.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.inquiry.enums.InquiryStatus;

public record InquiryResponse(
        UUID id,
        UUID listingId,
        String listingTitle,
        UUID inquirerId,
        String inquirerName,
        String message,
        Instant visitRequestedAt,
        InquiryStatus status,
        String hostNote,
        Instant createdAt) {
}
