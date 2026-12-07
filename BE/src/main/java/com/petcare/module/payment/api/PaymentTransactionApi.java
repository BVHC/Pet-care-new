package com.petcare.module.payment.api;

/**
 * Owner: payment (TG online) · BE-2. Caller: shop (task 125 khách hủy, task 126 ST10 quá hạn, UC63 {@code markPaid}). Giao dịch#5 (08 §B
 * FSM #15): giao dịch {@code PENDING} của một đơn online chuyển {@code CANCELLED} khi đơn bị hủy. Cổng VNPay không hủy
 * được phiên chưa thanh toán (08 §C), nên chỉ đổi trạng thái giao dịch nội bộ. Cả hai method {@code MANDATORY}; bên gọi
 * đã khóa {@code online_orders} và Order của đơn (thứ tự khóa ADR-0145).
 */
public interface PaymentTransactionApi {

    /**
     * Giao dịch#5: một câu UPDATE {@code PENDING} → {@code CANCELLED} cho mọi giao dịch {@code PENDING} của
     * {@code onlineOrderId} ({@code online_orders.id}); trả số giao dịch đã hủy. Idempotent: không còn giao dịch
     * {@code PENDING} thì trả 0 và không ghi gì.
     */
    int cancelPendingForOnlineOrder(Long onlineOrderId);

    /** Đơn đã có giao dịch {@code SUCCEEDED}: khách không tự hủy được ở {@code PENDING_PAYMENT} (Đơn hàng online#3). Chỉ đọc. */
    boolean hasSucceededForOnlineOrder(Long onlineOrderId);

    /**
     * Đơn còn giao dịch {@code PENDING} (chờ cổng / ST11 kết luận): ST10 không hủy đơn lúc này để tiền về muộn không bị
     * mất dấu (docs/adr/0161 D4). Chỉ đọc; bên gọi đã khóa {@code online_orders}.
     */
    boolean hasPendingForOnlineOrder(Long onlineOrderId);

    /**
     * Giao dịch#2 (UC63, docs/adr/0159; caller: shop {@code OnlineOrderApi.markPaid} sau khi khóa Order, và payment khi
     * tiền về cho đơn đã hủy): {@code PENDING} → {@code SUCCEEDED}, ghi {@code paid_at} và {@code gateway_txn_id}. UPDATE
     * có điều kiện {@code status = 'PENDING'} phải trúng đúng một dòng; không trúng là lỗi của bên gọi
     * ({@link IllegalStateException}), vì bên gọi đã đọc giao dịch {@code PENDING} dưới khóa {@code online_orders}.
     */
    void markSucceeded(String transactionCode, String gatewayTxnId, java.time.Instant paidAt);

    /**
     * Dự phòng lễ tân duyệt tay cho đơn VietQR (ADR-0175): nếu đơn đã có giao dịch {@code PENDING} thì chuyển sang
     * {@code SUCCEEDED}; chưa có thì tạo giao dịch {@code VIETQR} đã {@code SUCCEEDED} để tránh lệch khóa với webhook.
     * Trả về mã giao dịch ({@code TT...}). Bên gọi đã khóa {@code online_orders} và {@code orders}.
     */
    String confirmManualVietQr(Long onlineOrderId, long amount, String gatewayTxnId, java.time.Instant paidAt);
}
