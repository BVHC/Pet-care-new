-- Tạo ADMIN đầu tiên cho DB dev (chạy MỘT LẦN, sau khi BE đã khởi động lần đầu để Flyway tạo bảng).
-- ADMIN không có endpoint tạo và không được seed (docs/architecture/system-overview.md mục 1, hàng Database):
-- dev tự tạo bằng SQL, GỒM CẢ dòng staff_profiles (nhân viên thiếu dòng này thì GET /api/me trả 500).
--
-- Cách chạy (container tên petcare-postgres, DB petcare, user postgres — mặc định của docker-compose.yml / .env.example):
--   docker cp FE/scripts/seed-dev/create-admin.sql petcare-postgres:/tmp/create-admin.sql
--   docker exec petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 -f /tmp/create-admin.sql
-- Dùng docker cp + -f thay vì pipe để tiếng Việt trong file không bị PowerShell 5.1 làm hỏng bảng mã.
-- Kiểm tra:
--   docker exec petcare-postgres psql -U postgres -d petcare -c "SELECT id, email, role, status, must_change_password FROM accounts"
--
-- Đổi email / mật khẩu: sửa ở đây VÀ đặt SEED_ADMIN_EMAIL / SEED_ADMIN_PASSWORD khi chạy seed (cli.ts).
-- Mật khẩu dưới đây trùng DEV_PASSWORD trong data.ts, đạt chính sách BR-TK-03 (>= 8 ký tự, có chữ và số). Chỉ dùng cho dev.
--
-- - pgcrypto: crypt(.., gen_salt('bf', 10)) ra băm BCrypt dạng "$2a$10$…"; BCryptPasswordEncoder của Spring (PasswordConfig,
--   strength 10) nhận cả $2a$, $2b$, $2y$. Phần mở rộng đi kèm image postgres:17 (cùng nhóm contrib với btree_gist mà V1 dùng).
-- - must_change_password = false: ADMIN không được bắt đổi mật khẩu lần đầu, vì seed dùng token này gọi POST /api/staff
--   mà BR-TK-17 chặn mọi API khác cho tới khi đổi mật khẩu.
-- - ON CONFLICT (email) DO NOTHING: chạy lại không lỗi và không tạo trùng (CTE không trả dòng thì staff_profiles cũng không thêm).
-- - branch_id để NULL: ADMIN không thuộc chi nhánh (BR-QT-03).

CREATE EXTENSION IF NOT EXISTS pgcrypto;

WITH new_admin AS (
    INSERT INTO accounts (email, phone, password_hash, role, status, must_change_password)
    VALUES ('admin@petcare.local', '0900000000', crypt('Petcare@2026', gen_salt('bf', 10)), 'ADMIN', 'ACTIVE', false)
    ON CONFLICT (email) DO NOTHING
    RETURNING id
)
INSERT INTO staff_profiles (account_id, full_name)
SELECT id, 'Quản trị hệ thống' FROM new_admin;
