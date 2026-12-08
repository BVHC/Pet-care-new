package com.petcare.module.payment.dto;

/** {@code payment_transactions.status} (08 §C, FSM #15 Giao dịch thanh toán online; CHECK của V45). */
public enum PaymentTransactionStatus { PENDING, SUCCEEDED, FAILED, EXPIRED, CANCELLED }
