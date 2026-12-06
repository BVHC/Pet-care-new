#!/usr/bin/env python3
"""Dữ liệu cho performance test k6 (ADR-0166 D11–D14, BE/scripts/perf/README.md).

Chèn bằng SQL theo lô (generate_series) vào Postgres của stack `petcare-perf` qua `docker exec … psql`, cùng cách với
BE/scripts/smoke/t41_main_flow.py: mật khẩu mọi tài khoản là `Petcare123` (hash BCrypt cố định, không gọi API đăng ký /
OTP). Chỉ chạy trên DB vừa qua Flyway (bảng `accounts` rỗng), nếu không thì từ chối.

Sau SQL, đăng nhập ADMIN và đặt `appointment.min_lead_hours = 0` qua API (D14: khách đặt rồi check-in trong cùng lần
chạy), rồi ghi `k6/data/ids.json` (id chi nhánh, dịch vụ, sản phẩm, mẫu tìm kiếm) cho các script k6.

    python BE/scripts/perf/seed_perf.py            # seed + ids.json
    python BE/scripts/perf/seed_perf.py --check    # chỉ đếm dòng và ghi lại ids.json
    python BE/scripts/perf/seed_perf.py --history 2000 --walkins 500   # bản nhỏ để thử script

Chỉ dùng thư viện chuẩn.
"""

import argparse
import json
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
PG_CONTAINER = "petcare-perf-postgres"
DEFAULT_API = "http://localhost:8083"
IDS_FILE = HERE / "k6" / "data" / "ids.json"

PASSWORD = "Petcare123"
# BCrypt 10 của PASSWORD, cùng hằng số với BE/scripts/smoke/t41_main_flow.py
PASSWORD_HASH = "$2b$10$OKAd.fhz0W62YeC9IHDn/uYO20po4Cqlw3MgtJvQhxwAD7AgP1kIC"
BRANCH_PREFIX = "Chi nhánh Perf "

# Số nhân viên mỗi chi nhánh (D12)
RECEPTIONISTS = 4
VETS = 6
CARETAKERS = 2


def sql(query):
    result = subprocess.run(
        ["docker", "exec", "-i", PG_CONTAINER, "psql", "-U", "postgres", "-d", "petcare", "-v", "ON_ERROR_STOP=1",
         "-At", "-q"],
        input=query.encode("utf-8"), capture_output=True, check=False)
    if result.returncode != 0:
        raise RuntimeError("SQL lỗi: " + result.stderr.decode("utf-8", "replace"))
    return [line for line in result.stdout.decode("utf-8").splitlines() if line]


def one(query):
    lines = sql(query)
    if len(lines) != 1:
        raise RuntimeError(f"Mong 1 dòng, nhận {len(lines)}")
    return lines[0]


def http(api, method, path, token=None, body=None):
    data = None if body is None else json.dumps(body, ensure_ascii=False).encode("utf-8")
    request = urllib.request.Request(api + path, data=data, method=method)
    request.add_header("Accept", "application/json")
    if data is not None:
        request.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            raw = response.read()
            return response.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as error:
        raw = error.read()
        try:
            return error.code, json.loads(raw)
        except ValueError:
            return error.code, {"raw": raw.decode("utf-8", "replace")}


def wait_ready(api, timeout=300):
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            status, body = http(api, "GET", "/readyz")
            if status == 200 and (body or {}).get("status") == "UP":
                return
        except (urllib.error.URLError, ConnectionError, TimeoutError):
            pass
        time.sleep(3)
    raise RuntimeError(f"Backend {api} không UP sau {timeout} s: xem `docker logs petcare-perf-api`")


# ============================================================== SQL

