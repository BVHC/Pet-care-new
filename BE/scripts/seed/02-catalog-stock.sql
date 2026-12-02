-- =====================================================================================================================
-- 02-catalog-stock.sql — danh mục, loại vaccine, phác đồ, sản phẩm, nhà cung cấp, tồn kho ban đầu.
-- SINH TỪ input.md (bảng A–F) ngày 01/12/2026. Sửa input.md rồi nhờ sinh lại, đừng sửa tay hai nơi.
-- Chạy SAU 01-base.sql:
--
--   docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction \
--       < BE/scripts/seed/02-catalog-stock.sql
--
-- Tồn kho ghi đúng như StockReceiptService.confirmReceipt (BE/.../inventory/service/StockReceiptService.java):
-- phiếu nhập CONFIRMED → dòng tồn (inventory_items) → lô (có số lô + hạn, hoặc lô mặc định khi không quản lý hạn)
-- → gán lô cho dòng phiếu → MỘT stock_movements RECEIPT mỗi lô (gộp số lượng các dòng cùng lô).
-- Mã phiếu PN-YYMM-NNNNN và document_counters cập nhật theo, để phiếu tạo qua UI sau đó không trùng mã.
-- =====================================================================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM branches WHERE name IN ('PetCare Cầu Giấy', 'PetCare Hai Bà Trưng')) THEN
        RAISE EXCEPTION 'Chưa có chi nhánh của 01-base.sql: chạy 01-base.sql trước';
    END IF;
    IF EXISTS (SELECT 1 FROM products) OR EXISTS (SELECT 1 FROM stock_receipts) THEN
        RAISE EXCEPTION 'Đã có sản phẩm / phiếu nhập: 02-catalog-stock.sql chỉ chạy một lần trên DB vừa seed 01';
    END IF;
END $$;

