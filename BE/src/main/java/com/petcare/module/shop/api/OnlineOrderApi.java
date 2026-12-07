package com.petcare.module.shop.api;

import java.time.Instant;

/**
 * Owner: shop (BH online) · BE-2. Caller: payment (UC63, docs/adr/0159; bản thật viết bởi BE-1 cho BE-2, chờ BE-2 xác
 * nhận). {@code onlineOrderId} là {@code online_orders.id} (không phải {@code orders.id}). Mọi method
 * {@code MANDATORY}: chạy trong transaction của payment.
 * <p>
 * Thứ tự khóa (ADR-0145, {@code docs/architecture/concurrency-locking.md}): payment gọi {@link #lockForPayment} trước
 * mọi khóa khác, rồi mới {@link #markPaid} / {@link #markPaymentCancelled}; {@link #markPaid} khóa tiếp {@code orders} →
 * {@code payment_transactions} → {@code stock_reservations} → {@code stock_lots}.
 */
public interface OnlineOrderApi {

    /**
     * Đơn như payment cần để tạo / ghi nhận giao dịch, đọc dưới khóa. {@code amount} = tiền hàng đã chụp lúc đặt
     * (BR-BH-03) + phí vận chuyển của đơn (BR-TG-06).
     */
    record PaymentTarget(Long onlineOrderId, String code, Long orderId, Long customerId, Long branchId,
            OnlineOrderStatus status, long amount, Instant paymentDueAt, OnlinePaymentMethod paymentMethod) {
        public PaymentTarget(Long onlineOrderId, String code, Long orderId, Long customerId, Long branchId,
                OnlineOrderStatus status, long amount, Instant paymentDueAt) {
            this(onlineOrderId, code, orderId, customerId, branchId, status, amount, paymentDueAt,
                    OnlinePaymentMethod.ONLINE);
        }
    }

    /**
     * Chủ đơn ({@code customer_id}) đọc <b>không khóa</b>, để payment trả 404 cho đơn không có / của khách khác trước
     * mọi khóa (ADR-0006, như {@code MyOnlineOrderService.lockOwn}). Rỗng khi đơn không tồn tại.
     */
    java.util.Optional<Long> findCustomerId(Long onlineOrderId);

    /**
     * Khóa dòng {@code online_orders} ({@code FOR NO KEY UPDATE}, khóa đầu tiên của mọi ghi lên đơn) rồi đọc đơn dưới
     * khóa. Đơn không tồn tại → 404.
     */
    PaymentTarget lockForPayment(Long onlineOrderId);

    /**
     * Như {@link #lockForPayment} cho job ST11 (docs/adr/0161 D9): {@code FOR NO KEY UPDATE SKIP LOCKED}; rỗng khi đơn
     * đang bị luồng khác giữ khóa (job bỏ qua, lượt sau làm). Đơn không tồn tại → 404.
     */
    java.util.Optional<PaymentTarget> tryLockForPayment(Long onlineOrderId);

    /**
     * Giao dịch#2 → Đơn hàng online#2 (08 §B, §C): cổng báo thành công, số tiền khớp. Bên gọi đã gọi
     * {@link #lockForPayment} và thấy đơn {@code PENDING_PAYMENT}. Trong cùng transaction: Order → {@code PAID}
     * (Order#12) → giao dịch {@code transactionCode} → {@code SUCCEEDED} → xuất kho FEFO từ phần giữ → đơn → {@code PAID}
     * → thông báo khách → audit (BR-QT-15). Đơn đã {@code PAID} thì không đổi gì; đơn ở trạng thái khác là 409.
     */
    void markPaid(Long onlineOrderId, String transactionCode, String gatewayTxnId);

    /**
     * ADR-0137 D3: cổng báo khách hủy / thanh toán thất bại. Đơn <b>vẫn</b> {@code PENDING_PAYMENT} (khách thử lại bằng
     * giao dịch mới tới {@code payment_due_at}); không đổi trạng thái, chỉ ghi outbox {@code PAYMENT_FAILED} (EMAIL) và
     * {@code PAYMENT_FAILED_APP} (IN_APP). Đơn không còn {@code PENDING_PAYMENT} thì không gửi gì.
     */
    void markPaymentCancelled(Long onlineOrderId);
}
