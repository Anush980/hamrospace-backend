package com.anush.hamrospace.payment.gateway.khalti.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record KhaltiRefundResponse(
        @JsonProperty("idx") String idx,
        @JsonProperty("transaction_id") String transactionId,
        @JsonProperty("amount") Long amount,
        @JsonProperty("mobile") String mobile,
        @JsonProperty("status") String status
) {}
