#!/usr/bin/env python3
"""Dữ liệu và token cho 9 kịch bản pref_test (scenarioes/00-tong-quan.md §4, §5).

Dùng lại BE/scripts/perf/seed_perf.py (stack `petcare-perf`), rồi thêm: SUPER_MANAGER, chuồng, mũi tiêm bắt buộc khi lưu
trú, đặt chỗ cũ, địa chỉ, phí giao, đơn online cũ, bài viết, bình luận, feedback, lịch hẹn hôm nay / ngày mai.

    python seed_pref.py                      # DB trắng: seed; sau đó xuất id và tạo token nếu token cũ không dùng được
    python seed_pref.py --force-tokens       # luôn đăng nhập lại
    python seed_pref.py --doi-soat out.txt   # đối soát sau khi đo module payment, mã thoát 3 nếu có lệch

Ghi data/pref-ids.json và data/tokens.json (gitignore). Chỉ dùng thư viện chuẩn.
"""

import argparse
import json
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[4]
sys.path.insert(0, str(ROOT / "BE" / "scripts" / "perf"))
import seed_perf as base  # noqa: E402

DATA = HERE / "data"
SUPER_MANAGER = "quanlychuoi@perf.local"
ACCESS_TTL_MINUTES = 720
TOKEN_MAX_AGE = timedelta(hours=10)

# Số lượng theo 00-tong-quan §5
SIZE = argparse.Namespace(branches=5, customers=600, walkins=5000, products=1030, history=20000, history_days=180)
base.RECEPTIONISTS = 20
KENNELS = 100          # mỗi loài, mỗi chi nhánh
OLD_BOOKINGS = 2000
OLD_ONLINE_ORDERS = 5000
CATEGORIES, ARTICLES, COMMENTS_PER_ARTICLE = 8, 200, 20
OLD_FEEDBACKS = 2000
UPCOMING = 100         # lịch hẹn mỗi chi nhánh cho hôm nay, và cho ngày mai


def base_sql():
    """SQL gốc cắt SKU còn 3 chữ số (`lpad(k, 3)`): từ 1 000 mặt hàng trở lên thì trùng SKU, nên nới thành 4."""
    query = base.seed_sql(SIZE)
    old, new = "'PF-GDS-' || lpad(k::text, 3, '0')", "'PF-GDS-' || lpad(k::text, 4, '0')"
    if query.count(old) != 1:
        raise RuntimeError("seed_perf.py đã đổi cách sinh SKU hàng: kiểm lại base_sql()")
    return query.replace(old, new)


