-- =============================================================================
-- V74 — Hỗ trợ thanh toán chuyển khoản VietQR cho đơn online (docs/adr/0175):
--
--   * online_orders.payment_method: thêm 'VIETQR' ('ONLINE' | 'VIETQR' | 'COD').
--   * Cập nhật ck_online_orders_paid_at: đơn VIETQR dùng cùng quy tắc trả trước như 'ONLINE'
--     (tạo ở PENDING_PAYMENT với paid_at IS NULL; PAID..COMPLETED có paid_at IS NOT NULL).
-- =============================================================================

ALTER TABLE online_orders
    DROP CONSTRAINT ck_online_orders_payment_method;

ALTER TABLE online_orders
    ADD CONSTRAINT ck_online_orders_payment_method CHECK (payment_method IN ('ONLINE', 'VIETQR', 'COD'));

ALTER TABLE online_orders
    DROP CONSTRAINT ck_online_orders_paid_at;

ALTER TABLE online_orders
    ADD CONSTRAINT ck_online_orders_paid_at CHECK (
        payment_method NOT IN ('ONLINE', 'VIETQR', 'COD')
        OR (payment_method IN ('ONLINE', 'VIETQR') AND (
            (status IN ('PAID', 'PROCESSING', 'SHIPPED', 'DELIVERY_FAILED', 'DELIVERED', 'COMPLETED') AND paid_at IS NOT NULL)
            OR (status = 'PENDING_PAYMENT' AND paid_at IS NULL)
            OR status = 'CANCELLED'))
        OR (payment_method = 'COD' AND (
            (status IN ('PROCESSING', 'SHIPPED', 'DELIVERY_FAILED') AND paid_at IS NULL)
            OR (status IN ('DELIVERED', 'COMPLETED') AND paid_at IS NOT NULL)
            OR (status = 'CANCELLED' AND paid_at IS NULL)))
    );

