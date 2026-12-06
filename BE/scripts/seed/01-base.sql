-- =====================================================================================================================
-- 01-base.sql — dữ liệu nền: nhân viên, chi nhánh, dịch vụ, chuồng, khách, địa chỉ, thú cưng.
-- Chạy trên DB VỪA DỰNG (Flyway V1…V68 đã chạy, chưa có chi nhánh nào). Hướng dẫn: README.md cùng thư mục.
--
--   docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction \
--       < BE/scripts/seed/01-base.sql
--
-- Mật khẩu mọi tài khoản: Petcare123 (BCrypt cost 10, cùng hash với tài khoản cũ nguyenmanhlc10@gmail.com).
-- Email dạng ho_ten@gmail.com là GIẢ: BE phải gửi mail qua Mailpit (.env MAIL_HOST=mailpit), không qua Gmail.
-- Id không ghi cứng: mọi khóa ngoại tra theo email / tên / mã.
-- =====================================================================================================================

-- Từ chối chạy trên DB đã có dữ liệu nghiệp vụ (chạy lại = dựng lại volume, xem README).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM branches) OR EXISTS (SELECT 1 FROM accounts) THEN
        RAISE EXCEPTION 'DB đã có dữ liệu (branches / accounts không trống): chỉ chạy 01-base.sql trên DB vừa dựng';
    END IF;
END $$;

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. Tài khoản nhân viên + hồ sơ (A03–A08). CHECK: nhân viên bắt buộc có phone, CUSTOMER thì phone NULL.
--    ADMIN / SUPER_MANAGER không thuộc chi nhánh (branch_id NULL); A05–A08 thuộc đúng 1 chi nhánh (gán ở mục 3).
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TEMP TABLE seed_staff (
    email      text PRIMARY KEY,
    full_name  text NOT NULL,
    role       text NOT NULL,
    phone      text NOT NULL,
    branch     text,           -- tên chi nhánh (mục 2), NULL cho ADMIN / SUPER_MANAGER
    specialty  text,
    bio        text
) ON COMMIT DROP;

INSERT INTO seed_staff VALUES
    ('nguyen_quoc_bao@gmail.com',  'Nguyễn Quốc Bảo',  'ADMIN',          '0912000001', NULL, NULL, NULL),
    ('tran_thi_thu_ha@gmail.com',  'Trần Thị Thu Hà',  'SUPER_MANAGER',  '0912000002', NULL, NULL, 'Quản lý toàn chuỗi PetCare'),
    -- PetCare Cầu Giấy
    ('le_van_hung@gmail.com',      'Lê Văn Hùng',      'BRANCH_MANAGER', '0912000011', 'PetCare Cầu Giấy', NULL, 'Quản lý chi nhánh Cầu Giấy'),
    ('pham_thi_mai@gmail.com',     'Phạm Thị Mai',     'RECEPTIONIST',   '0912000012', 'PetCare Cầu Giấy', NULL, NULL),
    ('vu_ngoc_anh@gmail.com',      'Vũ Ngọc Anh',      'RECEPTIONIST',   '0912000013', 'PetCare Cầu Giấy', NULL, NULL),
    ('dang_minh_khoi@gmail.com',   'Đặng Minh Khôi',   'VET',            '0912000014', 'PetCare Cầu Giấy', 'Nội khoa', 'Bác sĩ thú y 8 năm kinh nghiệm nội khoa chó mèo'),
    ('bui_thi_hang@gmail.com',     'Bùi Thị Hằng',     'VET',            '0912000015', 'PetCare Cầu Giấy', 'Da liễu', 'Chuyên điều trị bệnh da và ký sinh trùng'),
    ('ngo_van_tai@gmail.com',      'Ngô Văn Tài',      'CARETAKER',      '0912000016', 'PetCare Cầu Giấy', NULL, NULL),
    ('do_thi_lan@gmail.com',       'Đỗ Thị Lan',       'CARETAKER',      '0912000017', 'PetCare Cầu Giấy', NULL, NULL),
    -- PetCare Hai Bà Trưng
    ('hoang_duc_minh@gmail.com',   'Hoàng Đức Minh',   'BRANCH_MANAGER', '0912000021', 'PetCare Hai Bà Trưng', NULL, 'Quản lý chi nhánh Hai Bà Trưng'),
    ('nguyen_thi_huong@gmail.com', 'Nguyễn Thị Hương', 'RECEPTIONIST',   '0912000022', 'PetCare Hai Bà Trưng', NULL, NULL),
    ('trinh_thu_trang@gmail.com',  'Trịnh Thu Trang',  'RECEPTIONIST',   '0912000023', 'PetCare Hai Bà Trưng', NULL, NULL),
    ('phan_quang_huy@gmail.com',   'Phan Quang Huy',   'VET',            '0912000024', 'PetCare Hai Bà Trưng', 'Ngoại khoa', 'Bác sĩ thú y chuyên ngoại khoa, chỉnh hình'),
    ('ly_thi_ngoc@gmail.com',      'Lý Thị Ngọc',      'VET',            '0912000025', 'PetCare Hai Bà Trưng', 'Tiêm chủng', 'Phụ trách tiêm phòng và tư vấn dinh dưỡng'),
    ('dinh_van_long@gmail.com',    'Đinh Văn Long',    'CARETAKER',      '0912000026', 'PetCare Hai Bà Trưng', NULL, NULL),
    ('mai_thi_thao@gmail.com',     'Mai Thị Thảo',     'CARETAKER',      '0912000027', 'PetCare Hai Bà Trưng', NULL, NULL);