def extra_sql():
    return f"""
BEGIN;
SET LOCAL TIME ZONE 'Asia/Ho_Chi_Minh';

-- ---------------------------------------------------------------- bảng tạm dùng chung
CREATE TEMP TABLE br AS
SELECT row_number() OVER (ORDER BY id) AS i, id FROM branches WHERE name LIKE '{base.BRANCH_PREFIX}%';
CREATE TEMP TABLE staff1 AS
SELECT sp.branch_id, min(a.id) FILTER (WHERE a.role = 'RECEPTIONIST') AS rec, min(a.id) FILTER (WHERE a.role = 'VET') AS vet
FROM staff_profiles sp JOIN accounts a ON a.id = sp.account_id WHERE sp.branch_id IS NOT NULL GROUP BY sp.branch_id;
-- Ca đã đóng của lịch sử khám: phiếu thu cũ gắn vào đây. rn = 1 là ca cũ nhất
CREATE TEMP TABLE sh AS
SELECT cs.id, cs.branch_id, cs.business_date AS day, cs.cashier_id,
       row_number() OVER (PARTITION BY cs.branch_id ORDER BY cs.business_date) AS rn,
       count(*) OVER (PARTITION BY cs.branch_id) AS cnt
FROM cashier_shifts cs WHERE cs.status = 'CLOSED';
-- Khách có tài khoản, n = số trong kh####
CREATE TEMP TABLE kh AS
SELECT row_number() OVER (ORDER BY a.email) AS n, cu.id, cu.account_id, cu.full_name, cu.phone
FROM customers cu JOIN accounts a ON a.id = cu.account_id WHERE a.email LIKE 'kh%@perf.local';
CREATE TEMP TABLE goods AS
SELECT row_number() OVER (ORDER BY id) AS i, id, name, price FROM products WHERE sku LIKE 'PF-GDS-%';

-- ---------------------------------------------------------------- SUPER_MANAGER
INSERT INTO accounts (email, phone, password_hash, role, status)
VALUES ('{SUPER_MANAGER}', '0900000001', '{base.PASSWORD_HASH}', 'SUPER_MANAGER', 'ACTIVE');
INSERT INTO staff_profiles (account_id, full_name, branch_id)
SELECT id, 'Quản lý chuỗi Perf', NULL FROM accounts WHERE email = '{SUPER_MANAGER}';
CREATE TEMP TABLE boss AS SELECT id FROM accounts WHERE email = '{SUPER_MANAGER}';

-- ---------------------------------------------------------------- loại chuồng và chuồng
INSERT INTO services (name, service_group, medical_type, price, price_is_from, description) VALUES
    ('Perf · Chuồng chó', 'BOARDING', NULL, 150000, false, 'Loại chuồng đo tải'),
    ('Perf · Chuồng mèo', 'BOARDING', NULL, 120000, false, 'Loại chuồng đo tải');
INSERT INTO kennel_types (service_id, species, max_weight_kg)
SELECT id, CASE name WHEN 'Perf · Chuồng chó' THEN 'DOG' ELSE 'CAT' END, CASE name WHEN 'Perf · Chuồng chó' THEN 40 ELSE 10 END
FROM services WHERE name LIKE 'Perf · Chuồng%';
INSERT INTO branch_services (branch_id, service_id, is_enabled)
SELECT br.id, s.id, true FROM br, services s WHERE s.name LIKE 'Perf · Chuồng%';
INSERT INTO kennels (branch_id, kennel_type_id, code, status)
SELECT br.id, kt.service_id, CASE kt.species WHEN 'DOG' THEN 'CHO-' ELSE 'MEO-' END || lpad(k::text, 3, '0'), 'AVAILABLE'
FROM br, kennel_types kt, generate_series(1, {KENNELS}) k;
CREATE TEMP TABLE kn AS
SELECT k.id, k.branch_id, kt.service_id AS type_id, kt.species, s.name AS type_name, s.price,
       row_number() OVER (PARTITION BY k.branch_id, kt.species ORDER BY k.code) AS rn
FROM kennels k JOIN kennel_types kt ON kt.service_id = k.kennel_type_id JOIN services s ON s.id = kt.service_id;

-- ---------------------------------------------------------------- mũi bắt buộc khi lưu trú (BR-LT-05), còn hạn
CREATE TEMP TABLE req AS
SELECT vt.id AS type_id, (SELECT min(p.id) FROM products p WHERE p.vaccine_type_id = vt.id) AS product_id,
       (SELECT vp.id FROM vaccination_protocols vp WHERE vp.vaccine_type_id = vt.id AND vp.dose_number = 2) AS protocol_id
FROM vaccine_types vt WHERE vt.name = 'Perf · Dại';
UPDATE vaccination_protocols SET required_for_boarding = true WHERE vaccine_type_id = (SELECT type_id FROM req);

-- Một lượt tiêm đã trả tiền cho mỗi thú chó của khách có tài khoản, ở ca gần nhất cách nay ≥ 30 ngày
CREATE TEMP TABLE vac AS
SELECT x.g, 'PFW' || lpad(x.g::text, 8, '0') AS code, x.pet_id, x.customer_id, br.id AS branch_id, st.rec, st.vet, d.id AS shift_id,
       d.day, d.day + time '10:00' AS at, sv.id AS service_id, sv.name AS service_name, sv.price AS service_price,
       p.id AS product_id, p.name AS product_name, p.price AS product_price, l.id AS lot_id
FROM (SELECT row_number() OVER (ORDER BY p.id) AS g, p.id AS pet_id, p.customer_id
      FROM pets p JOIN kh ON kh.id = p.customer_id WHERE p.species = 'DOG') x
JOIN br ON br.i = 1 + x.g % {SIZE.branches}
JOIN staff1 st ON st.branch_id = br.id
CROSS JOIN LATERAL (SELECT sh.id, sh.day FROM sh WHERE sh.branch_id = br.id AND sh.day <= current_date - 30
                    ORDER BY sh.day DESC LIMIT 1) d
JOIN services sv ON sv.name = 'Perf · Tiêm phòng'
JOIN products p ON p.id = (SELECT product_id FROM req)
JOIN inventory_items ii ON ii.branch_id = br.id AND ii.product_id = p.id
JOIN stock_lots l ON l.inventory_item_id = ii.id AND l.lot_number = 'PF-' || ii.id || '-A';

INSERT INTO visits (code, branch_id, customer_id, pet_id, service_group, status, priority_class, queue_sort_key, assignee_id,
                    checked_in_by, checked_in_at, called_at, completed_at, created_at, updated_at)
SELECT code, branch_id, customer_id, pet_id, 'MEDICAL', 'COMPLETED', 'WALK_IN', at, vet, rec, at, at + interval '5 minutes',
       at + interval '20 minutes', at, at + interval '20 minutes' FROM vac;
INSERT INTO medical_records (visit_id, examination, last_edited_by, locked_at, created_at, updated_at)
SELECT v.id, 'Đủ điều kiện tiêm', c.vet, c.at + interval '20 minutes', c.at, c.at + interval '20 minutes'
FROM vac c JOIN visits v ON v.code = c.code;
INSERT INTO payments (code, branch_id, customer_id, cashier_shift_id, method, amount, received_by, paid_at, created_at, updated_at)
SELECT code, branch_id, customer_id, shift_id, 'CASH', service_price + product_price, rec, at + interval '25 minutes',
       at + interval '25 minutes', at + interval '25 minutes' FROM vac;
INSERT INTO orders (code, source, customer_id, branch_id, visit_id, payment_id, status, total_amount, created_by, pending_at,
                    paid_at, created_at, updated_at)
SELECT c.code, 'VISIT', c.customer_id, c.branch_id, v.id, p.id, 'PAID', p.amount, c.rec, v.completed_at, p.paid_at, c.at, p.paid_at
FROM vac c JOIN visits v ON v.code = c.code JOIN payments p ON p.code = c.code;
INSERT INTO order_lines (order_id, line_type, service_id, description, quantity, unit_price, line_total, is_auto_generated,
                         added_by, owner_account_id, created_at, updated_at)
SELECT o.id, 'SERVICE', c.service_id, c.service_name, 1, c.service_price, c.service_price, true, c.rec, c.rec, c.at, c.at
FROM vac c JOIN orders o ON o.code = c.code;
INSERT INTO order_lines (order_id, line_type, product_id, description, quantity, unit_price, line_total, is_auto_generated,
                         added_by, owner_account_id, created_at, updated_at)
SELECT o.id, 'VACCINE', c.product_id, c.product_name, 1, c.product_price, c.product_price, true, c.vet, c.vet, c.at, c.at
FROM vac c JOIN orders o ON o.code = c.code;
INSERT INTO vaccinations (pet_id, vaccine_type_id, visit_id, branch_id, administered_on, protocol_id, dose_number, product_id,
                          stock_lot_id, order_line_id, next_due_date, recorded_by, created_at, updated_at)
SELECT c.pet_id, req.type_id, o.visit_id, c.branch_id, c.day, req.protocol_id, 2, c.product_id, c.lot_id, ol.id, c.day + 365,
       c.vet, c.at, c.at
FROM vac c CROSS JOIN req JOIN orders o ON o.code = c.code JOIN order_lines ol ON ol.order_id = o.id AND ol.line_type = 'VACCINE';

-- ---------------------------------------------------------------- đặt chỗ cũ: 70 % đã trả, 30 % đã hủy
CREATE TEMP TABLE pt AS
SELECT row_number() OVER (ORDER BY (kh.id IS NULL), p.id) AS i, p.id, p.customer_id, p.species, kh.id IS NOT NULL AS own
FROM pets p LEFT JOIN kh ON kh.id = p.customer_id;
CREATE TEMP TABLE bk AS
SELECT g, 'PFB' || lpad(g::text, 8, '0') AS code, pt.id AS pet_id, pt.customer_id, br.id AS branch_id, st.rec, sh.id AS shift_id,
       kn.id AS kennel_id, kn.type_id, kn.type_name, kn.price, 1 + g % 4 AS nights, sh.day AS out_day,
       sh.day - (1 + g % 4)::int AS in_day, g % 10 < 7 AS done
FROM generate_series(1, {OLD_BOOKINGS}) g
-- lượt chẵn: thú của khách có tài khoản; lượt lẻ: thú của khách tại quầy
JOIN pt ON pt.i = CASE WHEN g % 2 = 0 THEN 1 + (g / 2) % (SELECT count(*) FROM pt WHERE own)
                       ELSE (SELECT count(*) FROM pt WHERE own) + 1 + (g::bigint * 7919) % (SELECT count(*) FROM pt WHERE NOT own) END
JOIN br ON br.i = 1 + g % {SIZE.branches}
JOIN staff1 st ON st.branch_id = br.id
JOIN sh ON sh.branch_id = br.id AND sh.rn = 1 + (g / {SIZE.branches}) % sh.cnt
JOIN kn ON kn.branch_id = br.id AND kn.species = pt.species AND kn.rn = 1 + (g / {SIZE.branches}) % {KENNELS};

INSERT INTO boarding_bookings (code, customer_id, pet_id, branch_id, kennel_type_id, kennel_id, check_in_date, check_out_date,
                               actual_check_in_at, actual_check_out_at, nightly_price, status, end_reason, channel, booked_by,
                               cancel_source, cancel_reason, created_at, updated_at)
SELECT code, customer_id, pet_id, branch_id, type_id, CASE WHEN done THEN kennel_id END, in_day, out_day,
       CASE WHEN done THEN in_day + time '09:00' END, CASE WHEN done THEN out_day + time '10:00' END, price,
       CASE WHEN done THEN 'CHECKED_OUT' ELSE 'CANCELLED' END, CASE WHEN done THEN 'RETURNED' END, 'COUNTER', rec,
       CASE WHEN NOT done THEN 'STAFF' END, CASE WHEN NOT done THEN 'Khách đổi ý' END, in_day - 3 + time '09:00',
       CASE WHEN done THEN out_day + time '10:00' ELSE in_day - 2 + time '09:00' END
FROM bk;
INSERT INTO weight_records (pet_id, weight_kg, source, boarding_booking_id, recorded_by, measured_at, created_at)
SELECT bk.pet_id, 4.5, 'INTAKE', b.id, bk.rec, b.actual_check_in_at, b.actual_check_in_at
FROM bk JOIN boarding_bookings b ON b.code = bk.code WHERE bk.done;
INSERT INTO boarding_check_ins (boarding_booking_id, weight_record_id, health_condition, emergency_phone, received_by, received_at)
SELECT b.id, w.id, 'Khỏe mạnh', '0912345678', bk.rec, b.actual_check_in_at
FROM bk JOIN boarding_bookings b ON b.code = bk.code JOIN weight_records w ON w.boarding_booking_id = b.id;
INSERT INTO payments (code, branch_id, customer_id, cashier_shift_id, method, amount, received_by, paid_at, created_at, updated_at)
SELECT code, branch_id, customer_id, shift_id, 'CASH', price * nights, rec, out_day + time '09:50', out_day + time '09:50',
       out_day + time '09:50' FROM bk WHERE done;
INSERT INTO orders (code, source, customer_id, branch_id, boarding_booking_id, payment_id, status, total_amount, created_by,
                    pending_at, paid_at, created_at, updated_at)
SELECT bk.code, 'BOARDING', bk.customer_id, bk.branch_id, b.id, p.id, 'PAID', p.amount, bk.rec, bk.out_day + time '09:40',
       p.paid_at, bk.out_day + time '09:40', p.paid_at
FROM bk JOIN boarding_bookings b ON b.code = bk.code JOIN payments p ON p.code = bk.code WHERE bk.done;
INSERT INTO order_lines (order_id, line_type, service_id, description, quantity, unit_price, line_total, is_auto_generated,
                         added_by, owner_account_id)
SELECT o.id, 'BOARDING', bk.type_id, bk.type_name, bk.nights, bk.price, bk.price * bk.nights, true, bk.rec, bk.rec
FROM bk JOIN orders o ON o.code = bk.code WHERE bk.done;

-- ---------------------------------------------------------------- địa chỉ, phí giao
INSERT INTO addresses (customer_id, receiver_name, receiver_phone, address_line, ward, province, is_default)
SELECT id, full_name, phone, n || ' Đường Đo Tải', 'Phường Perf', 'Hà Nội', true FROM kh;
UPDATE shipping_fee_configs SET base_fee = 30000, free_threshold = 500000, updated_by = (SELECT id FROM boss), updated_at = now()
WHERE id = 1;

-- ---------------------------------------------------------------- đơn online cũ (VietQR), 2 dòng hàng / đơn
CREATE TEMP TABLE oo AS
SELECT x.*, 'PFN' || lpad(x.g::text, 8, '0') AS code, kh.id AS customer_id, kh.account_id, kh.full_name, kh.phone, br.id AS branch_id,
       a.id AS p1, a.name AS n1, a.price AS u1, 1 + x.g % 3 AS q1, b.id AS p2, b.name AS n2, b.price AS u2, 1 + x.g % 2 AS q2,
       a.price * (1 + x.g % 3) + b.price * (1 + x.g % 2) AS total
FROM (SELECT g,
             CASE WHEN g % 20 < 14 THEN 'COMPLETED' WHEN g % 20 < 16 THEN 'DELIVERED' WHEN g % 20 < 17 THEN 'SHIPPED'
                  ELSE 'CANCELLED' END AS status,
             -- DELIVERED / SHIPPED để gần đây: ST12 tự kết thúc đơn đã giao quá 7 ngày
             now() - CASE WHEN g % 20 IN (14, 15, 16) THEN interval '3 days' ELSE (10 + g % 150) * interval '1 day' END AS at
      FROM generate_series(1, {OLD_ONLINE_ORDERS}) g) x
-- + g / 600: nếu không, mỗi khách chỉ có đơn cùng một trạng thái
JOIN kh ON kh.n = 1 + (x.g + x.g / {SIZE.customers}) % {SIZE.customers}
JOIN br ON br.i = 1 + (x.g / 20) % {SIZE.branches}
JOIN goods a ON a.i = 1 + x.g % (SELECT count(*) FROM goods)
JOIN goods b ON b.i = 1 + (x.g + 500) % (SELECT count(*) FROM goods);

INSERT INTO orders (code, source, customer_id, branch_id, status, total_amount, created_by, pending_at, paid_at, cancelled_at,
                    cancelled_by, cancel_type, cancel_reason, created_at, updated_at)
SELECT code, 'ONLINE', customer_id, branch_id, CASE WHEN status = 'CANCELLED' THEN 'CANCELLED' ELSE 'PAID' END, total, account_id, at,
       CASE WHEN status <> 'CANCELLED' THEN at + interval '10 minutes' END,
       CASE WHEN status = 'CANCELLED' THEN at + interval '1 hour' END, CASE WHEN status = 'CANCELLED' THEN account_id END,
       CASE WHEN status = 'CANCELLED' THEN 'ONLINE_CUSTOMER' END, CASE WHEN status = 'CANCELLED' THEN 'Khách đổi ý' END, at,
       at + interval '1 hour'
FROM oo;
INSERT INTO order_lines (order_id, line_type, product_id, description, quantity, unit_price, line_total, added_by, owner_account_id,
                         created_at, updated_at)
SELECT o.id, 'GOODS', l.product_id, l.name, l.qty, l.price, l.qty * l.price, oo.account_id, oo.account_id, oo.at, oo.at
FROM oo JOIN orders o ON o.code = oo.code
CROSS JOIN LATERAL (VALUES (oo.p1, oo.n1, oo.q1, oo.u1), (oo.p2, oo.n2, oo.q2, oo.u2)) AS l(product_id, name, qty, price);
INSERT INTO online_orders (code, order_id, customer_id, branch_id, status, payment_method, receiver_name, receiver_phone, ship_address,
                           shipping_fee, carrier, tracking_code, payment_due_at, paid_at, shipped_at, delivered_at, completed_at,
                           cancelled_at, cancel_reason, cancelled_by, created_at, updated_at)
SELECT oo.code, o.id, oo.customer_id, oo.branch_id, oo.status, 'VIETQR', oo.full_name, oo.phone, 'Đường Đo Tải, Phường Perf, Hà Nội',
       CASE WHEN oo.total >= 500000 THEN 0 ELSE 30000 END,
       CASE WHEN oo.status <> 'CANCELLED' THEN 'Giao hàng Perf' END, CASE WHEN oo.status <> 'CANCELLED' THEN oo.code END,
       oo.at + interval '24 hours', o.paid_at, CASE WHEN oo.status <> 'CANCELLED' THEN oo.at + interval '1 day' END,
       CASE WHEN oo.status IN ('DELIVERED', 'COMPLETED') THEN oo.at + interval '2 days' END,
       CASE WHEN oo.status = 'COMPLETED' THEN oo.at + interval '60 hours' END,
       o.cancelled_at, o.cancel_reason, o.cancelled_by, oo.at,
       least(now(), oo.at + interval '60 hours')
FROM oo JOIN orders o ON o.code = oo.code;
INSERT INTO stock_reservations (online_order_id, branch_id, product_id, quantity, status, created_at, updated_at)
SELECT n.id, n.branch_id, l.product_id, l.quantity, CASE WHEN n.status = 'CANCELLED' THEN 'RELEASED' ELSE 'CONSUMED' END,
       n.created_at, n.updated_at
FROM online_orders n JOIN order_lines l ON l.order_id = n.order_id WHERE n.code LIKE 'PFN%';

-- ---------------------------------------------------------------- bài viết, bình luận, trang tĩnh, feedback
INSERT INTO article_categories (name, slug)
SELECT 'Perf · Chuyên mục ' || i, 'perf-chuyen-muc-' || i FROM generate_series(1, {CATEGORIES}) i;
CREATE TEMP TABLE ac AS
SELECT row_number() OVER (ORDER BY id) AS i, id FROM article_categories WHERE slug LIKE 'perf-%';
INSERT INTO articles (category_id, title, slug, summary, content, author_display_name, status, first_published_at, created_by,
                      created_at, updated_at)
SELECT ac.id, 'Chăm sóc thú cưng đúng cách, phần ' || g, 'perf-bai-viet-' || lpad(g::text, 3, '0'),
       'Tóm tắt bài viết đo tải số ' || g || ': những điều chủ nuôi nên biết về dinh dưỡng, tiêm phòng và vận động.',
       repeat('<p>Chó và mèo cần được khám định kỳ, tiêm phòng đúng lịch và ăn theo khẩu phần phù hợp với cân nặng. '
              || 'Khi thấy thú bỏ ăn, nôn hoặc mệt mỏi kéo dài, chủ nuôi nên đưa đến phòng khám sớm.</p>', 25),
       'Phòng khám Perf', 'PUBLISHED', now() - g * interval '12 hours', boss.id, now() - g * interval '12 hours',
       now() - g * interval '12 hours'
FROM generate_series(1, {ARTICLES}) g JOIN ac ON ac.i = 1 + g % {CATEGORIES} CROSS JOIN boss;
-- Bình luận cũ hơn 1 giờ: không chiếm hạn mức 10 bình luận / khách / giờ
INSERT INTO article_comments (article_id, customer_id, content, status, created_at, updated_at)
SELECT a.id, kh.id, 'Bình luận đo tải số ' || k || ': bài viết rất hữu ích, cảm ơn phòng khám.', 'ACTIVE',
       now() - interval '2 hours' - k * interval '1 minute', now() - interval '2 hours' - k * interval '1 minute'
FROM articles a CROSS JOIN generate_series(1, {COMMENTS_PER_ARTICLE}) k
JOIN kh ON kh.n = 1 + (a.id * 31 + k * 17) % {SIZE.customers}
WHERE a.slug LIKE 'perf-%';
UPDATE page_contents SET title = 'Trang đo tải ' || key, updated_by = (SELECT id FROM boss), updated_at = now(),
    content = jsonb_build_object('sections', (SELECT jsonb_agg(jsonb_build_object('heading', 'Mục ' || i,
        'body', repeat('Pet Care chăm sóc thú cưng của bạn như người thân trong gia đình. ', 8))) FROM generate_series(1, 6) i))
WHERE key IN ('HOME_BANNER', 'ABOUT', 'POLICY', 'FAQ');
-- Từ hôm qua trở về trước: không chiếm hạn mức 5 feedback / khách / ngày
INSERT INTO feedbacks (customer_id, topic, branch_id, rating, content, created_at, updated_at)
SELECT kh.id, CASE WHEN g % 4 = 0 THEN 'WEBSITE' ELSE 'BRANCH_SERVICE' END, CASE WHEN g % 4 <> 0 THEN br.id END, 1 + g % 5,
       'Phản hồi đo tải số ' || g || ': nhân viên nhiệt tình.', now() - (1 + g % 60) * interval '1 day',
       now() - (1 + g % 60) * interval '1 day'
FROM generate_series(1, {OLD_FEEDBACKS}) g JOIN kh ON kh.n = 1 + g % {SIZE.customers} JOIN br ON br.i = 1 + g % {SIZE.branches};

-- ---------------------------------------------------------------- lịch hẹn hôm nay / ngày mai cho màn hình quầy
-- Thú của khách tại quầy (không email) nên không sinh thông báo. Hôm nay đặt khung 22:30–23:30 để chưa bị ST05 đóng.
INSERT INTO appointments (code, customer_id, pet_id, branch_id, service_id, service_group, slot_date, slot_start, status, channel,
                          booked_by)
SELECT 'PFC' || lpad(g::text, 8, '0'), pt.customer_id, pt.id, br.id, (SELECT min(id) FROM services WHERE name LIKE 'Perf · Khám%'),
       'MEDICAL', current_date + (g % 2)::int,
       CASE WHEN g % 2 = 0 THEN time '22:30' + (g / 2 % 3) * interval '30 minutes'
            ELSE time '08:00' + (g / 2 % 20) * interval '30 minutes' END, 'BOOKED', 'COUNTER', st.rec
FROM generate_series(1, {UPCOMING * 2 * SIZE.branches}) g
JOIN pt ON pt.i = (SELECT count(*) FROM pt WHERE own) + g
JOIN br ON br.i = 1 + (g / 2) % {SIZE.branches}
JOIN staff1 st ON st.branch_id = br.id;

COMMIT;
ANALYZE;
"""


