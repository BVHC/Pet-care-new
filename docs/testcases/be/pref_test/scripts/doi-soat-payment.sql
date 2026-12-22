-- Đối soát sau khi đo module payment (payment.md §5). Mỗi dòng: tên kiểm tra | số bản ghi lệch. Mọi số phải bằng 0.
-- Bỏ qua dữ liệu seed (mã PF…): đơn seed không có giao dịch online và không ghi stock_movements.

-- 1. Đơn quầy đã trả: tổng tiền các đơn của một phiếu = số tiền phiếu; không có phiếu thu không gắn đơn nào
SELECT '1a. phieu thu lech tong tien don', count(*) FROM (
    SELECT p.id FROM payments p LEFT JOIN orders o ON o.payment_id = p.id AND o.status = 'PAID'
    WHERE p.code NOT LIKE 'PF%'
    GROUP BY p.id, p.amount HAVING coalesce(sum(o.total_amount), -1) <> p.amount) x;
SELECT '1b. don PAID lech tong cac dong', count(*) FROM (
    SELECT o.id FROM orders o LEFT JOIN order_lines l ON l.order_id = o.id
    WHERE o.status = 'PAID' AND o.code NOT LIKE 'PF%'
    GROUP BY o.id, o.total_amount HAVING coalesce(sum(l.line_total), 0) <> o.total_amount) x;

-- 2. Đơn online VietQR đã trả có đúng một giao dịch SUCCEEDED, khớp tiền hàng + phí giao; và chiều ngược lại
SELECT '2a. don online da tra khong khop giao dich', count(*) FROM (
    SELECT oo.id FROM online_orders oo JOIN orders o ON o.id = oo.order_id
    LEFT JOIN payment_transactions t ON t.online_order_id = oo.id AND t.status = 'SUCCEEDED'
    WHERE oo.payment_method = 'VIETQR' AND oo.paid_at IS NOT NULL AND oo.code NOT LIKE 'PF%'
    GROUP BY oo.id, o.total_amount, oo.shipping_fee
    HAVING count(t.id) <> 1 OR coalesce(sum(t.amount), 0) <> o.total_amount + oo.shipping_fee) x;
SELECT '2b. giao dich SUCCEEDED ma don chua tra', count(*)
FROM payment_transactions t JOIN online_orders oo ON oo.id = t.online_order_id
WHERE t.status = 'SUCCEEDED' AND oo.paid_at IS NULL;

-- 3. Số lượng xuất kho của từng đơn đã trả = số lượng đã bán; không lô nào âm
SELECT '3a. don xuat kho lech so luong ban', count(*) FROM (
    SELECT o.id,
           (SELECT coalesce(sum(l.quantity), 0) FROM order_lines l
            WHERE l.order_id = o.id AND l.line_type IN ('GOODS', 'DRUG')) AS sold,
           (SELECT coalesce(-sum(m.quantity_delta), 0) FROM stock_movements m
            WHERE m.source_type = 'orders' AND m.source_id = o.id) AS issued
    FROM orders o WHERE o.status = 'PAID' AND o.code NOT LIKE 'PF%') x WHERE sold <> issued;
SELECT '3b. xuat kho cho don chua tra', count(*)
FROM stock_movements m JOIN orders o ON o.id = m.source_id
WHERE m.source_type = 'orders' AND o.status <> 'PAID';
SELECT '3c. lo ton am', count(*) FROM stock_lots WHERE quantity < 0;

-- 4. Không còn hàng giữ cho đơn online đã thanh toán
SELECT '4. con HELD cua don da tra', count(*)
FROM stock_reservations r JOIN online_orders oo ON oo.id = r.online_order_id
WHERE r.status = 'HELD' AND oo.paid_at IS NOT NULL;
