package com.petcare.module.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.api.PaymentTransactionApi;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;
import com.petcare.module.shop.api.OnlineOrderStatus;

import lombok.extern.slf4j.Slf4j;

/**
 * Ghi kết quả <b>cuối</b> mà cổng báo cho một giao dịch {@code PENDING} (FSM #15 cạnh #2 / #3), dùng chung cho IPN
 * ({@link PaymentCallbackService}) và ST11 ({@link PaymentTransactionExpiryService}) — docs/adr/0161 D2.
 * <p>
 * {@code MANDATORY}: bên gọi đã khóa {@code online_orders} ({@link OnlineOrderApi#lockForPayment} /
 * {@link OnlineOrderApi#tryLockForPayment}) và đọc lại giao dịch {@code PENDING} dưới khóa đó. Không catch: lỗi rollback cả
 * chuỗi. Kết quả {@code PENDING} của cổng không phải kết quả cuối, bên gọi tự xử lý.
 */
@Slf4j
@Component
public class PaymentOutcomeApplier {

    /** Điều đã ghi. */
    public enum Applied {
        /** Đơn {@code PENDING_PAYMENT} → {@code PAID} (Đơn hàng online#2) qua {@link OnlineOrderApi#markPaid}. */
        PAID,
        /** Tiền về khi đơn đã hủy / đã trả bằng giao dịch khác: chỉ giao dịch {@code SUCCEEDED}, log, xử lý tay. */
        LATE_SUCCESS,
        /** BR-TG-08: lệch tiền → {@code FAILED AMOUNT_MISMATCH}. */
        AMOUNT_MISMATCH,
        /** Cổng báo thất bại → {@code FAILED GATEWAY_FAILED}. */
        FAILED
    }

    static final String REASON_AMOUNT_MISMATCH = "AMOUNT_MISMATCH";
    static final String REASON_GATEWAY_FAILED = "GATEWAY_FAILED";

    private final PaymentTransactionDao transactions;
    private final PaymentTransactionApi payments;
    private final OnlineOrderApi onlineOrders;
    private final Clock clock;

    public PaymentOutcomeApplier(PaymentTransactionDao transactions, PaymentTransactionApi payments,
            OnlineOrderApi onlineOrders, Clock clock) {
        this.transactions = transactions;
        this.payments = payments;
        this.onlineOrders = onlineOrders;
        this.clock = clock;
    }

    /**
     * @param notifyFailure gửi {@code PAYMENT_FAILED} khi cổng báo thất bại ({@link OnlineOrderApi#markPaymentCancelled});
     *                      IPN gửi, ST11 không (docs/adr/0161 D3)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Applied apply(PaymentTarget order, TransactionRow txn, GatewayTransaction reported, boolean notifyFailure) {
        if (reported.status() == GatewayStatus.PENDING) {
            throw new IllegalArgumentException("Cổng chưa có kết quả cho " + txn.code() + ": không phải kết quả cuối");
        }
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (reported.amount() != txn.amount()) {
            // BR-TG-08: không tự đánh dấu đã trả; log, xử lý tay (không còn ST14, docs/adr/0162)
            requireOne(transactions.markFailed(txn.code(), reported.gatewayTxnId(), REASON_AMOUNT_MISMATCH, now), txn);
            log.warn("PAYMENT_AMOUNT_MISMATCH code={} expected={} reported={}", txn.code(), txn.amount(),
                    reported.amount());
            return Applied.AMOUNT_MISMATCH;
        }
        if (reported.status() == GatewayStatus.FAILED) {
            requireOne(transactions.markFailed(txn.code(), reported.gatewayTxnId(), REASON_GATEWAY_FAILED, now), txn);
            if (notifyFailure) {
                onlineOrders.markPaymentCancelled(order.onlineOrderId()); // ADR-0137 D3: đơn vẫn chờ thanh toán
            }
            return Applied.FAILED;
        }
        if (order.status() == OnlineOrderStatus.PENDING_PAYMENT) {
            onlineOrders.markPaid(order.onlineOrderId(), txn.code(), reported.gatewayTxnId());
            return Applied.PAID;
        }
        // Tiền về sau khi đơn đã hủy (ST10 / khách) hoặc đã trả bằng giao dịch khác: ghi nhận tiền, không đổi đơn,
        // không tự hoàn (ADR-0156); log, xử lý tay (docs/adr/0162).
        payments.markSucceeded(txn.code(), reported.gatewayTxnId(), now);
        log.warn("PAYMENT_LATE_SUCCESS code={} onlineOrderId={} orderStatus={}", txn.code(), order.onlineOrderId(),
                order.status());
        return Applied.LATE_SUCCESS;
    }

    private static void requireOne(int rows, TransactionRow txn) {
        if (rows != 1) {
            throw new IllegalStateException("Giao dịch " + txn.code() + " không còn PENDING (trúng " + rows + " dòng)");
        }
    }
}