-- Hash BCrypt của "Petcare123" (copy từ tài khoản nguyenmanhlc10@gmail.com trước khi xóa volume, 01/12/2026).
CREATE TEMP TABLE seed_secret (password_hash text NOT NULL) ON COMMIT DROP;
INSERT INTO seed_secret VALUES ('$2a$10$w4xXvVrCFO5ltXAjIPKz9eunR6l8tBfT/wsGrszKQcA6AShmtOCUK');

INSERT INTO accounts (email, phone, password_hash, role, status, must_change_password)
SELECT s.email, s.phone, (SELECT password_hash FROM seed_secret), s.role, 'ACTIVE', false
FROM seed_staff s;

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. Chi nhánh (BR-CN-01): ACTIVE cần có BRANCH_MANAGER (BR-QT-04) + giờ mở cửa (BR-CN-02) — cả hai tạo ngay dưới.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO branches (name, address, phone, latitude, longitude, status, accepts_after_hours_emergency, activated_at)
VALUES
    ('PetCare Cầu Giấy',     '125 Trần Duy Hưng, Trung Hòa, Cầu Giấy, Hà Nội', '02437001001', 21.009800, 105.800700, 'ACTIVE', true,  now()),
    ('PetCare Hai Bà Trưng', '88 Bạch Mai, Cầu Dền, Hai Bà Trưng, Hà Nội',     '02437002002', 21.001000, 105.851000, 'ACTIVE', false, now());

-- 3. Hồ sơ nhân viên (bắt buộc: thiếu thì GET /api/me trả 500).
INSERT INTO staff_profiles (account_id, full_name, branch_id, specialty, bio)
SELECT a.id, s.full_name, b.id, s.specialty, s.bio
FROM seed_staff s
JOIN accounts a ON a.email = s.email
LEFT JOIN branches b ON b.name = s.branch;

-- 4. Giờ mở cửa: day_of_week 1 = thứ Hai … 7 = Chủ nhật; T2–T7 hai ca, CN chỉ sáng. Hiệu lực từ đầu năm.
INSERT INTO opening_hours (branch_id, effective_from, day_of_week, open_1, close_1, open_2, close_2)
SELECT b.id, DATE '2026-01-01', d,
       TIME '08:00', TIME '12:00',
       CASE WHEN d < 7 THEN TIME '13:30' END,
       CASE WHEN d < 7 THEN TIME '19:00' END
FROM branches b CROSS JOIN generate_series(1, 7) AS d;

-- 5. Quota mặc định theo nhóm (BR-LH-03), người cập nhật = SUPER_MANAGER.
INSERT INTO branch_quota_defaults (branch_id, service_group, default_quota, updated_by)
SELECT b.id, g.grp, g.quota, (SELECT id FROM accounts WHERE email = 'tran_thi_thu_ha@gmail.com')
FROM branches b
CROSS JOIN (VALUES ('MEDICAL', 4), ('GROOMING', 2)) AS g(grp, quota);

