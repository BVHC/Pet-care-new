package com.petcare.module.payment.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.dto.PaymentTransactionStatus;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.payment.service.PaymentOutcomeApplier.Applied;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;

import lombok.extern.slf4j.Slf4j;

/**
 * Xử lý một IPN đã qua kiểm chữ ký (payment-v1 #3, BR-TG-07, BR-TG-08; docs/adr/0159). Một transaction, không catch:
 * lỗi nào cũng rollback cả chuỗi và {@link PaymentCallbackFacade} trả {@code 99} để VNPay gọi lại.
 * <p>
 * Thứ tự (ADR-0145, "callback reads the transaction's {@code online_order_id} unlocked, then locks in this order"):
 * đọc giao dịch theo mã, không khóa → khóa {@code online_orders} ({@link OnlineOrderApi#lockForPayment}) → đọc lại giao
 * dịch dưới khóa đơn (mọi luồng ghi giao dịch đều giữ khóa đơn trước, nên không cần khóa dòng giao dịch) → ghi qua
 * {@link PaymentOutcomeApplier} (dùng chung với ST11, docs/adr/0161 D2).
 */
@Slf4j
@Service
public class PaymentCallbackService {

    /** Kết quả cho VNPay; {@link PaymentCallbackFacade} đổi thành {@code RspCode}. */
    public enum Outcome { CONFIRMED, ORDER_NOT_FOUND, ALREADY_CONFIRMED, INVALID_AMOUNT, NOT_FINAL }

    private final PaymentTransactionDao transactions;
    private final OnlineOrderApi onlineOrders;
    private final PaymentOutcomeApplier outcomes;

    public PaymentCallbackService(PaymentTransactionDao transactions, OnlineOrderApi onlineOrders,
            PaymentOutcomeApplier outcomes) {
        this.transactions = transactions;
        this.onlineOrders = onlineOrders;
        this.outcomes = outcomes;
    }

    @Transactional
    public Outcome handle(GatewayTransaction reported) {
        Optional<TransactionRow> seen = transactions.findByCode(reported.txnCode());
        if (seen.isEmpty()) {
            return Outcome.ORDER_NOT_FOUND;
        }
        PaymentTarget order = onlineOrders.lockForPayment(seen.get().onlineOrderId());
        TransactionRow txn = transactions.findByCode(reported.txnCode())
                .orElseThrow(() -> new IllegalStateException("Giao dịch " + reported.txnCode() + " biến mất"));
        if (txn.status() != PaymentTransactionStatus.PENDING) {
            if (reported.status() == GatewayStatus.SUCCEEDED && txn.status() != PaymentTransactionStatus.SUCCEEDED) {
                // 08 §C "thành công về muộn" trên giao dịch FINAL: không đổi trạng thái, chỉ log, xử lý tay (docs/adr/0162)
                log.warn("PAYMENT_LATE_SUCCESS_ON_FINAL code={} status={} onlineOrderId={} amount={}", txn.code(),
                        txn.status(), txn.onlineOrderId(), reported.amount());
            }
            return Outcome.ALREADY_CONFIRMED; // idempotent: cổng gọi lại sau lần đã ghi
        }
        if (reported.status() == GatewayStatus.PENDING) {
            return Outcome.NOT_FINAL; // cổng chưa có kết quả: không ghi gì, chờ lần gọi sau / ST11
        }
        Applied applied = outcomes.apply(order, txn, reported, true);
        return applied == Applied.AMOUNT_MISMATCH ? Outcome.INVALID_AMOUNT : Outcome.CONFIRMED;
    }
}