def seed_sql(args):
    b, c, w, h, days = args.branches, args.customers, args.walkins, args.history, args.history_days
    pw = PASSWORD_HASH
    return f"""
BEGIN;

-- Tên tiếng Việt sinh từ chỉ số (ổn định giữa các lần seed)
CREATE TEMP TABLE nm AS SELECT
    ARRAY['Nguyễn','Trần','Lê','Phạm','Hoàng','Huỳnh','Phan','Vũ','Võ','Đặng','Bùi','Đỗ','Hồ','Ngô','Dương'] AS ho,
    ARRAY['Văn','Thị','Minh','Thu','Ngọc','Hữu','Thanh','Quốc','Gia','Bảo'] AS dem,
    ARRAY['An','Bình','Châu','Dũng','Hà','Hải','Hạnh','Hùng','Lan','Linh','Long','Mai','Nam','Nga','Phúc','Quân',
          'Sơn','Tâm','Thảo','Trang','Tuấn','Vy','Yến','Khoa'] AS ten,
    ARRAY['Milu','Bông','Mực','Lu','Na','Bơ','Mochi','Kem','Tôm','Gấu','Sữa','Đốm','Mít','Xoài','Cún','Miu'] AS pet;

CREATE FUNCTION pg_temp.full_name(n BIGINT) RETURNS TEXT LANGUAGE sql AS $$
    SELECT ho[1 + n % 15] || ' ' || dem[1 + (n / 15) % 10] || ' ' || ten[1 + (n / 150) % 24] FROM nm $$;
CREATE FUNCTION pg_temp.pet_name(n BIGINT) RETURNS TEXT LANGUAGE sql AS $$
    SELECT pet[1 + n % 16] || ' ' || n FROM nm $$;

-- ---------------------------------------------------------------- chi nhánh (mở 24/7)
INSERT INTO accounts (email, phone, password_hash, role, status)
VALUES ('admin@perf.local', '0900000000', '{pw}', 'ADMIN', 'ACTIVE');
INSERT INTO staff_profiles (account_id, full_name, branch_id)
SELECT id, 'Quản trị Perf', NULL FROM accounts WHERE email = 'admin@perf.local';

INSERT INTO branches (name, address, phone, latitude, longitude, status, activated_at)
SELECT '{BRANCH_PREFIX}' || i, i || ' Đường Đo Tải, Hà Nội', '02400000' || lpad(i::text, 2, '0'),
       21.0 + i * 0.01, 105.8 + i * 0.01, 'ACTIVE', now()
FROM generate_series(1, {b}) i;

CREATE TEMP TABLE br AS
SELECT row_number() OVER (ORDER BY id) AS i, id FROM branches WHERE name LIKE '{BRANCH_PREFIX}%';

INSERT INTO opening_hours (branch_id, effective_from, day_of_week, open_1, close_1)
SELECT br.id, current_date - 30, d, '00:00', '23:59' FROM br, generate_series(1, 7) d;

-- ---------------------------------------------------------------- nhân viên
CREATE TEMP TABLE staff AS
SELECT 'quanly' || i || '@perf.local' AS email, 'BRANCH_MANAGER' AS role, i AS b, 1 AS k FROM generate_series(1, {b}) i
UNION ALL
SELECT 'letan' || i || '-' || k || '@perf.local', 'RECEPTIONIST', i, k
FROM generate_series(1, {b}) i, generate_series(1, {RECEPTIONISTS}) k
UNION ALL
SELECT 'bacsi' || i || '-' || k || '@perf.local', 'VET', i, k
FROM generate_series(1, {b}) i, generate_series(1, {VETS}) k
UNION ALL
SELECT 'chamsoc' || i || '-' || k || '@perf.local', 'CARETAKER', i, k
FROM generate_series(1, {b}) i, generate_series(1, {CARETAKERS}) k;

INSERT INTO accounts (email, phone, password_hash, role, status)
SELECT email, '09' || lpad((10000000 + row_number() OVER (ORDER BY email))::text, 8, '0'), '{pw}', role, 'ACTIVE'
FROM staff;

INSERT INTO staff_profiles (account_id, full_name, branch_id)
SELECT a.id,
       CASE s.role WHEN 'BRANCH_MANAGER' THEN 'Quản lý ' WHEN 'RECEPTIONIST' THEN 'Lễ tân '
                   WHEN 'VET' THEN 'Bác sĩ ' ELSE 'Chăm sóc ' END || s.b || '-' || s.k,
       br.id
FROM staff s JOIN accounts a ON a.email = s.email JOIN br ON br.i = s.b;

CREATE TEMP TABLE rec1 AS
SELECT DISTINCT ON (sp.branch_id) sp.branch_id, a.id AS account_id
FROM staff_profiles sp JOIN accounts a ON a.id = sp.account_id
WHERE a.role = 'RECEPTIONIST' AND a.email LIKE 'letan%@perf.local'
ORDER BY sp.branch_id, a.id;

CREATE TEMP TABLE vets AS
SELECT sp.branch_id, array_agg(a.id ORDER BY a.id) AS ids
FROM staff_profiles sp JOIN accounts a ON a.id = sp.account_id
WHERE a.role = 'VET' AND a.email LIKE 'bacsi%@perf.local'
GROUP BY sp.branch_id;

-- ---------------------------------------------------------------- khách có tài khoản (3 thú / khách)
INSERT INTO accounts (email, phone, password_hash, role, status)
SELECT 'kh' || lpad(n::text, 4, '0') || '@perf.local', NULL, '{pw}', 'CUSTOMER', 'ACTIVE'
FROM generate_series(1, {c}) n;

INSERT INTO customers (account_id, full_name, phone, created_channel)
SELECT a.id, pg_temp.full_name(n), '08' || lpad(n::text, 8, '0'), 'ONLINE'
FROM generate_series(1, {c}) n JOIN accounts a ON a.email = 'kh' || lpad(n::text, 4, '0') || '@perf.local';

-- ---------------------------------------------------------------- khách tại quầy (2 thú / khách)
INSERT INTO customers (full_name, phone, created_channel, created_by)
SELECT pg_temp.full_name(n + 7), '03' || lpad(n::text, 8, '0'), 'COUNTER', (SELECT min(account_id) FROM rec1)
FROM generate_series(1, {w}) n;

INSERT INTO pets (customer_id, name, species, sex, breed, birth_date)
SELECT cu.id, pg_temp.pet_name(cu.id * 3 + k),
       CASE WHEN (cu.id + k) % 3 = 0 THEN 'CAT' ELSE 'DOG' END,
       CASE WHEN (cu.id + k) % 2 = 0 THEN 'MALE' ELSE 'FEMALE' END,
       CASE WHEN (cu.id + k) % 3 = 0 THEN 'Mèo ta' ELSE 'Poodle' END,
       current_date - (200 + (cu.id * 7 + k * 31) % 2500)::int
FROM customers cu
CROSS JOIN LATERAL generate_series(1, CASE WHEN cu.created_channel = 'ONLINE' THEN 3 ELSE 2 END) k;

-- ---------------------------------------------------------------- dịch vụ + quota (D12: quota 1000 / khung)
INSERT INTO services (name, service_group, medical_type, price, description) VALUES
    ('Perf · Khám tổng quát', 'MEDICAL', 'EXAM', 150000, 'Dịch vụ đo tải'),
    ('Perf · Khám da liễu', 'MEDICAL', 'EXAM', 200000, 'Dịch vụ đo tải'),
    ('Perf · Tiêm phòng', 'MEDICAL', 'VACCINE', 100000, 'Dịch vụ đo tải'),
    ('Perf · Tắm vệ sinh', 'GROOMING', NULL, 120000, 'Dịch vụ đo tải');
INSERT INTO branch_services (branch_id, service_id, is_enabled)
SELECT br.id, s.id, true FROM br, services s WHERE s.name LIKE 'Perf · %';

INSERT INTO branch_quota_defaults (branch_id, service_group, default_quota, updated_by)
SELECT br.id, g, 1000, (SELECT id FROM accounts WHERE email = 'admin@perf.local')
FROM br, unnest(ARRAY['MEDICAL', 'GROOMING']) g;

-- ---------------------------------------------------------------- danh mục, vaccine, sản phẩm, tồn kho
INSERT INTO product_categories (name)
SELECT 'Perf · ' || x FROM unnest(ARRAY['Thức ăn', 'Phụ kiện', 'Vệ sinh', 'Thuốc', 'Vaccine']) x;

INSERT INTO vaccine_types (name, species)
SELECT 'Perf · ' || x, 'DOG' FROM unnest(ARRAY['Dại', '5 bệnh', '7 bệnh', 'Ho cũi', 'Lepto']) x;

INSERT INTO vaccination_protocols (species, vaccine_type_id, dose_number, interval_days, min_age_weeks,
                                   required_for_boarding)
SELECT 'DOG', vt.id, d, CASE d WHEN 1 THEN 21 ELSE 365 END, CASE d WHEN 1 THEN 6 ELSE 9 END, false
FROM vaccine_types vt, generate_series(1, 2) d WHERE vt.name LIKE 'Perf · %';

CREATE TEMP TABLE vt AS
SELECT row_number() OVER (ORDER BY id) AS i, id FROM vaccine_types WHERE name LIKE 'Perf · %';

INSERT INTO products (category_id, sku, name, product_type, tracks_expiry, vaccine_type_id, unit, price, description)
SELECT (SELECT id FROM product_categories WHERE name = 'Perf · Vaccine'), 'PF-VAC-' || lpad(k::text, 3, '0'),
       'Vaccine Perf ' || k, 'VACCINE', true, vt.id, 'liều', 200000 + k * 10000, 'Sản phẩm đo tải'
FROM generate_series(1, 10) k JOIN vt ON vt.i = 1 + (k - 1) % 5;

INSERT INTO products (category_id, sku, name, product_type, is_prescription, tracks_expiry, unit, price, description)
SELECT (SELECT id FROM product_categories WHERE name = 'Perf · Thuốc'), 'PF-DRG-' || lpad(k::text, 3, '0'),
       'Thuốc Perf ' || k, 'DRUG', true, true, 'viên', 30000 + k * 1000, 'Sản phẩm đo tải'
FROM generate_series(1, 20) k;

INSERT INTO products (category_id, sku, name, product_type, tracks_expiry, unit, price, description)
SELECT (SELECT id FROM product_categories
        WHERE name = 'Perf · ' || (ARRAY['Thức ăn', 'Phụ kiện', 'Vệ sinh'])[1 + k % 3]),
       'PF-GDS-' || lpad(k::text, 3, '0'),
       (ARRAY['Pate', 'Hạt khô', 'Vòng cổ', 'Dây dắt', 'Sữa tắm', 'Cát vệ sinh'])[1 + k % 6] || ' Perf ' || k,
       'GOODS', true, 'gói', 20000 + k * 1500, 'Sản phẩm đo tải'
FROM generate_series(1, {args.products - 30}) k;

INSERT INTO inventory_items (branch_id, product_id, min_quantity)
SELECT br.id, p.id, 10 FROM br, products p WHERE p.sku LIKE 'PF-%';

-- 2 lô / mặt hàng / chi nhánh, số lượng lớn để không hết hàng giữa lần đo (D12)
INSERT INTO stock_lots (inventory_item_id, lot_number, expiry_date, quantity, is_default)
SELECT ii.id, 'PF-' || ii.id || '-' || l, current_date + CASE l WHEN 'A' THEN 400 ELSE 700 END, 1000000, false
FROM inventory_items ii JOIN products p ON p.id = ii.product_id AND p.sku LIKE 'PF-%',
     unnest(ARRAY['A', 'B']) l;

-- ---------------------------------------------------------------- lịch sử khám đã thanh toán ({h} lượt, {days} ngày)
CREATE TEMP TABLE hp AS SELECT row_number() OVER (ORDER BY id) AS i, id AS pet_id, customer_id FROM pets;
CREATE TEMP TABLE sv AS
SELECT row_number() OVER (ORDER BY id) AS i, id, name, price FROM services
WHERE name LIKE 'Perf · Khám%';

CREATE TEMP TABLE hist AS
SELECT g, hp.pet_id, hp.customer_id, br.id AS branch_id, sv.id AS service_id, sv.name AS service_name, sv.price,
       (current_date - 1 - (g % {days})) AS day,
       (time '08:00' + (g % 20) * interval '30 minutes') AS slot,
       (g % 10) < 7 AS has_appt,
       rec1.account_id AS receptionist,
       vets.ids[1 + g % array_length(vets.ids, 1)] AS vet
FROM generate_series(1, {h}) g
JOIN hp ON hp.i = 1 + (g::bigint * 7919) % (SELECT count(*) FROM hp)
JOIN br ON br.i = 1 + g % {b}
JOIN sv ON sv.i = 1 + g % 2
JOIN rec1 ON rec1.branch_id = br.id
JOIN vets ON vets.branch_id = br.id;
ALTER TABLE hist ADD COLUMN ts TIMESTAMPTZ;
UPDATE hist SET ts = (day + slot) AT TIME ZONE 'Asia/Ho_Chi_Minh';

INSERT INTO cashier_shifts (branch_id, cashier_id, is_after_hours, business_date, status, opened_at, closed_at,
                            auto_closed, created_at, updated_at)
SELECT branch_id, receptionist, false, day, 'CLOSED',
       (day + time '07:00') AT TIME ZONE 'Asia/Ho_Chi_Minh', (day + time '21:00') AT TIME ZONE 'Asia/Ho_Chi_Minh',
       true, (day + time '07:00') AT TIME ZONE 'Asia/Ho_Chi_Minh', (day + time '21:00') AT TIME ZONE 'Asia/Ho_Chi_Minh'
FROM hist GROUP BY branch_id, receptionist, day;

INSERT INTO appointments (code, customer_id, pet_id, branch_id, service_id, service_group, slot_date, slot_start,
                          status, channel, booked_by, created_at, updated_at)
SELECT 'PFA' || lpad(g::text, 8, '0'), customer_id, pet_id, branch_id, service_id, 'MEDICAL', day, slot,
       'COMPLETED', CASE WHEN g % 2 = 0 THEN 'ONLINE' ELSE 'COUNTER' END, receptionist,
       ts - interval '2 days', ts + interval '25 minutes'
FROM hist WHERE has_appt;

INSERT INTO visits (code, branch_id, customer_id, pet_id, appointment_id, service_group, status, priority_class,
                    queue_sort_key, assignee_id, checked_in_by, checked_in_at, called_at, completed_at,
                    created_at, updated_at)
SELECT 'PFV' || lpad(h.g::text, 8, '0'), h.branch_id, h.customer_id, h.pet_id, a.id, 'MEDICAL', 'COMPLETED',
       CASE WHEN h.has_appt THEN 'APPOINTMENT' ELSE 'WALK_IN' END, h.ts, h.vet, h.receptionist, h.ts,
       h.ts + interval '5 minutes', h.ts + interval '25 minutes', h.ts, h.ts + interval '25 minutes'
FROM hist h LEFT JOIN appointments a ON a.code = 'PFA' || lpad(h.g::text, 8, '0');

INSERT INTO medical_records (visit_id, examination, diagnosis, treatment_plan, last_edited_by, locked_at,
                             created_at, updated_at)
SELECT v.id, 'Thân nhiệt bình thường, ăn uống tốt', 'Khỏe mạnh', 'Theo dõi tại nhà', h.vet,
       h.ts + interval '25 minutes', h.ts + interval '5 minutes', h.ts + interval '25 minutes'
FROM hist h JOIN visits v ON v.code = 'PFV' || lpad(h.g::text, 8, '0');

INSERT INTO payments (code, branch_id, customer_id, cashier_shift_id, method, amount, received_by, paid_at,
                      created_at, updated_at)
SELECT 'PFP' || lpad(h.g::text, 8, '0'), h.branch_id, h.customer_id, cs.id,
       CASE WHEN h.g % 3 = 0 THEN 'TRANSFER' ELSE 'CASH' END, h.price, h.receptionist,
       h.ts + interval '30 minutes', h.ts + interval '30 minutes', h.ts + interval '30 minutes'
FROM hist h JOIN cashier_shifts cs
    ON cs.branch_id = h.branch_id AND cs.cashier_id = h.receptionist AND cs.business_date = h.day;

INSERT INTO orders (code, source, customer_id, branch_id, visit_id, payment_id, status, total_amount, created_by,
                    pending_at, paid_at, created_at, updated_at)
SELECT 'PFO' || lpad(h.g::text, 8, '0'), 'VISIT', h.customer_id, h.branch_id, v.id, p.id, 'PAID', h.price,
       h.receptionist, h.ts + interval '25 minutes', h.ts + interval '30 minutes', h.ts, h.ts + interval '30 minutes'
FROM hist h
JOIN visits v ON v.code = 'PFV' || lpad(h.g::text, 8, '0')
JOIN payments p ON p.code = 'PFP' || lpad(h.g::text, 8, '0');

INSERT INTO order_lines (order_id, line_type, service_id, description, quantity, unit_price, line_total,
                         is_auto_generated, added_by, owner_account_id, created_at, updated_at)
SELECT o.id, 'SERVICE', h.service_id, h.service_name, 1, h.price, h.price, true, h.receptionist, h.receptionist,
       h.ts, h.ts
FROM hist h JOIN orders o ON o.code = 'PFO' || lpad(h.g::text, 8, '0');

COMMIT;
ANALYZE;
"""


