package com.anush.hamrospace.payment.gateway.khalti.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record KhaltiLookupResponse(
        String pidx,
        @JsonProperty("total_amount") Long totalAmount,
        String status,
        @JsonProperty("transaction_id") String transactionId,
        @JsonProperty("fee") Long fee,
        @JsonProperty("refunded") Boolean refunded) {
}
