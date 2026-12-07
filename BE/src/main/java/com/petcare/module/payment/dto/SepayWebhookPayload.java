package com.petcare.module.payment.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Payload webhook giao dịch từ SePay (docs/adr/0175). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SepayWebhookPayload(
        Long id,
        String gateway,
        String transactionDate,
        String accountNumber,
        String code,
        String content,
        String transferType,
        Long transferAmount,
        String referenceCode,
        String description) {
}

