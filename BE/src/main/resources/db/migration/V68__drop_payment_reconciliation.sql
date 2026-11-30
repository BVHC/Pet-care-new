-- =============================================================================
-- V68 — Gỡ đối soát cổng thanh toán khỏi DB (docs/adr/0162; bỏ ST14, BR-TG-10, payment-v1 #4–#6).
--
--   * V45 đã áp dụng nên không sửa, chỉ gỡ ở đây (cùng khuôn V51 bỏ khiếu nại, V66 bỏ trả hàng).
--   * Bỏ reconciliation_items rồi payment_reconciliations: FK duy nhất trỏ vào payment_reconciliations là FK của
--     reconciliation_items; hai bảng chỉ trỏ ra (payment_transactions, accounts). Không còn mã Java nào đọc / ghi.
--   * Index của hai bảng (V45) đi theo DROP TABLE. Không có khóa [CFG] hay mẫu thông báo nào của ST14.
--   * V65 giữ cho ADR-0153 (trigger khóa bệnh án, chưa commit lúc viết file này).
-- =============================================================================

DROP TABLE reconciliation_items;
DROP TABLE payment_reconciliations;