def check_extra():
    """Dừng ngay nếu một nhóm dữ liệu bổ sung thiếu dòng (JOIN rỗng không báo lỗi SQL)."""
    dogs = int(base.one("SELECT count(*) FROM pets p JOIN customers c ON c.id = p.customer_id "
                        "WHERE c.account_id IS NOT NULL AND p.species = 'DOG'"))
    expected = {
        "kennels": ("SELECT count(*) FROM kennels", 2 * KENNELS * SIZE.branches),
        "vaccinations": ("SELECT count(*) FROM vaccinations", dogs),
        "boarding_bookings": ("SELECT count(*) FROM boarding_bookings", OLD_BOOKINGS),
        "addresses": ("SELECT count(*) FROM addresses", SIZE.customers),
        "online_orders": ("SELECT count(*) FROM online_orders", OLD_ONLINE_ORDERS),
        "articles": ("SELECT count(*) FROM articles", ARTICLES),
        "article_comments": ("SELECT count(*) FROM article_comments", ARTICLES * COMMENTS_PER_ARTICLE),
        "feedbacks": ("SELECT count(*) FROM feedbacks", OLD_FEEDBACKS),
        "appointments sắp tới": ("SELECT count(*) FROM appointments WHERE code LIKE 'PFC%'", UPCOMING * 2 * SIZE.branches),
        "hàng bán online": ("SELECT count(*) FROM products WHERE sku LIKE 'PF-GDS-%'", SIZE.products - 30),
    }
    bad = []
    for name, (query, want) in expected.items():
        got = int(base.one(query))
        print(f"  {name:<22} {got:>7}")
        if got != want or got == 0:
            bad.append(f"{name}: {got}, cần {want}")
    if bad:
        raise RuntimeError("Seed bổ sung thiếu dữ liệu: " + "; ".join(bad))


