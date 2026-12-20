-- =====================================================================================================================
-- 02-catalog-stock.sql — danh mục, loại vaccine, phác đồ, sản phẩm, nhà cung cấp, tồn kho ban đầu.
-- SINH TỪ input.md (bảng A–F) ngày 13/12/2026. Sửa input.md rồi nhờ sinh lại, đừng sửa tay hai nơi.
-- 100 sản phẩm lấy từ danh mục DB demo (BE/scripts/demo-db) và GIỮ ID GỐC của DB đó, vì 03-ai-reco-enrichment.sql
-- tham chiếu sản phẩm theo id; sau khi chèn, đặt lại sequence của products.id để sản phẩm tạo qua UI không trùng id.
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
    ('Thức ăn'), ('Bánh thưởng & snack'), ('Phụ kiện'), ('Đồ chơi'), ('Vệ sinh – chăm sóc'), ('Ổ nằm & vận chuyển'), ('Thực phẩm chức năng'), ('Thuốc'), ('Vaccine');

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
INSERT INTO products (id, category_id, sku, name, product_type, is_prescription, tracks_expiry, vaccine_type_id,
                      unit, price, description, image_url, gallery_urls)
OVERRIDING SYSTEM VALUE
SELECT p.id, pc.id, p.sku, p.name, p.product_type, p.prescription, p.tracks_expiry, vt.id,
       p.unit, p.price, p.description, p.image_url, p.gallery_urls::jsonb