-- Ngày nhập = hôm nay theo giờ Việt Nam (BE từ chối ngày nhập ở tương lai; hạn dùng phải sau ngày nhập).
CREATE TEMP TABLE seed_ctx ON COMMIT DROP AS
SELECT (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS receipt_date;

-- ---------------------------------------------------------------------------------------------------------------------
-- A. Danh mục
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO product_categories (name) VALUES
    ('Thức ăn'), ('Phụ kiện'), ('Vệ sinh – chăm sóc'), ('Thuốc'), ('Vaccine');

-- ---------------------------------------------------------------------------------------------------------------------
-- B. Loại vaccine (đếm mũi theo loại, nguyên tắc 7)
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO vaccine_types (name, species) VALUES
    ('7 bệnh (chó)', 'DOG'),
    ('Dại',          'DOG'),
    ('4 bệnh (mèo)', 'CAT'),
    ('Dại',          'CAT');

-- ---------------------------------------------------------------------------------------------------------------------
-- C. Phác đồ tiêm (BR-SP-02)
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO vaccination_protocols (species, vaccine_type_id, dose_number, interval_days, min_age_weeks, required_for_boarding)
SELECT p.species, vt.id, p.dose, p.interval_days, p.min_age_weeks, p.boarding
FROM (VALUES
    ('DOG', '7 bệnh (chó)', 1,  21,  6, false),
    ('DOG', '7 bệnh (chó)', 2, 365,  9, true),
    ('DOG', 'Dại',          1, 365, 12, true),
    ('CAT', '4 bệnh (mèo)', 1,  21,  8, false),
    ('CAT', '4 bệnh (mèo)', 2, 365, 11, true),
    ('CAT', 'Dại',          1, 365, 12, true)
) AS p(species, vaccine_type, dose, interval_days, min_age_weeks, boarding)
JOIN vaccine_types vt ON vt.name = p.vaccine_type AND vt.species = p.species;

-- ---------------------------------------------------------------------------------------------------------------------
-- D. Sản phẩm. CHECK của DB: kê đơn ⇒ DRUG (vaccine KHÔNG đánh kê đơn); kê đơn hoặc VACCINE ⇒ tracks_expiry; VACCINE ⇔ có vaccine_type_id.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO products (category_id, sku, name, product_type, is_prescription, tracks_expiry, vaccine_type_id,
                      unit, price, description, image_url)
SELECT pc.id, p.sku, p.name, p.product_type, p.prescription, p.tracks_expiry, vt.id,
       p.unit, p.price, p.description, p.image_url
FROM (VALUES
    ('TA-RC-MINI-2KG', 'Royal Canin Mini Adult 2kg', 'Thức ăn',            'GOODS',   false, false, NULL,           NULL,  'túi',  420000, 'Thức ăn hạt cho chó nhỏ trưởng thành',
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796140985/royal_canni_vy2s1u.jpg'),
    ('PK-VC-DA-M',     'Vòng cổ da size M',          'Phụ kiện',           'GOODS',   false, false, NULL,           NULL,  'cái',  120000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vong-co-cho-meo-con-kitty-cat-zichen-cutepets-acb3ac34-1bd0-481a-bb05-7b0aa06b7e94_tgzxwp.webp'),
    ('VS-SUATAM-500',  'Sữa tắm thú cưng 500ml',     'Vệ sinh – chăm sóc', 'GOODS',   false, false, NULL,           NULL,  'chai', 150000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/sua_tam_thu_cung_bshfdb.jpg'),
    ('TH-AMOX-250',    'Amoxicillin 250mg',          'Thuốc',              'DRUG',    true,  true,  NULL,           NULL,  'viên',   5000, 'Kháng sinh',
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/amoxin_cjfptq.webp'),
    ('TH-NEXGARD-M',   'NexGard chó 4–10kg',         'Thuốc',              'DRUG',    false, true,  NULL,           NULL,  'viên', 180000, 'Trị ve rận',
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/nex_gard_dog_jaigt7.jpg'),
    ('VC-DHPPI',       'Vaccine 7 bệnh chó',         'Vaccine',            'VACCINE', false, true,  '7 bệnh (chó)', 'DOG', 'liều', 250000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vaccine_7_benh_cue1rf.webp'),
    ('VC-RAB-DOG',     'Vaccine Dại chó',            'Vaccine',            'VACCINE', false, true,  'Dại',          'DOG', 'liều', 120000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/vaccine_dai_cho_uk6cbs.png')
) AS p(sku, name, category, product_type, prescription, tracks_expiry, vaccine_type, vaccine_species, unit, price,
       description, image_url)
JOIN product_categories pc ON pc.name = p.category
LEFT JOIN vaccine_types vt ON vt.name = p.vaccine_type AND vt.species = p.vaccine_species;

-- ---------------------------------------------------------------------------------------------------------------------
-- F. Nhà cung cấp (SĐT ghi liền số) + chi nhánh dùng nhà cung cấp đó cho phiếu nhập.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO suppliers (name, phone, address) VALUES
    ('Công ty TNHH Thú Y Việt',   '02431234567', 'Cầu Giấy, Hà Nội'),
    ('Phân phối Pet Food Hà Nội', '02437654321', 'Hai Bà Trưng, Hà Nội');

-- ---------------------------------------------------------------------------------------------------------------------
-- E. Tồn kho ban đầu: mỗi chi nhánh 1 phiếu nhập CONFIRMED.
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TEMP TABLE seed_stock (
    seq        int PRIMARY KEY,   -- thứ tự dòng trong input.md (giữ thứ tự dòng phiếu)
    branch     text NOT NULL,
    sku        text NOT NULL,
    quantity   int  NOT NULL,
    unit_cost  bigint NOT NULL,
    lot_number text,
    expiry     date,
    min_qty    int
) ON COMMIT DROP;

INSERT INTO seed_stock VALUES
    (1, 'PetCare Cầu Giấy',     'TA-RC-MINI-2KG',  20, 330000, NULL,      NULL,              5),
    (2, 'PetCare Cầu Giấy',     'TH-AMOX-250',    200,   2500, 'AMX2612', DATE '2027-12-31', 50),
    (3, 'PetCare Cầu Giấy',     'VC-DHPPI',        30, 150000, 'DHP2611', DATE '2027-06-30', 10),
    (4, 'PetCare Hai Bà Trưng', 'TA-RC-MINI-2KG',  15, 330000, NULL,      NULL,              5),
    (5, 'PetCare Hai Bà Trưng', 'VC-RAB-DOG',      25,  70000, 'RAB2612', DATE '2026-12-20', 10);

CREATE TEMP TABLE seed_receipt_supplier (branch text PRIMARY KEY, supplier text NOT NULL) ON COMMIT DROP;
INSERT INTO seed_receipt_supplier VALUES
    ('PetCare Cầu Giấy',     'Công ty TNHH Thú Y Việt'),
    ('PetCare Hai Bà Trưng', 'Phân phối Pet Food Hà Nội');

-- Kiểm tra giống validateForConfirm (BR-KO-03) trước khi ghi.
DO $$
DECLARE
    errs text;
BEGIN
    SELECT string_agg(format('dòng %s (%s): %s', s.seq, s.sku, e.msg), '; ' ORDER BY s.seq) INTO errs
    FROM seed_stock s
    LEFT JOIN products p ON p.sku = s.sku
    CROSS JOIN seed_ctx c
    CROSS JOIN LATERAL (VALUES
        (CASE WHEN p.id IS NULL THEN 'SKU không có ở bảng D' END),
        (CASE WHEN NOT EXISTS (SELECT 1 FROM branches b WHERE b.name = s.branch) THEN 'chi nhánh không tồn tại' END),
        (CASE WHEN p.tracks_expiry AND (s.lot_number IS NULL OR s.expiry IS NULL) THEN 'thiếu số lô / hạn dùng' END),
        (CASE WHEN p.tracks_expiry AND s.expiry <= c.receipt_date THEN 'hạn dùng không sau ngày nhập' END),
        (CASE WHEN NOT p.tracks_expiry AND (s.lot_number IS NOT NULL OR s.expiry IS NOT NULL)
              THEN 'sản phẩm không quản lý hạn dùng nên không có số lô / hạn' END)
    ) AS e(msg)
    WHERE e.msg IS NOT NULL;
    IF errs IS NOT NULL THEN
        RAISE EXCEPTION 'input.md bảng E sai: %', errs;
    END IF;
END $$;

-- Phiếu nhập: mã PN-YYMM-NNNNN theo thứ tự chi nhánh; người tạo / xác nhận = BRANCH_MANAGER của chi nhánh.
CREATE TEMP TABLE seed_receipt ON COMMIT DROP AS
SELECT b.id AS branch_id, b.name AS branch,
       'PN-' || to_char(c.receipt_date, 'YYMM') || '-' || lpad(row_number() OVER (ORDER BY b.id)::text, 5, '0') AS code,
       sp.id AS supplier_id,
       (SELECT a.id FROM accounts a JOIN staff_profiles st ON st.account_id = a.id
        WHERE a.role = 'BRANCH_MANAGER' AND st.branch_id = b.id ORDER BY a.id LIMIT 1) AS manager_id
FROM branches b
JOIN seed_receipt_supplier rs ON rs.branch = b.name
JOIN suppliers sp ON sp.name = rs.supplier
CROSS JOIN seed_ctx c
WHERE EXISTS (SELECT 1 FROM seed_stock s WHERE s.branch = b.name);

INSERT INTO stock_receipts (code, branch_id, supplier_id, receipt_date, status, note, created_by, confirmed_by, confirmed_at)
SELECT r.code, r.branch_id, r.supplier_id, c.receipt_date, 'CONFIRMED', 'Tồn kho ban đầu (seed)',
       r.manager_id, r.manager_id, now()
FROM seed_receipt r CROSS JOIN seed_ctx c;

INSERT INTO stock_receipt_lines (stock_receipt_id, product_id, quantity, unit_cost, lot_number, expiry_date)
SELECT sr.id, p.id, s.quantity, s.unit_cost, s.lot_number, s.expiry
FROM seed_stock s
JOIN seed_receipt r ON r.branch = s.branch
JOIN stock_receipts sr ON sr.code = r.code
JOIN products p ON p.sku = s.sku
ORDER BY s.seq;

-- Dòng tồn theo (chi nhánh, sản phẩm); tồn tối thiểu lấy giá trị lớn nhất nếu nhiều lô ghi khác nhau.
INSERT INTO inventory_items (branch_id, product_id, min_quantity)
SELECT r.branch_id, p.id, COALESCE(max(s.min_qty), 0)
FROM seed_stock s
JOIN seed_receipt r ON r.branch = s.branch
JOIN products p ON p.sku = s.sku
GROUP BY r.branch_id, p.id;

-- Lô: gộp các dòng cùng (dòng tồn, số lô, hạn). Không quản lý hạn → lô mặc định (is_default, số lô / hạn NULL).
INSERT INTO stock_lots (inventory_item_id, lot_number, expiry_date, quantity, is_default)
SELECT ii.id, s.lot_number, s.expiry, sum(s.quantity), (s.lot_number IS NULL AND s.expiry IS NULL)
FROM seed_stock s
JOIN seed_receipt r ON r.branch = s.branch
JOIN products p ON p.sku = s.sku
JOIN inventory_items ii ON ii.branch_id = r.branch_id AND ii.product_id = p.id
GROUP BY ii.id, s.lot_number, s.expiry;

-- Gán lô cho dòng phiếu (line.assignLot).
UPDATE stock_receipt_lines l
SET stock_lot_id = sl.id, updated_at = now()
FROM stock_receipts sr, inventory_items ii, stock_lots sl
WHERE l.stock_receipt_id = sr.id
  AND ii.branch_id = sr.branch_id AND ii.product_id = l.product_id
  AND sl.inventory_item_id = ii.id
  AND sl.lot_number IS NOT DISTINCT FROM l.lot_number
  AND sl.expiry_date IS NOT DISTINCT FROM l.expiry_date;

-- Sổ kho: một RECEIPT mỗi lô; DB vừa dựng nên số dư sau = số lượng lô.
INSERT INTO stock_movements (stock_lot_id, movement_type, quantity_delta, balance_after, source_type, source_id, created_by)
SELECT sl.id, 'RECEIPT', sum(l.quantity), sl.quantity, 'stock_receipts', sr.id, sr.created_by
FROM stock_receipt_lines l
JOIN stock_receipts sr ON sr.id = l.stock_receipt_id
JOIN stock_lots sl ON sl.id = l.stock_lot_id
GROUP BY sl.id, sl.quantity, sr.id, sr.created_by;

-- Bộ đếm mã chứng từ (DocumentCodeGenerator, ADR-0107): doc_type = tên bảng, kỳ YYMM.
INSERT INTO document_counters (doc_type, period, last_value)
SELECT 'stock_receipts', to_char(c.receipt_date, 'YYMM'), (SELECT count(*) FROM seed_receipt)
FROM seed_ctx c
ON CONFLICT (doc_type, period) DO UPDATE SET last_value = GREATEST(document_counters.last_value, EXCLUDED.last_value);

-- Đối soát nhanh: mỗi lô phải có tồn = tổng movement, mọi dòng phiếu đã có lô.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM stock_receipt_lines WHERE stock_lot_id IS NULL) THEN
        RAISE EXCEPTION 'Có dòng phiếu nhập chưa gán lô';
    END IF;
    IF EXISTS (SELECT 1 FROM stock_lots sl
               WHERE sl.quantity <> (SELECT COALESCE(sum(m.quantity_delta), 0) FROM stock_movements m WHERE m.stock_lot_id = sl.id)) THEN
        RAISE EXCEPTION 'Tồn lô lệch tổng stock_movements';
    END IF;
END $$;

SELECT b.name AS chi_nhanh, p.sku, sl.lot_number AS so_lo, sl.expiry_date AS han_dung, sl.quantity AS ton,
       ii.min_quantity AS ton_toi_thieu
FROM stock_lots sl
JOIN inventory_items ii ON ii.id = sl.inventory_item_id
JOIN branches b ON b.id = ii.branch_id
JOIN products p ON p.id = ii.product_id
ORDER BY b.id, p.sku, sl.expiry_date NULLS FIRST;