def config_min_lead_zero(api):
    status, body = http(api, "POST", "/api/auth/login", body={"email": "admin@perf.local", "password": PASSWORD})
    if status != 200:
        raise RuntimeError(f"ADMIN không đăng nhập được: HTTP {status} {body}")
    token = body["data"]["accessToken"]
    status, body = http(api, "PUT", "/api/system-configs/appointment.min_lead_hours", token, {"value": "0"})
    if status != 200:
        raise RuntimeError(f"Không đặt được appointment.min_lead_hours: HTTP {status} {body}")
    http(api, "POST", "/api/auth/logout", token, {})
    print("» appointment.min_lead_hours = 0 (D14)", flush=True)


def export_ids(args):
    raw = one(f"""
WITH br AS (SELECT id, name FROM branches WHERE name LIKE '{BRANCH_PREFIX}%' ORDER BY id)
SELECT json_build_object(
  'password', '{PASSWORD}',
  'customers', {args.customers},
  'branches', (SELECT json_agg(json_build_object(
      'id', br.id, 'name', br.name,
      'manager', (SELECT a.email FROM staff_profiles sp JOIN accounts a ON a.id = sp.account_id
                  WHERE sp.branch_id = br.id AND a.role = 'BRANCH_MANAGER' LIMIT 1),
      'receptionists', (SELECT json_agg(a.email ORDER BY a.id) FROM staff_profiles sp JOIN accounts a
                        ON a.id = sp.account_id WHERE sp.branch_id = br.id AND a.role = 'RECEPTIONIST'),
      'vets', (SELECT json_agg(json_build_object('id', a.id, 'email', a.email) ORDER BY a.id)
               FROM staff_profiles sp JOIN accounts a ON a.id = sp.account_id
               WHERE sp.branch_id = br.id AND a.role = 'VET'),
      'caretakers', (SELECT json_agg(a.email ORDER BY a.id) FROM staff_profiles sp JOIN accounts a
                     ON a.id = sp.account_id WHERE sp.branch_id = br.id AND a.role = 'CARETAKER')
    ) ORDER BY br.id) FROM br),
  'services', json_build_object(
      'exam', (SELECT json_agg(id ORDER BY id) FROM services WHERE name LIKE 'Perf · Khám%'),
      'vaccine', (SELECT id FROM services WHERE name = 'Perf · Tiêm phòng'),
      'grooming', (SELECT id FROM services WHERE name = 'Perf · Tắm vệ sinh')),
  'goods', (SELECT json_agg(id ORDER BY id) FROM products WHERE sku LIKE 'PF-GDS-%'),
  'drugs', (SELECT json_agg(id ORDER BY id) FROM products WHERE sku LIKE 'PF-DRG-%'),
  'vaccineTypes', (SELECT json_agg(json_build_object('id', vt.id,
        'products', (SELECT json_agg(p.id ORDER BY p.id) FROM products p WHERE p.vaccine_type_id = vt.id))
      ORDER BY vt.id) FROM vaccine_types vt WHERE vt.name LIKE 'Perf · %'),
  'categories', (SELECT json_agg(id ORDER BY id) FROM product_categories WHERE name LIKE 'Perf · %'),
  'searchPhones', (SELECT json_agg(phone) FROM (SELECT phone FROM customers WHERE created_channel = 'COUNTER'
                   ORDER BY id LIMIT 300) x),
  'searchNames', json_build_array('Nguyễn', 'Trần Thị', 'Lê Minh', 'Phạm', 'Hoàng Gia', 'Lan', 'Hùng', 'Thảo',
                                  'Võ Ngọc', 'Bảo'),
  'searchPetNames', json_build_array('Milu', 'Bông', 'Mực', 'Mochi', 'Xoài', 'Gấu'),
  'historyPets', (SELECT json_agg(pet_id) FROM (SELECT DISTINCT pet_id FROM visits WHERE code LIKE 'PFV%'
                  ORDER BY pet_id LIMIT 500) x)
)""")
    data = json.loads(raw)
    IDS_FILE.parent.mkdir(parents=True, exist_ok=True)
    IDS_FILE.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"» Ghi {IDS_FILE}", flush=True)


