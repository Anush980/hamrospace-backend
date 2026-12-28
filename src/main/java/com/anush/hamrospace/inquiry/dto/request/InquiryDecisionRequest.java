package com.anush.hamrospace.inquiry.dto.request;

import jakarta.validation.constraints.Size;

public record InquiryDecisionRequest(
        @Size(max = 1000, message = "Host note must not exceed 1000 characters") String hostNote) {
}
