package com.petcare.module.payment.dto;

/** Phản hồi webhook SePay: HTTP 200 `{ "success": true, ... }` xác nhận đã nhận, không bọc {@code ApiResponse}. */
public record SepayWebhookAck(boolean success, String message) {
}

