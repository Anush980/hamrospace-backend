package com.anush.hamrospace.payment.gateway.khalti.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record KhaltiRefundRequest(
        @JsonProperty("transaction_id") String transactionId,
        @JsonProperty("amount") long amountPaisa
) {}
