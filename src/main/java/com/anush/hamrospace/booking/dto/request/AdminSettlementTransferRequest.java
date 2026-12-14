package com.anush.hamrospace.booking.dto.request;

import jakarta.validation.constraints.Size;

public record AdminSettlementTransferRequest(
        @Size(max = 120, message = "Reference must be at most 120 characters")
        String reference,
        @Size(max = 500, message = "Note must be at most 500 characters")
        String note
) {}
