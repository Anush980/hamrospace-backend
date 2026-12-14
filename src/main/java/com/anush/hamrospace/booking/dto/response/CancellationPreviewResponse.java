package com.anush.hamrospace.booking.dto.response;

import java.math.BigDecimal;

public record CancellationPreviewResponse(
        boolean paidOnline,
        BigDecimal paidAmount,
        BigDecimal guestRefundAmount,
        BigDecimal hostPayoutAmount,
        int refundPercent,
        String policyCode,
        String message
) {}
