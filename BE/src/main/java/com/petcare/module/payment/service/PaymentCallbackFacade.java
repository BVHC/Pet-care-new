package com.petcare.module.payment.service;

import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.petcare.module.payment.api.PaymentGatewayClient;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.dto.VnpayIpnAck;

import lombok.extern.slf4j.Slf4j;

/**
 * Lớp ngoài của IPN (payment-v1 #3, docs/adr/0159), <b>không</b> có transaction: kiểm chữ ký và {@code vnp_TmnCode}
 * trước khi chạm DB, gọi {@link PaymentCallbackService#handle} (một transaction), và đổi mọi kết quả kể cả exception
 * thành {@code RspCode} của VNPay. Bắt lỗi ở đây (sau khi transaction đã rollback) chứ không trong transaction.
 * Không log chữ ký, khóa hay toàn bộ tham số; chỉ mã giao dịch và kết quả.
 */
@Slf4j
@Component
public class PaymentCallbackFacade {

    private final PaymentGatewayClient gateway;
    private final PaymentCallbackService callbacks;

    public PaymentCallbackFacade(PaymentGatewayClient gateway, PaymentCallbackService callbacks) {
        this.gateway = gateway;
        this.callbacks = callbacks;
    }

    public VnpayIpnAck receive(Map<String, String> parameters) {
        Optional<GatewayTransaction> verified = gateway.verifyCallback(parameters);
        if (verified.isEmpty()) {
            log.warn("PAYMENT_CALLBACK_REJECTED reason=signature txnRef={}",
                    parameters == null ? null : parameters.get("vnp_TxnRef"));
            return VnpayIpnAck.INVALID_SIGNATURE;
        }
        GatewayTransaction reported = verified.get();
        try {
            PaymentCallbackService.Outcome outcome = callbacks.handle(reported);
            log.info("PAYMENT_CALLBACK code={} status={} outcome={}", reported.txnCode(), reported.status(), outcome);
            return switch (outcome) {
                case CONFIRMED -> VnpayIpnAck.CONFIRMED;
                case ORDER_NOT_FOUND -> VnpayIpnAck.ORDER_NOT_FOUND;
                case ALREADY_CONFIRMED -> VnpayIpnAck.ALREADY_CONFIRMED;
                case INVALID_AMOUNT -> VnpayIpnAck.INVALID_AMOUNT;
                case NOT_FINAL -> VnpayIpnAck.UNKNOWN_ERROR;
            };
        } catch (RuntimeException ex) {
            // Transaction đã rollback: không có gì được ghi; VNPay gọi lại khi nhận 99 (D7)
            log.error("PAYMENT_CALLBACK_FAILED code={} ({})", reported.txnCode(), ex.toString(), ex);
            return VnpayIpnAck.UNKNOWN_ERROR;
        }
    }
}