def export_extra():
    raw = base.one(f"""
SELECT json_build_object(
  'superManager', '{SUPER_MANAGER}',
  'kennelTypes', (SELECT json_object_agg(species, service_id) FROM kennel_types),
  'kennels', (SELECT json_object_agg(branch_id, by_species) FROM (
      SELECT branch_id, json_object_agg(species, ids) AS by_species FROM (
          SELECT k.branch_id, kt.species, json_agg(k.id ORDER BY k.code) AS ids
          FROM kennels k JOIN kennel_types kt ON kt.service_id = k.kennel_type_id GROUP BY 1, 2) a GROUP BY 1) b),
  'articles', (SELECT json_agg(json_build_object('id', id, 'slug', slug) ORDER BY first_published_at DESC)
               FROM articles WHERE slug LIKE 'perf-%'),
  'categorySlugs', (SELECT json_agg(slug ORDER BY id) FROM article_categories WHERE slug LIKE 'perf-%'),
  'counterCustomers', (SELECT json_agg(id) FROM (SELECT id FROM customers WHERE created_channel = 'COUNTER' ORDER BY id LIMIT 1000) x),
  'customers', (SELECT json_agg(json_build_object(
        'customerId', c.id,
        'addressId', (SELECT min(ad.id) FROM addresses ad WHERE ad.customer_id = c.id),
        'pets', (SELECT json_agg(json_build_object('id', p.id, 'species', p.species) ORDER BY p.id)
                 FROM (SELECT id, species FROM pets WHERE customer_id = c.id ORDER BY id LIMIT 3) p)) ORDER BY a.email)
      FROM customers c JOIN accounts a ON a.id = c.account_id WHERE a.email LIKE 'kh%@perf.local'))""")
    write_json(DATA / "pref-ids.json", json.loads(raw))


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"» Ghi {path}", flush=True)


