package com.anush.hamrospace.payment.gateway.khalti.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record KhaltiInitiateResponse(
        String pidx,
        @JsonProperty("payment_url") String paymentUrl,
        @JsonProperty("expires_at") String expiresAt,
        @JsonProperty("expires_in") Long expiresIn) {
}