FROM (VALUES
    (  1, 'TA-RC-MINI-2KG', 'Royal Canin Mini Adult 2kg', 'Thức ăn', 'GOODS', false, false, NULL, NULL, 'túi', 420000, 'Thức ăn hạt cho chó nhỏ trưởng thành',
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796140985/royal_canni_vy2s1u.jpg', '["/products/rc-mini-2kg-2.jpg", "/products/rc-mini-2kg-3.jpg", "/products/rc-mini-2kg-4.jpg"]'),
    (  2, 'WK-PATE-85', 'Pate Whiskas 85g', 'Thức ăn', 'GOODS', false, false, NULL, NULL, 'gói', 18000, NULL,
        '/products/wk-pate-85.jpg', '[]'),
    (  3, 'VONG-CO-S', 'Vòng cổ size S', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 65000, NULL,
        '/products/vong-co-s.jpg', '[]'),
    (  4, 'TH-AMOX-250', 'Amoxicillin 250mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 5000, 'Kháng sinh',
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/amoxin_cjfptq.webp', '[]'),
    (  5, 'VITA-PET', 'Vitamin tổng hợp PetCare (60 viên)', 'Thuốc', 'DRUG', false, true, NULL, NULL, 'lọ', 120000, NULL,
        '/products/vita-pet.jpg', '[]'),
    (  6, 'VC-RAB-DOG', 'Vaccine Dại chó', 'Vaccine', 'VACCINE', false, true, 'Dại', 'DOG', 'liều', 120000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/vaccine_dai_cho_uk6cbs.png', '[]'),
    (  7, 'VC-DHPPI', 'Vaccine 7 bệnh chó', 'Vaccine', 'VACCINE', false, true, '7 bệnh (chó)', 'DOG', 'liều', 250000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vaccine_7_benh_cue1rf.webp', '[]'),
    (  8, 'VAC-FEL4', 'Vaccine 4 bệnh mèo Felocell 4', 'Vaccine', 'VACCINE', false, true, '4 bệnh (mèo)', 'CAT', 'liều', 220000, NULL,
        NULL, '[]'),
    (  9, 'RC-MINI-PUPPY-2KG', 'Hạt Royal Canin Mini Puppy 2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 520000, NULL,
        '/products/rc-mini-puppy-2kg.jpg', '["/products/rc-mini-puppy-2kg-2.jpg", "/products/rc-mini-puppy-2kg-3.jpg", "/products/rc-mini-puppy-2kg-4.jpg"]'),
    ( 10, 'RC-MEDIUM-ADULT-4KG', 'Hạt Royal Canin Medium Adult 4kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 780000, NULL,
        '/products/rc-medium-adult-4kg.jpg', '["/products/rc-medium-adult-4kg-2.jpg", "/products/rc-medium-adult-4kg-3.jpg"]'),
    ( 12, 'RC-POODLE-ADULT-500G', 'Hạt Royal Canin Poodle Adult 500g', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 165000, NULL,
        '/products/rc-poodle-adult-500g.jpg', '["/products/rc-poodle-adult-500g-2.jpg", "/products/rc-poodle-adult-500g-3.jpg"]'),
    ( 13, 'RC-GOLDEN-ADULT-3KG', 'Hạt Royal Canin Golden Retriever Adult 3kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 890000, NULL,
        '/products/rc-golden-adult-3kg.jpg', '[]'),
    ( 15, 'PED-ADULT-BEEF-1.5KG', 'Hạt Pedigree Adult vị bò nướng 1.5kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 125000, NULL,
        '/products/ped-adult-beef-1.5kg.jpg', '[]'),
    ( 16, 'PED-PUPPY-CHICKEN-1.5KG', 'Hạt Pedigree Puppy vị gà và sữa 1.5kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 135000, NULL,
        '/products/ped-puppy-chicken-1.5kg.jpg', '[]'),
    ( 19, 'PED-POUCH-CHICKEN-130G', 'Pate Pedigree vị gà 130g', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'gói', 18000, NULL,
        '/products/ped-pouch-chicken-130g.jpg', '[]'),
    ( 21, 'SH-PUPPY-3KG', 'Hạt SmartHeart Puppy 3kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 295000, NULL,
        '/products/sh-puppy-3kg.jpg', '[]'),
    ( 23, 'MG-MINI-ADULT-800G', 'Hạt Monge Mini Adult 800g', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 195000, NULL,
        '/products/mg-mini-adult-800g.jpg', '[]'),
    ( 27, 'ANF-ORGANIC-PUPPY-2KG', 'Hạt ANF Organic Puppy 2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 740000, NULL,
        '/products/anf-organic-puppy-2kg.jpg', '[]'),
    ( 29, 'RC-INDOOR-CAT-2KG', 'Hạt Royal Canin Indoor Adult mèo 2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 560000, NULL,
        '/products/rc-indoor-cat-2kg.jpg', '[]'),
    ( 30, 'RC-KITTEN-2KG', 'Hạt Royal Canin Kitten 2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 590000, NULL,
        '/products/rc-kitten-2kg.jpg', '["/products/rc-kitten-2kg-2.jpg", "/products/rc-kitten-2kg-3.jpg", "/products/rc-kitten-2kg-4.jpg"]'),
    ( 31, 'RC-STERILISED-2KG', 'Hạt Royal Canin Sterilised mèo triệt sản 2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 610000, NULL,
        '/products/rc-sterilised-2kg.jpg', '["/products/rc-sterilised-2kg-2.jpg", "/products/rc-sterilised-2kg-3.jpg", "/products/rc-sterilised-2kg-4.jpg"]'),
    ( 32, 'RC-PERSIAN-2KG', 'Hạt Royal Canin Persian mèo Ba Tư 2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 620000, NULL,
        '/products/rc-persian-2kg.jpg', '["/products/rc-persian-2kg-2.jpg", "/products/rc-persian-2kg-3.jpg"]'),
    ( 33, 'WK-ADULT-TUNA-1.2KG', 'Hạt Whiskas Adult vị cá ngừ 1.2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 95000, NULL,
        '/products/wk-adult-tuna-1.2kg.jpg', '[]'),
    ( 35, 'WK-KITTEN-1.1KG', 'Hạt Whiskas Kitten vị cá biển 1.1kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 98000, NULL,
        '/products/wk-kitten-1.1kg.jpg', '[]'),
    ( 36, 'WK-PATE-SALMON-85', 'Pate Whiskas vị cá hồi 85g', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'gói', 18000, NULL,
        '/products/wk-pate-salmon-85.jpg', '["/products/wk-pate-salmon-85-2.jpg", "/products/wk-pate-salmon-85-3.jpg", "/products/wk-pate-salmon-85-4.jpg"]'),
    ( 37, 'WK-PATE-TUNA-85', 'Pate Whiskas vị cá ngừ 85g', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'gói', 18000, NULL,
        '/products/wk-pate-tuna-85.jpg', '[]'),
    ( 38, 'MEO-TUNA-1.2KG', 'Hạt Me-O Adult vị cá ngừ 1.2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 92000, NULL,
        '/products/meo-tuna-1.2kg.jpg', '["/products/meo-tuna-1.2kg-2.jpg", "/products/meo-tuna-1.2kg-3.jpg", "/products/meo-tuna-1.2kg-4.jpg"]'),
    ( 39, 'MEO-KITTEN-1.1KG', 'Hạt Me-O Kitten vị cá thu 1.1kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 99000, NULL,
        '/products/meo-kitten-1.1kg.jpg', '["/products/meo-kitten-1.1kg-2.jpg", "/products/meo-kitten-1.1kg-3.jpg", "/products/meo-kitten-1.1kg-4.jpg"]'),
    ( 40, 'MEO-GOLD-INDOOR-1.2KG', 'Hạt Me-O Gold Indoor 1.2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 125000, NULL,
        '/products/meo-gold-indoor-1.2kg.jpg', '["/products/meo-gold-indoor-1.2kg-2.jpg", "/products/meo-gold-indoor-1.2kg-3.jpg", "/products/meo-gold-indoor-1.2kg-4.jpg"]'),
    ( 44, 'KC-ADULT-SEAFOOD-1.4KG', 'Hạt KitCat Adult vị hải sản 1.4kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 85000, NULL,
        '/products/kc-adult-seafood-1.4kg.jpg', '[]'),
    ( 46, 'RC-FIT32-2KG', 'Hạt Royal Canin Fit 32 mèo 2kg', 'Thức ăn', 'GOODS', false, true, NULL, NULL, 'túi', 585000, NULL,
        '/products/rc-fit32-2kg.jpg', '["/products/rc-fit32-2kg-2.jpg", "/products/rc-fit32-2kg-3.jpg"]'),
    ( 47, 'PED-DENTASTIX-S', 'Xương chải răng Pedigree Dentastix size S (7 que)', 'Bánh thưởng & snack', 'GOODS', false, true, NULL, NULL, 'gói', 78000, NULL,
        '/products/ped-dentastix-s.jpg', '["/products/ped-dentastix-s-2.jpg"]'),
    ( 48, 'PED-DENTASTIX-M', 'Xương chải răng Pedigree Dentastix size M (7 que)', 'Bánh thưởng & snack', 'GOODS', false, true, NULL, NULL, 'gói', 98000, NULL,
        '/products/ped-dentastix-m.jpg', '["/products/ped-dentastix-m-2.jpg"]'),
    ( 51, 'MEO-CREAMY-TUNA-4X15G', 'Súp thưởng Me-O Creamy vị cá ngừ (4 tuýp)', 'Bánh thưởng & snack', 'GOODS', false, true, NULL, NULL, 'gói', 36000, NULL,
        '/products/meo-creamy-tuna-4x15g.jpg', '[]'),
    ( 52, 'SNK-JERKY-CHICKEN-100G', 'Thịt gà sấy khô cho chó mèo 100g', 'Bánh thưởng & snack', 'GOODS', false, true, NULL, NULL, 'gói', 55000, NULL,
        '/products/snk-jerky-chicken-100g.jpg', '[]'),
    ( 53, 'SNK-JERKY-BEEF-100G', 'Thịt bò sấy khô cho chó 100g', 'Bánh thưởng & snack', 'GOODS', false, true, NULL, NULL, 'gói', 68000, NULL,
        '/products/snk-jerky-beef-100g.jpg', '[]'),
    ( 54, 'SNK-BONE-S', 'Xương gặm da bò size S', 'Bánh thưởng & snack', 'GOODS', false, true, NULL, NULL, 'cái', 25000, NULL,
        '/products/snk-bone-s.jpg', '[]'),
    ( 58, 'SNK-CATNIP-BISCUIT', 'Bánh quy catnip cho mèo 50g', 'Bánh thưởng & snack', 'GOODS', false, true, NULL, NULL, 'gói', 34000, NULL,
        '/products/snk-catnip-biscuit.jpg', '[]'),
    ( 59, 'TOY-BALL-RUBBER-S', 'Bóng cao su có chuông size S', 'Đồ chơi', 'GOODS', false, false, NULL, NULL, 'cái', 25000, NULL,
        '/products/toy-ball-rubber-s.jpg', '[]'),
    ( 61, 'TOY-ROPE-KNOT', 'Dây thừng cắn gặm 3 nút', 'Đồ chơi', 'GOODS', false, false, NULL, NULL, 'cái', 45000, NULL,
        '/products/toy-rope-knot.jpg', '[]'),
    ( 64, 'TOY-FRISBEE-RUBBER', 'Đĩa bay cao su cho chó', 'Đồ chơi', 'GOODS', false, false, NULL, NULL, 'cái', 68000, NULL,
        '/products/toy-frisbee-rubber.jpg', '[]'),
    ( 65, 'TOY-CAT-WAND', 'Cần câu mèo gắn lông vũ', 'Đồ chơi', 'GOODS', false, false, NULL, NULL, 'cái', 49000, NULL,
        '/products/toy-cat-wand.jpg', '[]'),
    ( 67, 'TOY-CAT-TUNNEL', 'Đường hầm chơi gấp gọn cho mèo', 'Đồ chơi', 'GOODS', false, false, NULL, NULL, 'cái', 165000, NULL,
        '/products/toy-cat-tunnel.jpg', '[]'),
    ( 69, 'TOY-SCRATCH-BOARD', 'Bàn cào móng mèo bằng carton', 'Đồ chơi', 'GOODS', false, false, NULL, NULL, 'cái', 79000, NULL,
        '/products/toy-scratch-board.jpg', '[]'),
    ( 70, 'TOY-CAT-LASER', 'Đèn chiếu điểm sáng chơi với mèo', 'Đồ chơi', 'GOODS', false, false, NULL, NULL, 'cái', 59000, NULL,
        '/products/toy-cat-laser.jpg', '[]'),
    ( 71, 'VS-SUATAM-500', 'Sữa tắm thú cưng 500ml', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'chai', 150000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/sua_tam_thu_cung_bshfdb.jpg', '[]'),
    ( 72, 'SH-CAT-SENSITIVE-250', 'Sữa tắm mèo cho da nhạy cảm 250ml', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'chai', 118000, NULL,
        '/products/sh-cat-sensitive-250.jpg', '[]'),
    ( 73, 'SH-ANTITICK-250', 'Sữa tắm hỗ trợ trị ve rận 250ml', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'chai', 145000, NULL,
        '/products/sh-antitick-250.jpg', '[]'),
    ( 75, 'WIPE-80', 'Khăn ướt vệ sinh thú cưng (80 tờ)', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'gói', 62000, NULL,
        '/imgs/V_E1_BB_87_20sinh_1770000849817_400x400.jpg', '[]'),
    ( 76, 'EAR-CLEAN-60', 'Dung dịch vệ sinh tai 60ml', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'chai', 85000, NULL,
        '/products/ear-clean-60.jpg', '[]'),
    ( 77, 'EYE-CLEAN-50', 'Nước vệ sinh mắt 50ml', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'chai', 79000, NULL,
        '/imgs/V_E1_BB_87_20sinh_1770000849817_400x400.jpg', '[]'),
    ( 78, 'TOOTH-KIT', 'Bộ bàn chải và kem đánh răng cho thú cưng', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'bộ', 95000, NULL,
        '/imgs/V_E1_BB_87_20sinh_1770000849817_400x400.jpg', '[]'),
    ( 80, 'LITTER-TOFU-6L', 'Cát đậu nành vệ sinh cho mèo 6L', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'túi', 135000, NULL,
        '/products/litter-tofu-6l.jpg', '[]'),
    ( 81, 'LITTER-BENTONITE-10L', 'Cát vón bentonite 10L', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'túi', 150000, NULL,
        '/products/litter-bentonite-10l.jpg', '[]'),
    ( 83, 'POOP-BAG-ROLL', 'Túi nhặt phân (hộp 10 cuộn)', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'hộp', 39000, NULL,
        '/products/poop-bag-roll.jpg', '[]'),
    ( 84, 'PAD-TRAIN-50', 'Tã lót vệ sinh huấn luyện (50 miếng)', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'gói', 195000, NULL,
        '/products/pad-train-50.jpg', '[]'),
    ( 85, 'BRUSH-SLICKER', 'Lược chải lông slicker', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'cái', 89000, NULL,
        '/products/brush-slicker.jpg', '[]'),
    ( 86, 'NAIL-CLIPPER', 'Kìm cắt móng thú cưng', 'Vệ sinh – chăm sóc', 'GOODS', false, false, NULL, NULL, 'cái', 69000, NULL,
        '/products/nail-clipper.jpg', '[]'),
    ( 87, 'PK-VC-DA-M', 'Vòng cổ da size M', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 120000, NULL,
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vong-co-cho-meo-con-kitty-cat-zichen-cutepets-acb3ac34-1bd0-481a-bb05-7b0aa06b7e94_tgzxwp.webp', '[]'),
    ( 88, 'VONG-CO-L', 'Vòng cổ size L', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 85000, NULL,
        '/products/vong-co-l.jpg', '[]'),
    ( 89, 'DAY-DAT-M', 'Dây dắt có đệm tay size M', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 95000, NULL,
        '/products/day-dat-m.jpg', '[]'),
    ( 90, 'YEM-NGUC-S', 'Yếm ngực size S', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 110000, NULL,
        '/products/yem-nguc-s.jpg', '[]'),
    ( 91, 'YEM-NGUC-M', 'Yếm ngực size M', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 125000, NULL,
        '/products/yem-nguc-m.jpg', '[]'),
    ( 93, 'BAT-AN-DOI', 'Bát đôi ăn uống kèm chân đế', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 89000, NULL,
        '/products/bat-an-doi.jpg', '[]'),
    ( 95, 'AO-THUN-S', 'Áo thun cho chó size S', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 85000, NULL,
        '/products/ao-thun-s.jpg', '[]'),
    ( 96, 'AO-LEN-MEO', 'Áo len cho mèo', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 89000, NULL,
        '/products/ao-len-meo.jpg', '[]'),
    ( 98, 'THE-TEN-KHAC', 'Thẻ tên thú cưng khắc tên', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 35000, NULL,
        '/products/the-ten-khac.jpg', '[]'),
    ( 99, 'RO-MOM-M', 'Rọ mõm cho chó size M', 'Phụ kiện', 'GOODS', false, false, NULL, NULL, 'cái', 55000, NULL,
        '/products/ro-mom-m.jpg', '[]'),
    (100, 'OM-NEM-M', 'Nệm ngủ tròn size M', 'Ổ nằm & vận chuyển', 'GOODS', false, false, NULL, NULL, 'cái', 245000, NULL,
        '/products/om-nem-m.jpg', '[]'),
    (102, 'OM-HANG-MEO', 'Ổ nằm hình hang cho mèo', 'Ổ nằm & vận chuyển', 'GOODS', false, false, NULL, NULL, 'cái', 285000, NULL,
        '/products/om-hang-meo.jpg', '[]'),
    (104, 'TUI-VC-TRONGSUOT', 'Túi vận chuyển mèo trong suốt', 'Ổ nằm & vận chuyển', 'GOODS', false, false, NULL, NULL, 'cái', 320000, NULL,
        '/products/tui-vc-trongsuot.jpg', '[]'),
    (105, 'LONG-VC-M', 'Lồng vận chuyển nhựa size M', 'Ổ nằm & vận chuyển', 'GOODS', false, false, NULL, NULL, 'cái', 410000, NULL,
        '/products/long-vc-m.jpg', '[]'),
    (106, 'LONG-VC-L', 'Lồng vận chuyển nhựa size L', 'Ổ nằm & vận chuyển', 'GOODS', false, false, NULL, NULL, 'cái', 520000, NULL,
        '/products/long-vc-l.jpg', '[]'),
    (107, 'BALO-PHI-HANH', 'Balo phi hành gia vận chuyển thú cưng', 'Ổ nằm & vận chuyển', 'GOODS', false, false, NULL, NULL, 'cái', 380000, NULL,
        '/products/balo-phi-hanh.jpg', '[]'),
    (108, 'FS-OMEGA3-60', 'Dầu cá Omega-3 cho chó mèo (60 viên)', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'lọ', 185000, NULL,
        '/products/fs-omega3-60.jpg', '[]'),
    (109, 'FS-LACTO-30', 'Men vi sinh cho chó mèo (30 gói)', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'hộp', 145000, NULL,
        '/products/fs-lacto-30.jpg', '[]'),
    (110, 'FS-JOINT-60', 'Viên bổ khớp Glucosamine (60 viên)', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'lọ', 235000, NULL,
        '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg', '[]'),
    (111, 'FS-SKINCOAT-60', 'Viên hỗ trợ da và lông (60 viên)', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'lọ', 195000, NULL,
        '/products/fs-skincoat-60.jpg', '[]'),
    (112, 'FS-MILK-DOG-400', 'Sữa bột cho chó con 400g', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'hộp', 285000, NULL,
        '/products/fs-milk-dog-400.jpg', '[]'),
    (113, 'FS-MILK-CAT-300', 'Sữa bột cho mèo con 300g', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'hộp', 265000, NULL,
        '/products/fs-milk-cat-300.jpg', '[]'),
    (114, 'FS-LYSINE-GEL-60', 'Gel Lysine bổ sung cho mèo 60g', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'tuýp', 168000, NULL,
        '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg', '[]'),
    (115, 'FS-HAIRBALL-GEL-50', 'Gel hỗ trợ tiêu búi lông cho mèo 50g', 'Thực phẩm chức năng', 'GOODS', false, true, NULL, NULL, 'tuýp', 155000, NULL,
        '/products/fs-hairball-gel-50.jpg', '[]'),
    (116, 'TH-TICK-SPOT-S', 'Thuốc nhỏ gáy hỗ trợ ve rận size S', 'Thuốc', 'DRUG', false, true, NULL, NULL, 'ống', 165000, NULL,
        '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg', '[]'),
    (117, 'TH-NEXGARD-M', 'NexGard chó 4–10kg', 'Thuốc', 'DRUG', false, true, NULL, NULL, 'viên', 180000, 'Trị ve rận',
        'https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/nex_gard_dog_jaigt7.jpg', '[]'),
    (118, 'TH-EYE-DROP-10', 'Nước nhỏ mắt thú cưng 10ml', 'Thuốc', 'DRUG', false, true, NULL, NULL, 'lọ', 68000, NULL,
        '/products/th-eye-drop-10.jpg', '[]'),
    (119, 'TH-EAR-DROP-20', 'Dung dịch nhỏ tai thú cưng 20ml', 'Thuốc', 'DRUG', false, true, NULL, NULL, 'lọ', 95000, NULL,
        '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg', '[]'),
    (120, 'TH-WOUND-SPRAY-50', 'Xịt sát trùng vết thương ngoài da 50ml', 'Thuốc', 'DRUG', false, true, NULL, NULL, 'chai', 79000, NULL,
        '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg', '[]'),
    (121, 'TH-DEWORM-TAB', 'Thuốc tẩy giun dạng viên (vỉ 2 viên)', 'Thuốc', 'DRUG', false, true, NULL, NULL, 'vỉ', 45000, NULL,
        '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg', '[]'),
    (122, 'CEPH-250', 'Cefalexin 250mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 12000, 'Kháng sinh, chỉ bán theo đơn của bác sĩ.',
        NULL, '[]'),
    (123, 'MET-250', 'Metronidazole 250mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 6000, 'Chỉ bán theo đơn của bác sĩ.',
        '/products/met-250.jpg', '[]'),
    (124, 'PRED-5', 'Prednisolone 5mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 4000, 'Chỉ bán theo đơn của bác sĩ.',
        '/products/pred-5.jpg', '[]'),
    (125, 'DOXY-100', 'Doxycycline 100mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 9000, 'Kháng sinh, chỉ bán theo đơn của bác sĩ.',
        '/products/doxy-100.jpg', '[]'),
    (126, 'ENRO-50', 'Enrofloxacin 50mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 10000, 'Kháng sinh, chỉ bán theo đơn của bác sĩ.',
        '/products/enro-50.jpg', '[]'),
    (127, 'FURO-20', 'Furosemide 20mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 5000, 'Chỉ bán theo đơn của bác sĩ.',
        '/products/furo-20.jpg', '[]'),
    (128, 'OMEP-20', 'Omeprazole 20mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 7000, 'Chỉ bán theo đơn của bác sĩ.',
        '/products/omep-20.jpg', '[]'),
    (129, 'AMOX-CLAV-375', 'Amoxicillin + Clavulanate 375mg', 'Thuốc', 'DRUG', true, true, NULL, NULL, 'viên', 15000, 'Kháng sinh, chỉ bán theo đơn của bác sĩ.',
        NULL, '[]'),
    (130, 'VAC-NOBIVAC-RABIES', 'Vaccine Dại chó Nobivac Rabies', 'Vaccine', 'VACCINE', false, true, 'Dại', 'DOG', 'liều', 140000, NULL,
        '/products/vac-nobivac-rabies.jpg', '[]'),
    (131, 'VAC-RABIES-CAT', 'Vaccine Dại mèo Rabisin', 'Vaccine', 'VACCINE', false, true, 'Dại', 'CAT', 'liều', 150000, NULL,
        '/products/vac-rabies-cat.jpg', '[]'),
    (132, 'VAC-EURICAN-DHPPI', 'Vaccine 7 bệnh chó Eurican DHPPi2-L', 'Vaccine', 'VACCINE', false, true, '7 bệnh (chó)', 'DOG', 'liều', 195000, NULL,
        NULL, '[]'),
    (134, 'VAC-PUREVAX-FEL4', 'Vaccine 4 bệnh mèo Purevax RCPCh', 'Vaccine', 'VACCINE', false, true, '4 bệnh (mèo)', 'CAT', 'liều', 235000, NULL,
        NULL, '[]')
) AS p(id, sku, name, category, product_type, prescription, tracks_expiry, vaccine_type, vaccine_species, unit, price,
       description, image_url, gallery_urls)
JOIN product_categories pc ON pc.name = p.category
LEFT JOIN vaccine_types vt ON vt.name = p.vaccine_type AND vt.species = p.vaccine_species;

-- Id ghi cứng nên phải đặt lại sequence (GENERATED ALWAYS AS IDENTITY), nếu không sản phẩm đầu tiên tạo qua UI trùng id.
SELECT setval(pg_get_serial_sequence('products', 'id'), (SELECT max(id) FROM products));

DO $$
BEGIN
    IF (SELECT count(*) FROM products) <> 100 THEN
        RAISE EXCEPTION 'Bảng D: có sản phẩm sai danh mục / loại vaccine nên không được chèn';
    END IF;
END $$;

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
    (  1, 'PetCare Cầu Giấy'      , 'TA-RC-MINI-2KG'            ,   20,  330000, NULL        , NULL             , 5),
    (  2, 'PetCare Cầu Giấy'      , 'TH-AMOX-250'               ,  200,    2500, 'AMX2612'   , DATE '2027-12-31', 50),
    (  3, 'PetCare Cầu Giấy'      , 'VC-DHPPI'                  ,   30,  150000, 'DHP2611'   , DATE '2027-06-30', 10),
    (  4, 'PetCare Hai Bà Trưng'  , 'TA-RC-MINI-2KG'            ,   15,  330000, NULL        , NULL             , 5),
    (  5, 'PetCare Hai Bà Trưng'  , 'VC-RAB-DOG'                ,   25,   70000, 'RAB2612'   , DATE '2026-12-20', 10),
    (  6, 'PetCare Cầu Giấy'      , 'WK-PATE-85'                ,    6,   11000, NULL        , NULL             , 20),
    (  7, 'PetCare Cầu Giấy'      , 'VONG-CO-S'                 ,   30,   42000, NULL        , NULL             , 7),
    (  8, 'PetCare Cầu Giấy'      , 'VITA-PET'                  ,   30,   78000, 'VITA2712'  , DATE '2027-12-31', 7),
    (  9, 'PetCare Cầu Giấy'      , 'VC-RAB-DOG'                ,   30,   78000, 'VC2709'    , DATE '2027-09-30', 7),
    ( 10, 'PetCare Cầu Giấy'      , 'VAC-FEL4'                  ,   15,  143000, 'VAC2709'   , DATE '2027-09-30', 3),
    ( 11, 'PetCare Cầu Giấy'      , 'RC-MINI-PUPPY-2KG'         ,    8,  338000, 'RC2803'    , DATE '2028-03-31', 2),
    ( 12, 'PetCare Cầu Giấy'      , 'RC-MEDIUM-ADULT-4KG'       ,    8,  507000, 'RC2709'    , DATE '2027-09-30', 2),
    ( 13, 'PetCare Cầu Giấy'      , 'RC-POODLE-ADULT-500G'      ,   15,  107000, 'RC2712'    , DATE '2027-12-31', 3),
    ( 14, 'PetCare Cầu Giấy'      , 'RC-GOLDEN-ADULT-3KG'       ,    8,  578000, 'RC2803'    , DATE '2028-03-31', 2),
    ( 15, 'PetCare Cầu Giấy'      , 'PED-ADULT-BEEF-1.5KG'      ,   30,   81000, 'PED2709'   , DATE '2027-09-30', 7),
    ( 16, 'PetCare Cầu Giấy'      , 'PED-PUPPY-CHICKEN-1.5KG'   ,   30,   88000, 'PED2712'   , DATE '2027-12-31', 7),
    ( 17, 'PetCare Cầu Giấy'      , 'PED-POUCH-CHICKEN-130G'    ,  120,   11000, 'PED2803'   , DATE '2028-03-31', 30),
    ( 18, 'PetCare Cầu Giấy'      , 'SH-PUPPY-3KG'              ,   15,  192000, 'SH2709'    , DATE '2027-09-30', 3),
    ( 19, 'PetCare Cầu Giấy'      , 'MG-MINI-ADULT-800G'        ,   15,  127000, 'MG2712'    , DATE '2027-12-31', 3),
    ( 20, 'PetCare Cầu Giấy'      , 'ANF-ORGANIC-PUPPY-2KG'     ,    8,  481000, 'ANF2803'   , DATE '2028-03-31', 2),
    ( 21, 'PetCare Cầu Giấy'      , 'RC-INDOOR-CAT-2KG'         ,    8,  364000, 'RC2709'    , DATE '2027-09-30', 2),
    ( 22, 'PetCare Cầu Giấy'      , 'RC-KITTEN-2KG'             ,    8,  384000, 'RC2712'    , DATE '2027-12-31', 2),
    ( 23, 'PetCare Cầu Giấy'      , 'RC-STERILISED-2KG'         ,    8,  396000, 'RC2803'    , DATE '2028-03-31', 2),
    ( 24, 'PetCare Cầu Giấy'      , 'RC-PERSIAN-2KG'            ,    2,  403000, 'RC2709'    , DATE '2027-09-30', 5),
    ( 25, 'PetCare Cầu Giấy'      , 'WK-ADULT-TUNA-1.2KG'       ,   30,   62000, 'WK2712'    , DATE '2027-12-31', 7),
    ( 26, 'PetCare Cầu Giấy'      , 'WK-KITTEN-1.1KG'           ,   30,   64000, 'WK2803'    , DATE '2028-03-31', 7),
    ( 27, 'PetCare Cầu Giấy'      , 'WK-PATE-SALMON-85'         ,  120,   11000, 'WK2709'    , DATE '2027-09-30', 30),
    ( 28, 'PetCare Cầu Giấy'      , 'WK-PATE-TUNA-85'           ,  120,   11000, 'WK2712'    , DATE '2027-12-31', 30),
    ( 29, 'PetCare Cầu Giấy'      , 'MEO-TUNA-1.2KG'            ,   30,   60000, 'MEO2803'   , DATE '2028-03-31', 7),
    ( 30, 'PetCare Cầu Giấy'      , 'MEO-KITTEN-1.1KG'          ,   30,   64000, 'MEO2709'   , DATE '2027-09-30', 7),
    ( 31, 'PetCare Cầu Giấy'      , 'MEO-GOLD-INDOOR-1.2KG'     ,   30,   81000, 'MEO2712'   , DATE '2027-12-31', 7),
    ( 32, 'PetCare Cầu Giấy'      , 'KC-ADULT-SEAFOOD-1.4KG'    ,   30,   55000, 'KC2803'    , DATE '2028-03-31', 7),
    ( 33, 'PetCare Cầu Giấy'      , 'RC-FIT32-2KG'              ,    8,  380000, 'RC2709'    , DATE '2027-09-30', 2),
    ( 34, 'PetCare Cầu Giấy'      , 'PED-DENTASTIX-S'           ,   30,   51000, 'PED2708'   , DATE '2027-08-31', 7),
    ( 35, 'PetCare Cầu Giấy'      , 'PED-DENTASTIX-M'           ,   30,   64000, 'PED2706'   , DATE '2027-06-30', 7),
    ( 36, 'PetCare Cầu Giấy'      , 'MEO-CREAMY-TUNA-4X15G'     ,   50,   23000, 'MEO2708'   , DATE '2027-08-31', 12),
    ( 37, 'PetCare Cầu Giấy'      , 'SNK-JERKY-CHICKEN-100G'    ,   50,   36000, 'SNK2706'   , DATE '2027-06-30', 12),
    ( 38, 'PetCare Cầu Giấy'      , 'SNK-JERKY-BEEF-100G'       ,   30,   44000, 'SNK2708'   , DATE '2027-08-31', 7),
    ( 39, 'PetCare Cầu Giấy'      , 'SNK-BONE-S'                ,   50,   16000, 'SNK2706'   , DATE '2027-06-30', 12),
    ( 40, 'PetCare Cầu Giấy'      , 'SNK-CATNIP-BISCUIT'        ,   50,   22000, 'SNK2708'   , DATE '2027-08-31', 12),
    ( 41, 'PetCare Cầu Giấy'      , 'TOY-BALL-RUBBER-S'         ,   50,   16000, NULL        , NULL             , 12),
    ( 42, 'PetCare Cầu Giấy'      , 'TOY-ROPE-KNOT'             ,   50,   29000, NULL        , NULL             , 12),
    ( 43, 'PetCare Cầu Giấy'      , 'TOY-FRISBEE-RUBBER'        ,   30,   44000, NULL        , NULL             , 7),
    ( 44, 'PetCare Cầu Giấy'      , 'TOY-CAT-WAND'              ,   50,   32000, NULL        , NULL             , 12),
    ( 45, 'PetCare Cầu Giấy'      , 'TOY-CAT-TUNNEL'            ,   15,  107000, NULL        , NULL             , 3),
    ( 46, 'PetCare Cầu Giấy'      , 'TOY-SCRATCH-BOARD'         ,   30,   51000, NULL        , NULL             , 7),
    ( 47, 'PetCare Cầu Giấy'      , 'TOY-CAT-LASER'             ,   50,   38000, NULL        , NULL             , 12),
    ( 48, 'PetCare Cầu Giấy'      , 'VS-SUATAM-500'             ,   15,   98000, NULL        , NULL             , 3),
    ( 49, 'PetCare Cầu Giấy'      , 'SH-CAT-SENSITIVE-250'      ,   30,   77000, NULL        , NULL             , 7),
    ( 50, 'PetCare Cầu Giấy'      , 'SH-ANTITICK-250'           ,   30,   94000, NULL        , NULL             , 7),
    ( 51, 'PetCare Cầu Giấy'      , 'WIPE-80'                   ,   30,   40000, NULL        , NULL             , 7),
    ( 52, 'PetCare Cầu Giấy'      , 'EAR-CLEAN-60'              ,   30,   55000, NULL        , NULL             , 7),
    ( 53, 'PetCare Cầu Giấy'      , 'EYE-CLEAN-50'              ,   30,   51000, NULL        , NULL             , 7),
    ( 54, 'PetCare Cầu Giấy'      , 'TOOTH-KIT'                 ,   30,   62000, NULL        , NULL             , 7),
    ( 55, 'PetCare Cầu Giấy'      , 'LITTER-TOFU-6L'            ,   30,   88000, NULL        , NULL             , 7),
    ( 56, 'PetCare Cầu Giấy'      , 'LITTER-BENTONITE-10L'      ,   15,   98000, NULL        , NULL             , 3),
    ( 57, 'PetCare Cầu Giấy'      , 'POOP-BAG-ROLL'             ,   50,   25000, NULL        , NULL             , 12),
    ( 58, 'PetCare Cầu Giấy'      , 'PAD-TRAIN-50'              ,   15,  127000, NULL        , NULL             , 3),
    ( 59, 'PetCare Cầu Giấy'      , 'BRUSH-SLICKER'             ,   30,   58000, NULL        , NULL             , 7),
    ( 60, 'PetCare Cầu Giấy'      , 'NAIL-CLIPPER'              ,   30,   45000, NULL        , NULL             , 7),
    ( 61, 'PetCare Cầu Giấy'      , 'PK-VC-DA-M'                ,   30,   78000, NULL        , NULL             , 7),
    ( 62, 'PetCare Cầu Giấy'      , 'VONG-CO-L'                 ,   30,   55000, NULL        , NULL             , 7),
    ( 63, 'PetCare Cầu Giấy'      , 'DAY-DAT-M'                 ,   30,   62000, NULL        , NULL             , 7),
    ( 64, 'PetCare Cầu Giấy'      , 'YEM-NGUC-S'                ,   30,   72000, NULL        , NULL             , 7),
    ( 65, 'PetCare Cầu Giấy'      , 'YEM-NGUC-M'                ,   30,   81000, NULL        , NULL             , 7),
    ( 66, 'PetCare Cầu Giấy'      , 'BAT-AN-DOI'                ,   30,   58000, NULL        , NULL             , 7),
    ( 67, 'PetCare Cầu Giấy'      , 'AO-THUN-S'                 ,   30,   55000, NULL        , NULL             , 7),
    ( 68, 'PetCare Cầu Giấy'      , 'AO-LEN-MEO'                ,   30,   58000, NULL        , NULL             , 7),
    ( 69, 'PetCare Cầu Giấy'      , 'THE-TEN-KHAC'              ,   50,   23000, NULL        , NULL             , 12),
    ( 70, 'PetCare Cầu Giấy'      , 'RO-MOM-M'                  ,   50,   36000, NULL        , NULL             , 12),
    ( 71, 'PetCare Cầu Giấy'      , 'OM-NEM-M'                  ,   15,  159000, NULL        , NULL             , 3),
    ( 72, 'PetCare Cầu Giấy'      , 'TUI-VC-TRONGSUOT'          ,   15,  208000, NULL        , NULL             , 3),
    ( 73, 'PetCare Cầu Giấy'      , 'LONG-VC-M'                 ,    8,  266000, NULL        , NULL             , 2),
    ( 74, 'PetCare Cầu Giấy'      , 'LONG-VC-L'                 ,    8,  338000, NULL        , NULL             , 2),
    ( 75, 'PetCare Cầu Giấy'      , 'FS-OMEGA3-60'              ,   15,  120000, 'FS2710'    , DATE '2027-10-31', 3),
    ( 76, 'PetCare Cầu Giấy'      , 'FS-LACTO-30'               ,    6,   94000, 'FS2701'    , DATE '2027-01-15', 7),
    ( 77, 'PetCare Cầu Giấy'      , 'FS-LACTO-30'               ,   20,   94000, 'FS2710'    , DATE '2027-10-31', 7),
    ( 78, 'PetCare Cầu Giấy'      , 'FS-JOINT-60'               ,   15,  153000, 'FS2710'    , DATE '2027-10-31', 3),
    ( 79, 'PetCare Cầu Giấy'      , 'FS-SKINCOAT-60'            ,   15,  127000, 'FS2801'    , DATE '2028-01-31', 3),
    ( 80, 'PetCare Cầu Giấy'      , 'FS-MILK-DOG-400'           ,   15,  185000, 'FS2710'    , DATE '2027-10-31', 3),
    ( 81, 'PetCare Cầu Giấy'      , 'FS-MILK-CAT-300'           ,   15,  172000, 'FS2801'    , DATE '2028-01-31', 3),
    ( 82, 'PetCare Cầu Giấy'      , 'FS-LYSINE-GEL-60'          ,   15,  109000, 'FS2710'    , DATE '2027-10-31', 3),
    ( 83, 'PetCare Cầu Giấy'      , 'FS-HAIRBALL-GEL-50'        ,   15,  101000, 'FS2801'    , DATE '2028-01-31', 3),
    ( 84, 'PetCare Cầu Giấy'      , 'TH-TICK-SPOT-S'            ,   15,  107000, 'TH2712'    , DATE '2027-12-31', 3),
    ( 85, 'PetCare Cầu Giấy'      , 'TH-NEXGARD-M'              ,   15,  117000, 'TH2806'    , DATE '2028-06-30', 3),
    ( 86, 'PetCare Cầu Giấy'      , 'TH-EYE-DROP-10'            ,   30,   44000, 'TH2712'    , DATE '2027-12-31', 7),
    ( 87, 'PetCare Cầu Giấy'      , 'TH-EAR-DROP-20'            ,   30,   62000, 'TH2806'    , DATE '2028-06-30', 7),
    ( 88, 'PetCare Cầu Giấy'      , 'TH-WOUND-SPRAY-50'         ,   30,   51000, 'TH2712'    , DATE '2027-12-31', 7),
    ( 89, 'PetCare Cầu Giấy'      , 'TH-DEWORM-TAB'             ,   50,   29000, 'TH2806'    , DATE '2028-06-30', 12),
    ( 90, 'PetCare Cầu Giấy'      , 'CEPH-250'                  ,  120,    7000, 'CEPH2712'  , DATE '2027-12-31', 30),
    ( 91, 'PetCare Cầu Giấy'      , 'MET-250'                   ,  120,    3500, 'MET2806'   , DATE '2028-06-30', 30),
    ( 92, 'PetCare Cầu Giấy'      , 'PRED-5'                    ,  120,    2500, 'PRED2712'  , DATE '2027-12-31', 30),
    ( 93, 'PetCare Cầu Giấy'      , 'DOXY-100'                  ,  120,    5500, 'DOXY2806'  , DATE '2028-06-30', 30),
    ( 94, 'PetCare Cầu Giấy'      , 'ENRO-50'                   ,  120,    6000, 'ENRO2712'  , DATE '2027-12-31', 30),
    ( 95, 'PetCare Cầu Giấy'      , 'FURO-20'                   ,  120,    3000, 'FURO2806'  , DATE '2028-06-30', 30),
    ( 96, 'PetCare Cầu Giấy'      , 'OMEP-20'                   ,  120,    4000, 'OMEP2712'  , DATE '2027-12-31', 30),
    ( 97, 'PetCare Cầu Giấy'      , 'AMOX-CLAV-375'             ,  120,    9000, 'AMOX2806'  , DATE '2028-06-30', 30),
    ( 98, 'PetCare Cầu Giấy'      , 'VAC-NOBIVAC-RABIES'        ,   30,   91000, 'VAC2706'   , DATE '2027-06-30', 7),
    ( 99, 'PetCare Cầu Giấy'      , 'VAC-RABIES-CAT'            ,    8,   98000, 'VAC2702'   , DATE '2027-02-28', 3),
    (100, 'PetCare Cầu Giấy'      , 'VAC-RABIES-CAT'            ,   15,   98000, 'VAC2708'   , DATE '2027-08-31', 3),
    (101, 'PetCare Cầu Giấy'      , 'VAC-EURICAN-DHPPI'         ,   15,  127000, 'VAC2706'   , DATE '2027-06-30', 3),
    (102, 'PetCare Hai Bà Trưng'  , 'WK-PATE-85'                ,   80,   11000, NULL        , NULL             , 20),
    (103, 'PetCare Hai Bà Trưng'  , 'VONG-CO-S'                 ,   20,   42000, NULL        , NULL             , 5),
    (104, 'PetCare Hai Bà Trưng'  , 'TH-AMOX-250'               ,   80,    3000, 'TH2712'    , DATE '2027-12-31', 20),
    (105, 'PetCare Hai Bà Trưng'  , 'VITA-PET'                  ,   20,   78000, 'VITA2806'  , DATE '2028-06-30', 5),
    (106, 'PetCare Hai Bà Trưng'  , 'VC-DHPPI'                  ,   10,  162000, 'VC2703'    , DATE '2027-03-31', 2),
    (107, 'PetCare Hai Bà Trưng'  , 'VC-DHPPI'                  ,   20,  162000, 'VC2709'    , DATE '2027-09-30', 2),
    (108, 'PetCare Hai Bà Trưng'  , 'VAC-FEL4'                  ,   10,  143000, 'VAC2706'   , DATE '2027-06-30', 2),
    (109, 'PetCare Hai Bà Trưng'  , 'RC-MINI-PUPPY-2KG'         ,    5,  338000, 'RC2709'    , DATE '2027-09-30', 2),
    (110, 'PetCare Hai Bà Trưng'  , 'RC-MEDIUM-ADULT-4KG'       ,    5,  507000, 'RC2712'    , DATE '2027-12-31', 2),
    (111, 'PetCare Hai Bà Trưng'  , 'RC-POODLE-ADULT-500G'      ,   10,  107000, 'RC2803'    , DATE '2028-03-31', 2),
    (112, 'PetCare Hai Bà Trưng'  , 'RC-GOLDEN-ADULT-3KG'       ,    5,  578000, 'RC2709'    , DATE '2027-09-30', 2),
    (113, 'PetCare Hai Bà Trưng'  , 'PED-ADULT-BEEF-1.5KG'      ,   20,   81000, 'PED2712'   , DATE '2027-12-31', 5),
    (114, 'PetCare Hai Bà Trưng'  , 'PED-PUPPY-CHICKEN-1.5KG'   ,   20,   88000, 'PED2803'   , DATE '2028-03-31', 5),
    (115, 'PetCare Hai Bà Trưng'  , 'PED-POUCH-CHICKEN-130G'    ,   80,   11000, 'PED2709'   , DATE '2027-09-30', 20),
    (116, 'PetCare Hai Bà Trưng'  , 'SH-PUPPY-3KG'              ,   10,  192000, 'SH2712'    , DATE '2027-12-31', 2),
    (117, 'PetCare Hai Bà Trưng'  , 'MG-MINI-ADULT-800G'        ,   10,  127000, 'MG2803'    , DATE '2028-03-31', 2),
    (118, 'PetCare Hai Bà Trưng'  , 'ANF-ORGANIC-PUPPY-2KG'     ,    5,  481000, 'ANF2709'   , DATE '2027-09-30', 2),
    (119, 'PetCare Hai Bà Trưng'  , 'RC-INDOOR-CAT-2KG'         ,    5,  364000, 'RC2712'    , DATE '2027-12-31', 2),
    (120, 'PetCare Hai Bà Trưng'  , 'RC-KITTEN-2KG'             ,    5,  384000, 'RC2803'    , DATE '2028-03-31', 2),
    (121, 'PetCare Hai Bà Trưng'  , 'RC-STERILISED-2KG'         ,    5,  396000, 'RC2709'    , DATE '2027-09-30', 2),
    (122, 'PetCare Hai Bà Trưng'  , 'RC-PERSIAN-2KG'            ,    5,  403000, 'RC2712'    , DATE '2027-12-31', 2),
    (123, 'PetCare Hai Bà Trưng'  , 'WK-ADULT-TUNA-1.2KG'       ,   20,   62000, 'WK2803'    , DATE '2028-03-31', 5),
    (124, 'PetCare Hai Bà Trưng'  , 'WK-KITTEN-1.1KG'           ,   20,   64000, 'WK2709'    , DATE '2027-09-30', 5),
    (125, 'PetCare Hai Bà Trưng'  , 'WK-PATE-SALMON-85'         ,   80,   11000, 'WK2712'    , DATE '2027-12-31', 20),
    (126, 'PetCare Hai Bà Trưng'  , 'WK-PATE-TUNA-85'           ,   80,   11000, 'WK2803'    , DATE '2028-03-31', 20),
    (127, 'PetCare Hai Bà Trưng'  , 'MEO-TUNA-1.2KG'            ,   20,   60000, 'MEO2709'   , DATE '2027-09-30', 5),
    (128, 'PetCare Hai Bà Trưng'  , 'MEO-KITTEN-1.1KG'          ,   20,   64000, 'MEO2712'   , DATE '2027-12-31', 5),
    (129, 'PetCare Hai Bà Trưng'  , 'MEO-GOLD-INDOOR-1.2KG'     ,   20,   81000, 'MEO2803'   , DATE '2028-03-31', 5),
    (130, 'PetCare Hai Bà Trưng'  , 'KC-ADULT-SEAFOOD-1.4KG'    ,   20,   55000, 'KC2709'    , DATE '2027-09-30', 5),
    (131, 'PetCare Hai Bà Trưng'  , 'RC-FIT32-2KG'              ,    5,  380000, 'RC2712'    , DATE '2027-12-31', 2),
    (132, 'PetCare Hai Bà Trưng'  , 'PED-DENTASTIX-S'           ,   20,   51000, 'PED2706'   , DATE '2027-06-30', 5),
    (133, 'PetCare Hai Bà Trưng'  , 'PED-DENTASTIX-M'           ,   20,   64000, 'PED2708'   , DATE '2027-08-31', 5),
    (134, 'PetCare Hai Bà Trưng'  , 'MEO-CREAMY-TUNA-4X15G'     ,   33,   23000, 'MEO2706'   , DATE '2027-06-30', 8),
    (135, 'PetCare Hai Bà Trưng'  , 'SNK-JERKY-CHICKEN-100G'    ,   33,   36000, 'SNK2708'   , DATE '2027-08-31', 8),
    (136, 'PetCare Hai Bà Trưng'  , 'SNK-JERKY-BEEF-100G'       ,   20,   44000, 'SNK2706'   , DATE '2027-06-30', 5),
    (137, 'PetCare Hai Bà Trưng'  , 'SNK-BONE-S'                ,   33,   16000, 'SNK2708'   , DATE '2027-08-31', 8),
    (138, 'PetCare Hai Bà Trưng'  , 'SNK-CATNIP-BISCUIT'        ,   33,   22000, 'SNK2706'   , DATE '2027-06-30', 8),
    (139, 'PetCare Hai Bà Trưng'  , 'TOY-BALL-RUBBER-S'         ,   33,   16000, NULL        , NULL             , 8),
    (140, 'PetCare Hai Bà Trưng'  , 'TOY-ROPE-KNOT'             ,   33,   29000, NULL        , NULL             , 8),
    (141, 'PetCare Hai Bà Trưng'  , 'TOY-FRISBEE-RUBBER'        ,   20,   44000, NULL        , NULL             , 5),
    (142, 'PetCare Hai Bà Trưng'  , 'TOY-CAT-WAND'              ,   33,   32000, NULL        , NULL             , 8),
    (143, 'PetCare Hai Bà Trưng'  , 'TOY-SCRATCH-BOARD'         ,   20,   51000, NULL        , NULL             , 5),
    (144, 'PetCare Hai Bà Trưng'  , 'TOY-CAT-LASER'             ,   33,   38000, NULL        , NULL             , 8),
    (145, 'PetCare Hai Bà Trưng'  , 'VS-SUATAM-500'             ,   10,   98000, NULL        , NULL             , 2),
    (146, 'PetCare Hai Bà Trưng'  , 'SH-CAT-SENSITIVE-250'      ,   20,   77000, NULL        , NULL             , 5),
    (147, 'PetCare Hai Bà Trưng'  , 'SH-ANTITICK-250'           ,   20,   94000, NULL        , NULL             , 5),
    (148, 'PetCare Hai Bà Trưng'  , 'WIPE-80'                   ,   20,   40000, NULL        , NULL             , 5),
    (149, 'PetCare Hai Bà Trưng'  , 'EAR-CLEAN-60'              ,   20,   55000, NULL        , NULL             , 5),
    (150, 'PetCare Hai Bà Trưng'  , 'EYE-CLEAN-50'              ,   20,   51000, NULL        , NULL             , 5),
    (151, 'PetCare Hai Bà Trưng'  , 'TOOTH-KIT'                 ,   20,   62000, NULL        , NULL             , 5),
    (152, 'PetCare Hai Bà Trưng'  , 'LITTER-TOFU-6L'            ,    4,   88000, NULL        , NULL             , 8),
    (153, 'PetCare Hai Bà Trưng'  , 'LITTER-BENTONITE-10L'      ,   10,   98000, NULL        , NULL             , 2),
    (154, 'PetCare Hai Bà Trưng'  , 'POOP-BAG-ROLL'             ,   33,   25000, NULL        , NULL             , 8),
    (155, 'PetCare Hai Bà Trưng'  , 'PAD-TRAIN-50'              ,   10,  127000, NULL        , NULL             , 2),
    (156, 'PetCare Hai Bà Trưng'  , 'BRUSH-SLICKER'             ,   20,   58000, NULL        , NULL             , 5),
    (157, 'PetCare Hai Bà Trưng'  , 'NAIL-CLIPPER'              ,   20,   45000, NULL        , NULL             , 5),
    (158, 'PetCare Hai Bà Trưng'  , 'PK-VC-DA-M'                ,   20,   78000, NULL        , NULL             , 5),
    (159, 'PetCare Hai Bà Trưng'  , 'VONG-CO-L'                 ,   20,   55000, NULL        , NULL             , 5),
    (160, 'PetCare Hai Bà Trưng'  , 'DAY-DAT-M'                 ,   20,   62000, NULL        , NULL             , 5),
    (161, 'PetCare Hai Bà Trưng'  , 'YEM-NGUC-S'                ,   20,   72000, NULL        , NULL             , 5),
    (162, 'PetCare Hai Bà Trưng'  , 'YEM-NGUC-M'                ,   20,   81000, NULL        , NULL             , 5),
    (163, 'PetCare Hai Bà Trưng'  , 'BAT-AN-DOI'                ,   20,   58000, NULL        , NULL             , 5),
    (164, 'PetCare Hai Bà Trưng'  , 'AO-THUN-S'                 ,   20,   55000, NULL        , NULL             , 5),
    (165, 'PetCare Hai Bà Trưng'  , 'AO-LEN-MEO'                ,   20,   58000, NULL        , NULL             , 5),
    (166, 'PetCare Hai Bà Trưng'  , 'THE-TEN-KHAC'              ,   33,   23000, NULL        , NULL             , 8),
    (167, 'PetCare Hai Bà Trưng'  , 'RO-MOM-M'                  ,   33,   36000, NULL        , NULL             , 8),
    (168, 'PetCare Hai Bà Trưng'  , 'OM-NEM-M'                  ,   10,  159000, NULL        , NULL             , 2),
    (169, 'PetCare Hai Bà Trưng'  , 'TUI-VC-TRONGSUOT'          ,   10,  208000, NULL        , NULL             , 2),
    (170, 'PetCare Hai Bà Trưng'  , 'LONG-VC-M'                 ,    5,  266000, NULL        , NULL             , 2),
    (171, 'PetCare Hai Bà Trưng'  , 'BALO-PHI-HANH'             ,   10,  247000, NULL        , NULL             , 2),
    (172, 'PetCare Hai Bà Trưng'  , 'FS-OMEGA3-60'              ,   10,  120000, 'FS2801'    , DATE '2028-01-31', 2),
    (173, 'PetCare Hai Bà Trưng'  , 'FS-LACTO-30'               ,   20,   94000, 'FS2710'    , DATE '2027-10-31', 5),
    (174, 'PetCare Hai Bà Trưng'  , 'FS-JOINT-60'               ,    3,  153000, 'FS2801'    , DATE '2028-01-31', 5),
    (175, 'PetCare Hai Bà Trưng'  , 'FS-SKINCOAT-60'            ,   10,  127000, 'FS2710'    , DATE '2027-10-31', 2),
    (176, 'PetCare Hai Bà Trưng'  , 'FS-MILK-DOG-400'           ,   10,  185000, 'FS2801'    , DATE '2028-01-31', 2),
    (177, 'PetCare Hai Bà Trưng'  , 'FS-MILK-CAT-300'           ,   10,  172000, 'FS2710'    , DATE '2027-10-31', 2),
    (178, 'PetCare Hai Bà Trưng'  , 'FS-LYSINE-GEL-60'          ,   10,  109000, 'FS2801'    , DATE '2028-01-31', 2),
    (179, 'PetCare Hai Bà Trưng'  , 'FS-HAIRBALL-GEL-50'        ,   10,  101000, 'FS2710'    , DATE '2027-10-31', 2),
    (180, 'PetCare Hai Bà Trưng'  , 'TH-TICK-SPOT-S'            ,   10,  107000, 'TH2806'    , DATE '2028-06-30', 2),
    (181, 'PetCare Hai Bà Trưng'  , 'TH-NEXGARD-M'              ,   10,  117000, 'TH2712'    , DATE '2027-12-31', 2),
    (182, 'PetCare Hai Bà Trưng'  , 'TH-EYE-DROP-10'            ,   20,   44000, 'TH2806'    , DATE '2028-06-30', 5),
    (183, 'PetCare Hai Bà Trưng'  , 'TH-EAR-DROP-20'            ,   20,   62000, 'TH2712'    , DATE '2027-12-31', 5),
    (184, 'PetCare Hai Bà Trưng'  , 'TH-WOUND-SPRAY-50'         ,   20,   51000, 'TH2806'    , DATE '2028-06-30', 5),
    (185, 'PetCare Hai Bà Trưng'  , 'TH-DEWORM-TAB'             ,   33,   29000, 'TH2712'    , DATE '2027-12-31', 8),
    (186, 'PetCare Hai Bà Trưng'  , 'MET-250'                   ,  100,    3500, 'MET2701'   , DATE '2027-01-31', 20),
    (187, 'PetCare Hai Bà Trưng'  , 'PRED-5'                    ,   80,    2500, 'PRED2806'  , DATE '2028-06-30', 20),
    (188, 'PetCare Hai Bà Trưng'  , 'DOXY-100'                  ,   80,    5500, 'DOXY2712'  , DATE '2027-12-31', 20),
    (189, 'PetCare Hai Bà Trưng'  , 'ENRO-50'                   ,   80,    6000, 'ENRO2806'  , DATE '2028-06-30', 20),
    (190, 'PetCare Hai Bà Trưng'  , 'FURO-20'                   ,   80,    3000, 'FURO2712'  , DATE '2027-12-31', 20),
    (191, 'PetCare Hai Bà Trưng'  , 'OMEP-20'                   ,   80,    4000, 'OMEP2806'  , DATE '2028-06-30', 20),
    (192, 'PetCare Hai Bà Trưng'  , 'AMOX-CLAV-375'             ,   80,    9000, 'AMOX2712'  , DATE '2027-12-31', 20),
    (193, 'PetCare Hai Bà Trưng'  , 'VAC-NOBIVAC-RABIES'        ,   20,   91000, 'VAC2709'   , DATE '2027-09-30', 5),
    (194, 'PetCare Hai Bà Trưng'  , 'VAC-RABIES-CAT'            ,   10,   98000, 'VAC2706'   , DATE '2027-06-30', 2),
    (195, 'PetCare Hai Bà Trưng'  , 'VAC-EURICAN-DHPPI'         ,   10,  127000, 'VAC2709'   , DATE '2027-09-30', 2),
    (196, 'PetCare Hai Bà Trưng'  , 'VAC-PUREVAX-FEL4'          ,   10,  153000, 'VAC2706'   , DATE '2027-06-30', 2);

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