-- ---------------------------------------------------------------------------------------------------------------------
-- 6. Dịch vụ (BR-SP-04, BR-SP-06). price_is_from mặc định TRUE ở DB → ghi rõ từng dòng.
--    MEDICAL bắt buộc medical_type (EXAM / VACCINE); không dùng SURGERY (ADR-0125). BOARDING = loại chuồng, giá/đêm > 0.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO services (name, service_group, medical_type, price, price_is_from, description) VALUES
    ('Khám tổng quát',  'MEDICAL',  'EXAM',    150000, false, 'Khám lâm sàng tổng quát, tư vấn sức khỏe và dinh dưỡng'),
    ('Tái khám',        'MEDICAL',  'EXAM',    100000, false, 'Khám lại theo hẹn của bác sĩ'),
    ('Tiêm phòng',      'MEDICAL',  'VACCINE',  50000, false, 'Phí khám và tiêm; giá vaccine tính riêng theo loại'),
    ('Tắm vệ sinh',     'GROOMING', NULL,      150000, true,  'Tắm, sấy, vệ sinh tai, cắt móng; giá theo cân nặng'),
    ('Cắt tỉa lông',    'GROOMING', NULL,      250000, true,  'Cắt tỉa tạo kiểu, đã gồm tắm; giá theo giống và cân nặng'),
    ('Chuồng chó nhỏ',  'BOARDING', NULL,      150000, false, 'Lưu trú cho chó đến 10 kg, giá mỗi đêm'),
    ('Chuồng chó lớn',  'BOARDING', NULL,      250000, false, 'Lưu trú cho chó đến 40 kg, giá mỗi đêm'),
    ('Chuồng mèo',      'BOARDING', NULL,      120000, false, 'Lưu trú cho mèo đến 8 kg, giá mỗi đêm');

INSERT INTO kennel_types (service_id, species, max_weight_kg)
SELECT s.id, k.species, k.max_kg
FROM (VALUES ('Chuồng chó nhỏ', 'DOG', 10.00), ('Chuồng chó lớn', 'DOG', 40.00), ('Chuồng mèo', 'CAT', 8.00))
     AS k(service_name, species, max_kg)
JOIN services s ON s.name = k.service_name;

-- 7. Bật mọi dịch vụ ở cả hai chi nhánh (UC33).
INSERT INTO branch_services (branch_id, service_id, is_enabled)
SELECT b.id, s.id, true FROM branches b CROSS JOIN services s;

-- 8. Chuồng cụ thể: 3 chuồng mỗi loại mỗi chi nhánh (S = chó nhỏ, L = chó lớn, C = mèo).
INSERT INTO kennels (branch_id, kennel_type_id, code, status)
SELECT b.id, s.id, k.prefix || lpad(n::text, 2, '0'), 'AVAILABLE'
FROM branches b
CROSS JOIN (VALUES ('Chuồng chó nhỏ', 'S'), ('Chuồng chó lớn', 'L'), ('Chuồng mèo', 'C')) AS k(service_name, prefix)
JOIN services s ON s.name = k.service_name
CROSS JOIN generate_series(1, 3) AS n;

-- ---------------------------------------------------------------------------------------------------------------------
-- 9. Khách hàng (nguyên tắc 1: customers là gốc, account tùy chọn).
--    ONLINE: có tài khoản CUSTOMER (phone của account NULL), đã xác thực email (ACTIVE), không chờ quyết định liên kết.
--    COUNTER: không tài khoản, bắt buộc phone; 2 khách không email (để ST04 / ST18 sinh Care Task gọi điện).
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TEMP TABLE seed_customer (
    full_name text PRIMARY KEY,
    email     text,
    phone     text,
    channel   text NOT NULL,
    address   text,           -- địa chỉ giao hàng mặc định (khách ONLINE)
    ward      text,
    province  text
) ON COMMIT DROP;

INSERT INTO seed_customer VALUES
    ('Nguyễn Minh Anh', 'nguyen_minh_anh@gmail.com', '0905111001', 'ONLINE',  '15 Nguyễn Khang', 'Yên Hòa',   'Hà Nội'),
    ('Trần Gia Huy',    'tran_gia_huy@gmail.com',    '0905111002', 'ONLINE',  '42 Láng Hạ',      'Láng Hạ',   'Hà Nội'),
    ('Lê Thị Hoa',      'le_thi_hoa@gmail.com',      '0905111003', 'ONLINE',  '7 Minh Khai',     'Minh Khai', 'Hà Nội'),
    ('Phạm Quốc Việt',  'pham_quoc_viet@gmail.com',  '0905111004', 'ONLINE',  '210 Kim Mã',      'Kim Mã',    'Hà Nội'),
    ('Võ Thị Bích',     'vo_thi_bich@gmail.com',     '0905111005', 'COUNTER', NULL, NULL, NULL),
    ('Hồ Văn Nam',      'ho_van_nam@gmail.com',      '0905111006', 'COUNTER', NULL, NULL, NULL),
    ('Đào Thị Cúc',     NULL,                        '0905111007', 'COUNTER', NULL, NULL, NULL),
    ('Lương Văn Đức',   NULL,                        '0905111008', 'COUNTER', NULL, NULL, NULL);