# ============================================================== token

def login(api, email):
    status, body = base.http(api, "POST", "/api/auth/login", body={"email": email, "password": base.PASSWORD})
    if status != 200:
        raise RuntimeError(f"Đăng nhập {email} lỗi: HTTP {status} {body}")
    return body["data"]


def set_access_ttl(api):
    token = login(api, "admin@perf.local")["accessToken"]
    status, body = base.http(api, "PUT", "/api/system-configs/session.access_ttl_minutes", token,
                             {"value": str(ACCESS_TTL_MINUTES)})
    if status != 200:
        raise RuntimeError(f"Không đặt được session.access_ttl_minutes: HTTP {status} {body}")
    base.http(api, "POST", "/api/auth/logout", token, {})


def tokens_usable(api):
    path = DATA / "tokens.json"
    if not path.exists():
        return False
    saved = json.loads(path.read_text(encoding="utf-8"))
    if datetime.now(timezone.utc) - datetime.fromisoformat(saved["createdAt"]) > TOKEN_MAX_AGE:
        return False
    # Seed lại DB thì phiên cũ không còn: 401
    probes = [saved["customers"][0], saved["customers"][-1], saved["staff"][SUPER_MANAGER]]
    return all(base.http(api, "GET", "/api/me", token)[0] == 200 for token in probes)