def counts():
    tables = ["branches", "accounts", "customers", "pets", "services", "products", "inventory_items", "stock_lots",
              "appointments", "visits", "medical_records", "orders", "order_lines", "payments", "cashier_shifts"]
    query = " UNION ALL ".join(f"SELECT '{t}', count(*) FROM {t}" for t in tables)
    for line in sql(query):
        name, count = line.split("|")
        print(f"  {name:<16} {int(count):>8}")


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="Seed dữ liệu cho performance test k6 (ADR-0166)")
    parser.add_argument("--api", default=DEFAULT_API, help=f"địa chỉ BE của stack perf (mặc định {DEFAULT_API})")
    parser.add_argument("--check", action="store_true", help="không seed: đếm dòng và ghi lại ids.json")
    parser.add_argument("--branches", type=int, default=5)
    parser.add_argument("--customers", type=int, default=600, help="khách có tài khoản kh0001…@perf.local")
    parser.add_argument("--walkins", type=int, default=5000, help="khách tại quầy (không tài khoản)")
    parser.add_argument("--products", type=int, default=150, help="tổng sản phẩm (10 vaccine + 20 thuốc + còn lại hàng)")
    parser.add_argument("--history", type=int, default=20000, help="lượt khám cũ đã thanh toán")
    parser.add_argument("--history-days", type=int, default=180)
    args = parser.parse_args()
    if args.products <= 30:
        sys.exit("--products phải > 30 (10 vaccine + 20 thuốc + hàng)")

    wait_ready(args.api)
    if not args.check:
        existing = int(one("SELECT count(*) FROM accounts"))
        if existing:
            sys.exit(f"DB đã có {existing} tài khoản: seed chỉ chạy trên volume trắng "
                     f"(run.ps1 -Reset, hoặc `docker compose -p petcare-perf … down -v`).")
        started = time.time()
        print("» Seed SQL …", flush=True)
        sql(seed_sql(args))
        print(f"» Xong SQL sau {time.time() - started:.0f} s", flush=True)
        config_min_lead_zero(args.api)
    counts()
    export_ids(args)


if __name__ == "__main__":
    main()