INSERT INTO accounts (email, phone, password_hash, role, status, must_change_password)
SELECT c.email, NULL, (SELECT password_hash FROM seed_secret), 'CUSTOMER', 'ACTIVE', false
FROM seed_customer c WHERE c.channel = 'ONLINE';

-- Khách tại quầy do lễ tân Cầu Giấy tạo.
INSERT INTO customers (account_id, full_name, phone, email, created_channel, created_by, link_decision_pending)
SELECT a.id, c.full_name, c.phone, c.email, c.channel,
       CASE WHEN c.channel = 'COUNTER' THEN (SELECT id FROM accounts WHERE email = 'pham_thi_mai@gmail.com') END,
       false
FROM seed_customer c
LEFT JOIN accounts a ON a.email = c.email AND c.channel = 'ONLINE';

INSERT INTO addresses (customer_id, receiver_name, receiver_phone, address_line, ward, province, is_default)
SELECT cu.id, c.full_name, c.phone, c.address, c.ward, c.province, true
FROM seed_customer c JOIN customers cu ON cu.full_name = c.full_name
WHERE c.address IS NOT NULL;

-- ---------------------------------------------------------------------------------------------------------------------
-- 10. Thú cưng: chó / mèo / loài khác, nhiều độ tuổi (Bông, Kiki < 12 tuần để thử tuổi tối thiểu của phác đồ).
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO pets (customer_id, name, species, sex, breed, birth_date, birth_date_estimated, color, is_neutered)
SELECT cu.id, p.name, p.species, p.sex, p.breed, p.birth_date, p.estimated, p.color, p.neutered
FROM (VALUES
    ('Nguyễn Minh Anh', 'Lu',    'DOG',   'MALE',   'Poodle',            DATE '2023-03-10', false, 'Nâu đỏ',     true),
    ('Nguyễn Minh Anh', 'Mochi', 'CAT',   'FEMALE', 'Anh lông ngắn',     DATE '2024-06-01', false, 'Xám xanh',   false),
    ('Trần Gia Huy',    'Bông',  'DOG',   'FEMALE', 'Phốc sóc',          DATE '2026-10-01', false, 'Trắng kem',  false),
    ('Lê Thị Hoa',      'Miu',   'CAT',   'FEMALE', 'Mèo ta',            DATE '2022-01-01', true,  'Tam thể',    true),
    ('Phạm Quốc Việt',  'Rex',   'DOG',   'MALE',   'Golden Retriever',  DATE '2021-08-15', false, 'Vàng',       true),
    ('Phạm Quốc Việt',  'Na',    'DOG',   'FEMALE', 'Corgi',             DATE '2025-02-20', false, 'Vàng trắng', false),
    ('Võ Thị Bích',     'Tom',   'CAT',   'MALE',   'Ba Tư',             DATE '2023-11-11', false, 'Trắng',      true),
    ('Hồ Văn Nam',      'Kiki',  'DOG',   'FEMALE', 'Chihuahua',         DATE '2026-09-20', false, 'Đen nâu',    false),
    ('Đào Thị Cúc',     'Vàng',  'DOG',   'MALE',   'Chó ta',            DATE '2020-01-01', true,  'Vàng',       false),
    ('Đào Thị Cúc',     'Mướp',  'CAT',   'FEMALE', 'Mèo ta',            DATE '2024-01-01', true,  'Mướp xám',   false),
    ('Lương Văn Đức',   'Mực',   'DOG',   'MALE',   'Phú Quốc',          DATE '2022-05-05', false, 'Đen',        false),
    ('Lương Văn Đức',   'Sữa',   'OTHER', 'FEMALE', 'Thỏ Hà Lan',        DATE '2025-04-01', false, 'Trắng',      false)
) AS p(owner, name, species, sex, breed, birth_date, estimated, color, neutered)
JOIN customers cu ON cu.full_name = p.owner;

-- Tóm tắt (hiện ra khi chạy).
SELECT 'accounts' AS bang, count(*) FROM accounts
UNION ALL SELECT 'staff_profiles', count(*) FROM staff_profiles
UNION ALL SELECT 'branches', count(*) FROM branches
UNION ALL SELECT 'opening_hours', count(*) FROM opening_hours
UNION ALL SELECT 'services', count(*) FROM services
UNION ALL SELECT 'kennels', count(*) FROM kennels
UNION ALL SELECT 'customers', count(*) FROM customers
UNION ALL SELECT 'addresses', count(*) FROM addresses
UNION ALL SELECT 'pets', count(*) FROM pets;
