package com.petcare.module.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.payment.dto.PaymentTransactionStatus;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;

/**
 * ST11 — giao dịch {@code PENDING} quá hạn → {@code EXPIRED} (FSM #15 cạnh #4; docs/adr/0161 D2). Không hỏi cổng (người
 * dùng chốt 30/11/2026; lệch BR-TG-09 có chủ đích, ghi trong ADR): tiền về muộn qua IPN trên giao dịch đã {@code EXPIRED}
 * chỉ được ghi log {@code PAYMENT_LATE_SUCCESS_ON_FINAL} (08 §C), xử lý tay (docs/adr/0162).
 * <p>
 * {@link #findDue} đọc keyset không khóa; {@link #expire} một transaction mỗi giao dịch: khóa {@code online_orders}
 * {@code SKIP LOCKED} ({@link OnlineOrderApi#tryLockForPayment}, khóa đầu tiên như mọi luồng ghi lên đơn, ADR-0145) → đọc lại
 * giao dịch dưới khóa → guard còn {@code PENDING} và quá {@code cutoff} → UPDATE có điều kiện (đúng 1 dòng). Đơn vẫn
 * {@code PENDING_PAYMENT}, giữ hàng nguyên (khách trả lại tới {@code payment_due_at}); không thông báo.
 */
@Service
public class PaymentTransactionExpiryService {

    /** Kết quả một giao dịch. */
    public enum Result {
        /** Đã chuyển {@code EXPIRED}. */
        EXPIRED,
        /** Không làm gì: đơn đang bị khóa, giao dịch đã rời {@code PENDING} hoặc chưa quá hạn. */
        SKIPPED
    }

    private final PaymentTransactionDao transactions;
    private final OnlineOrderApi onlineOrders;
    private final Clock clock;

    public PaymentTransactionExpiryService(PaymentTransactionDao transactions, OnlineOrderApi onlineOrders,
            Clock clock) {
        this.transactions = transactions;
        this.onlineOrders = onlineOrders;
        this.clock = clock;
    }

    /** Tối đa {@code limit} giao dịch {@code PENDING} có {@code expires_at <= cutoff}, sau khóa keyset. */
    @Transactional(readOnly = true)
    public List<TransactionRow> findDue(Instant cutoff, Instant afterExpiresAt, long afterId, int limit) {
        return transactions.findExpiredPending(cutoff, afterExpiresAt, afterId, limit);
    }

    /** Giao dịch#4 cho một giao dịch đã đọc ở {@link #findDue}; {@code cutoff} = bây giờ − grace (P1). */
    @Transactional
    public Result expire(TransactionRow seen, Instant cutoff) {
        Optional<PaymentTarget> locked = onlineOrders.tryLockForPayment(seen.onlineOrderId());
        if (locked.isEmpty()) {
            return Result.SKIPPED; // IPN / khách hủy / ST10 đang giữ đơn: lượt sau
        }
        TransactionRow txn = transactions.findByCode(seen.code())
                .orElseThrow(() -> new IllegalStateException("Giao dịch " + seen.code() + " biến mất"));
        if (txn.status() != PaymentTransactionStatus.PENDING || txn.expiresAt().isAfter(cutoff)) {
            return Result.SKIPPED; // IPN đã ghi trước, hoặc chưa quá hạn
        }
        int rows = transactions.markExpired(txn.code(), Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
        if (rows != 1) {
            throw new IllegalStateException("Giao dịch " + txn.code() + " không còn PENDING (trúng " + rows + " dòng)");
        }
        return Result.EXPIRED;
    }
}