def create_tokens(api):
    set_access_ttl(api)  # trước khi đăng nhập: token cấp trước đó vẫn giữ hạn cũ
    ids = json.loads(base.IDS_FILE.read_text(encoding="utf-8"))
    staff = [SUPER_MANAGER]
    for branch in ids["branches"]:
        staff += [branch["manager"], *branch["receptionists"], *(v["email"] for v in branch["vets"]), *branch["caretakers"]]
    customers = [f"kh{n:04d}@perf.local" for n in range(1, ids["customers"] + 1)]
    created = datetime.now(timezone.utc)
    print(f"» Đăng nhập {len(customers)} khách và {len(staff)} nhân viên …", flush=True)
    with ThreadPoolExecutor(max_workers=4) as pool:
        sessions = list(pool.map(lambda email: login(api, email), customers + staff))
    shortest = min(datetime.fromisoformat(s["accessTokenExpiresAt"].replace("Z", "+00:00")) for s in sessions)
    if shortest - created < timedelta(minutes=ACCESS_TTL_MINUTES - 30):
        raise RuntimeError(f"Token hết hạn quá sớm ({shortest}): kiểm session.access_ttl_minutes")
    access = [s["accessToken"] for s in sessions]
    write_json(DATA / "tokens.json", {
        "createdAt": created.isoformat(),
        "customers": access[:len(customers)],
        "staff": dict(zip(staff, access[len(customers):])),
    })


