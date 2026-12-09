package com.petcare.module.payment.dto;

public record StripeWebhookAck(boolean received, String status) {
}
