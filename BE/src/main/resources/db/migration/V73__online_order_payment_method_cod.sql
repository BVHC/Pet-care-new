-- =============================================================================
-- V73 — Hỗ trợ thanh toán khi nhận hàng (COD) cho đơn online (docs/adr/0174):
--
--   * online_orders.payment_method: 'ONLINE' (mặc định, giữ nguyên dữ liệu cũ) | 'COD'.
--   * Thay ck_online_orders_paid_at: đơn COD tạo ở PROCESSING với paid_at IS NULL;
--     chỉ khi DELIVERED / COMPLETED mới có paid_at (lễ tân thu hộ khi giao);
--     CANCELLED của COD không bao giờ có paid_at (vì chỉ hủy được ở PROCESSING).
-- =============================================================================

ALTER TABLE online_orders
    ADD COLUMN payment_method VARCHAR(30) NOT NULL DEFAULT 'ONLINE';

ALTER TABLE online_orders
    ADD CONSTRAINT ck_online_orders_payment_method CHECK (payment_method IN ('ONLINE', 'COD'));

ALTER TABLE online_orders
    DROP CONSTRAINT ck_online_orders_paid_at;

ALTER TABLE online_orders
    ADD CONSTRAINT ck_online_orders_paid_at CHECK (
        payment_method NOT IN ('ONLINE', 'COD')
        OR (payment_method = 'ONLINE' AND (
            (status IN ('PAID', 'PROCESSING', 'SHIPPED', 'DELIVERY_FAILED', 'DELIVERED', 'COMPLETED') AND paid_at IS NOT NULL)
            OR (status = 'PENDING_PAYMENT' AND paid_at IS NULL)
            OR status = 'CANCELLED'))
        OR (payment_method = 'COD' AND (
            (status IN ('PROCESSING', 'SHIPPED', 'DELIVERY_FAILED') AND paid_at IS NULL)
            OR (status IN ('DELIVERED', 'COMPLETED') AND paid_at IS NOT NULL)
            OR (status = 'CANCELLED' AND paid_at IS NULL)))
    );

