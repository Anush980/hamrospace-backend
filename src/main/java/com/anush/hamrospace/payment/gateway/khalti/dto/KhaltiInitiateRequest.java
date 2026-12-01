package com.anush.hamrospace.payment.gateway.khalti.dto;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

public record KhaltiInitiateRequest(
        @JsonProperty("return_url") String returnUrl,
        @JsonProperty("website_url") String websiteUrl,
        @JsonProperty("amount") long amount,
        @JsonProperty("purchase_order_id") String purchaseOrderId,
        @JsonProperty("purchase_order_name") String purchaseOrderName,
        @JsonProperty("customer_info") Map<String, String> customerInfo) {
}