# ============================================================== đối soát

def reconcile(out):
    lines = base.sql((HERE / "doi-soat-payment.sql").read_text(encoding="utf-8"))
    bad = [line for line in lines if line.rsplit("|", 1)[1] != "0"]
    text = "\n".join(lines + ["", "KẾT LUẬN: " + ("CÓ LỖI DỮ LIỆU" if bad else "khớp")]) + "\n"
    Path(out).write_text(text, encoding="utf-8")
    print(text)
    return 3 if bad else 0


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="Seed và token cho kịch bản pref_test")
    parser.add_argument("--api", default=base.DEFAULT_API)
    parser.add_argument("--force-tokens", action="store_true", help="đăng nhập lại dù token cũ còn dùng được")
    parser.add_argument("--doi-soat", metavar="FILE", help="chỉ đối soát dữ liệu tiền / kho, ghi kết quả ra FILE")
    args = parser.parse_args()
    if args.doi_soat:
        sys.exit(reconcile(args.doi_soat))

    base.wait_ready(args.api)
    if int(base.one("SELECT count(*) FROM accounts")) == 0:
        started = time.time()
        print("» Seed gốc …", flush=True)
        base.sql(base_sql())
        print("» Seed bổ sung …", flush=True)
        base.sql(extra_sql())
        print(f"» Xong SQL sau {time.time() - started:.0f} s", flush=True)
        check_extra()
        base.config_min_lead_zero(args.api)
    elif int(base.one(f"SELECT count(*) FROM accounts WHERE email = '{SUPER_MANAGER}'")) == 0:
        sys.exit("DB petcare-perf đang chứa dữ liệu khác (seed gốc hoặc seed dở dang): chạy run-module.ps1 với -Reset để "
                 "xóa volume và seed lại.")
    base.export_ids(SIZE)
    export_extra()
    if not args.force_tokens and tokens_usable(args.api):
        print("» Token cũ còn dùng được")
    else:
        create_tokens(args.api)


if __name__ == "__main__":
    main()
