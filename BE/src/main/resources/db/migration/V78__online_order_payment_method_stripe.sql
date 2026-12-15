-- =============================================================================
-- V78 — Hỗ trợ thanh toán Stripe song song với VNPay / VietQR / COD cho đơn online:
--
--   * online_orders.payment_method: thêm 'STRIPE' ('ONLINE' | 'VIETQR' | 'STRIPE' | 'COD').
--   * Cập nhật ck_online_orders_paid_at: đơn STRIPE dùng cùng quy tắc trả trước như 'ONLINE' và 'VIETQR'
--     (tạo ở PENDING_PAYMENT với paid_at IS NULL; PAID..COMPLETED có paid_at IS NOT NULL).
-- =============================================================================

ALTER TABLE online_orders
    DROP CONSTRAINT ck_online_orders_payment_method;

ALTER TABLE online_orders
    ADD CONSTRAINT ck_online_orders_payment_method CHECK (payment_method IN ('ONLINE', 'VIETQR', 'STRIPE', 'COD'));

ALTER TABLE online_orders
    DROP CONSTRAINT ck_online_orders_paid_at;

ALTER TABLE online_orders
    ADD CONSTRAINT ck_online_orders_paid_at CHECK (
        payment_method NOT IN ('ONLINE', 'VIETQR', 'STRIPE', 'COD')
        OR (payment_method IN ('ONLINE', 'VIETQR', 'STRIPE') AND (
            (status IN ('PAID', 'PROCESSING', 'SHIPPED', 'DELIVERY_FAILED', 'DELIVERED', 'COMPLETED') AND paid_at IS NOT NULL)
            OR (status = 'PENDING_PAYMENT' AND paid_at IS NULL)
            OR status = 'CANCELLED'))
        OR (payment_method = 'COD' AND (
            (status IN ('PROCESSING', 'SHIPPED', 'DELIVERY_FAILED') AND paid_at IS NULL)
            OR (status IN ('DELIVERED', 'COMPLETED') AND paid_at IS NOT NULL)
            OR (status = 'CANCELLED' AND paid_at IS NULL)))
    );
