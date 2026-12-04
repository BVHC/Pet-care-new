# Pet Care Ecosystem — ERD

> Thiết kế bảng vật lý, đi kèm `business-rules.md`, `state-machine.md`, `domain-model.md`, `use-case.md`. File này là tầng thấp nhất: **chỉ cụ thể hóa** model đã có trong `domain-model.md` thành bảng, cột, khóa, ràng buộc và index. Không thêm nghiệp vụ mới.
>
> **Thứ tự nguồn gốc khi mâu thuẫn:** `business-rules.md` → `state-machine.md` → `domain-model.md` → file này. Chỗ nào file này phải tự quyết định (vì tài liệu trên chưa nói) được đánh dấu **[ERD]**; các quyết định đã chốt ở tầng trên được ghi ở mục *Nhật ký quyết định* cuối file.
>

## 0. Quy ước

**Hệ quản trị:** viết theo PostgreSQL 15+. Nếu dùng MySQL 8: `BIGINT GENERATED ALWAYS AS IDENTITY` → `BIGINT AUTO_INCREMENT`; `TIMESTAMPTZ` → `DATETIME` (lưu UTC); `JSONB` → `JSON`; partial unique index → cột sinh (generated column) + unique index; `CHECK` vẫn dùng được.

**Đặt tên:** bảng `snake_case` số nhiều, cột `snake_case`. Khóa chính luôn là `id BIGINT` tự tăng, trừ bảng 1–1 dùng luôn khóa ngoại làm khóa chính. Khóa ngoại đặt tên `<bảng số ít>_id`.

**Cột chung [ERD]:** mọi bảng ROOT, PART, REF có `created_at TIMESTAMPTZ NOT NULL DEFAULT now()` và `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`. Bảng LOG chỉ có `created_at`. Các cột này không lặp lại trong bảng chi tiết bên dưới.

**Kiểu dữ liệu [ERD]:**

| Loại dữ liệu | Kiểu | Lý do |
|---|---|---|
| Tiền | `BIGINT` (đơn vị đồng) | VND không có phần lẻ; tránh sai số số thực |
| Thời điểm | `TIMESTAMPTZ` | Lưu UTC, hiển thị theo `Asia/Ho_Chi_Minh` |
| Ngày nghiệp vụ (ngày hẹn, ngày tiêm, ngày nhận/trả) | `DATE` | Hiểu theo giờ Việt Nam (BR-BC-01) |
| Giờ trong ngày | `TIME` | Giờ mở cửa, khung giờ |
| Cân nặng | `NUMERIC(6,2)` | kg, 2 chữ số lẻ |
| Trạng thái, loại | `VARCHAR(30)` + `CHECK` | Dễ thêm giá trị hơn kiểu ENUM của DB. Áp dụng cho mọi cột có `CHECK` danh sách giá trị; độ dài ghi ở từng bảng bên dưới chỉ để tham khảo (*Nhật ký quyết định* mục 7) |
| Mã chứng từ hiển thị | `VARCHAR(20)` `UNIQUE` | Tách khỏi `id` nội bộ, ví dụ `LH-260115-0007` |

**Enum dùng mã ASCII [ERD].** Một số giá trị trong `state-machine.md` có dấu tiếng Việt. Trong DB và code dùng mã ASCII theo bảng dưới; giao diện hiển thị nhãn tiếng Việt.

| Trong tài liệu nghiệp vụ | Mã trong DB |
|---|---|
| Care Task `TÁI_CHỦNG` / `QUÁ_HẠN_TÁI_CHỦNG` / `TÁI_KHÁM` / `QUÁ_HẠN_ĐÓN` | `VACCINE_DUE` / `VACCINE_OVERDUE` / `FOLLOW_UP_DUE` / `PICKUP_OVERDUE` |
| Kết quả Care Task `LIÊN_HỆ_ĐƯỢC` / `KHÔNG_LIÊN_LẠC_ĐƯỢC` | `REACHED` / `UNREACHABLE` |
| Lý do kết thúc lưu trú `TRẢ_THÚ` / `THÚ_MẤT` | `RETURNED` / `PET_DECEASED` |
| Feedback `MỚI` / `ĐÃ_XEM` / `ĐÃ_XỬ_LÝ` | `NEW` / `SEEN` / `RESOLVED` |
| Nhóm dịch vụ Khám/Tiêm / Thẩm mỹ / Lưu trú | `MEDICAL` / `GROOMING` / `BOARDING` |
| Loại dịch vụ `KHÁM` / `TIÊM` | `EXAM` / `VACCINE` |

**Ký hiệu trong bảng cột:** `PK` khóa chính · `FK→bảng` khóa ngoại · `NN` NOT NULL · `UQ` unique · `?` cho phép NULL.

**Xóa dữ liệu:** mọi khóa ngoại mặc định `ON DELETE RESTRICT`. Chỉ các trường hợp xóa cứng mà business rules cho phép mới xóa thật (BR-KH-06, BR-TK-08, BR-TK-18, BR-TK-19, BR-BV-02, BR-KB-03, BR-KB-04); khi đó ứng dụng xóa các bản ghi con trong cùng transaction, không dựa vào `CASCADE`.

---

## Sơ đồ luồng chính

Sơ đồ chỉ gồm các bảng của luồng đặt lịch → tiếp nhận → khám/tiêm → Order → thu tiền → kho → nhắc. Bảng đầy đủ xem các mục bên dưới.

```mermaid
erDiagram
    customers ||--o{ pets : "chủ hiện tại"
    customers |o--o| accounts : "account_id"
    branches ||--o{ appointments : ""
    pets ||--o{ appointments : ""
    services ||--o{ appointments : ""
    appointments |o--o| visits : "appointment_id"
    pets ||--o{ visits : ""
    visits ||--|| orders : "visit_id"
    visits ||--o| medical_records : ""
    medical_records ||--o{ prescription_items : ""
    visits ||--o{ vaccinations : "lượt tiêm"
    vaccine_types ||--o{ vaccinations : ""
    orders ||--o{ order_lines : ""
    prescription_items |o--o| order_lines : ""
    order_lines ||--o| vaccinations : ""
    payments ||--o{ orders : "payment_id"
    cashier_shifts ||--o{ payments : ""
    inventory_items ||--o{ stock_lots : ""
    stock_lots ||--o{ stock_movements : ""
    vaccinations }o--|| stock_lots : "lô đã trừ"
    vaccinations ||--o{ care_tasks : ""
    medical_records ||--o{ care_tasks : ""
```

---

## 1. Định danh & quản trị (TK, QT)

### `accounts` — ROOT · SM #1

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| email | VARCHAR(255) | NN, UQ | Lưu chữ thường. Tên đăng nhập (BR-TK-01) |
| phone | VARCHAR(15) | ? | Chuẩn hóa dạng `0xxxxxxxxx`. Chỉ dùng cho nhân viên; SĐT của khách nằm ở `customers.phone`. Không duy nhất (BR-TK-01, v16) |
| password_hash | VARCHAR(255) | NN | bcrypt/argon2 |
| role | VARCHAR(30) | NN, CHECK | `CUSTOMER`, `ADMIN`, `SUPER_MANAGER`, `BRANCH_MANAGER`, `RECEPTIONIST`, `VET`, `CARETAKER` |
| status | VARCHAR(20) | NN, CHECK | `PENDING`, `ACTIVE`, `DISABLED` |
| is_locked | BOOLEAN | NN, DEFAULT false | Khóa bởi ADMIN, độc lập với `status` (BR-QT-11, 12) |
| locked_reason | TEXT | ? | Lý do khóa gần nhất |
| locked_until | TIMESTAMPTZ | ? | Khóa tạm do đăng nhập sai (BR-TK-09, ST01) |
| failed_login_count | INT | NN, DEFAULT 0 | Đếm lần sai liên tiếp |
| first_failed_login_at | TIMESTAMPTZ | ? | Mốc đầu của cửa sổ 15 phút |
| must_change_password | BOOLEAN | NN, DEFAULT false | BR-TK-17, BR-QT-10 |
| notification_settings | JSONB | NN, DEFAULT '{}' | Cài đặt nhận thông báo của khách (UC88) [ERD] |
| pending_expires_at | TIMESTAMPTZ | ? | Hạn xác thực của tài khoản `PENDING` = lúc đăng ký + `account.pending_ttl_hours` [CFG], chốt theo BR-QT-13; ST02 xóa khi `now >= pending_expires_at` (BR-TK-08). Xác thực thì về NULL [ERD] (V5, §13 mục 12) |
| google_sub | VARCHAR(255) | ?, UQ | Mã `sub` ổn định của tài khoản Google đã gắn (ADR-0152, V64). Chỉ tài khoản khách (BR-TK-17). Tra tài khoản theo `sub`, không theo email. `Account.changeEmail` (UC22) và `Account.resetPassword` (UC04) đặt về NULL |

- `CHECK ((role = 'CUSTOMER') = (phone IS NULL))` — nhân viên bắt buộc có SĐT, tài khoản khách không lưu SĐT (BR-TK-01)
- `CHECK (status <> 'DISABLED' OR role <> 'CUSTOMER')` — chỉ nhân viên bị vô hiệu hóa (BR-QT-07)
- `CHECK ((status = 'PENDING') = (pending_expires_at IS NOT NULL))` — có hạn ⇔ `PENDING` (V5)
- `UNIQUE (google_sub)` — `uq_accounts_google_sub`; `CHECK (google_sub IS NULL OR role = 'CUSTOMER')` — `ck_accounts_google_customer_only`: chỉ tài khoản khách gắn Google (BR-TK-17, V64, ADR-0152)
- Index: `(status, created_at)` (V1, dự kiến cho ST02; từ V5 ST02 dùng index dưới, index này không còn query nào dùng)
- Index: `(pending_expires_at) WHERE status = 'PENDING'` cho ST02 dọn tài khoản `PENDING` (V5)

### `staff_profiles` — PART của Account

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| account_id | BIGINT | PK, FK→accounts | 1–1 |
| full_name | VARCHAR(100) | NN | |
| avatar_url | VARCHAR(500) | ? | |
| branch_id | BIGINT | ?, FK→branches | NULL với `ADMIN`, `SUPER_MANAGER` (BR-QT-03) |
| specialty | VARCHAR(200) | ? | Hồ sơ công khai của VET (BR-TK-20) |
| bio | VARCHAR(500) | ? | Mô tả ngắn, tối đa 500 ký tự [CFG] — kiểm tra ở ứng dụng |

Ràng buộc "A05–A08 phải có chi nhánh" kiểm tra ở ứng dụng vì `role` nằm ở bảng `accounts`.

### `sessions` — PART của Account

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| account_id | BIGINT | NN, FK→accounts | |
| token_hash | VARCHAR(255) | NN, UQ | Không lưu token gốc |
| ip_address | VARCHAR(45) | ? | |
| user_agent | VARCHAR(500) | ? | |
| expires_at | TIMESTAMPTZ | NN | |
| revoked_at | TIMESTAMPTZ | ? | Hủy phiên khi khóa, vô hiệu hóa, đổi/đặt lại mật khẩu (BR-TK-11, 13, 14) |
| access_expires_at | TIMESTAMPTZ | ? | Hạn access token hiện hành (≤ `expires_at`); nhân viên online ⇔ có phiên chưa hủy với hạn này còn tới (BR-TN-06). NULL với phiên mở trước V27 [ERD] (ADR-0091) |

- Index: `(account_id) WHERE revoked_at IS NULL`
- Index: `(account_id)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `refresh_tokens` — PART của Session [ERD] (V27, ADR-0091)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| session_id | BIGINT | NN, FK→sessions | `RESTRICT`: job dọn phiên xóa token của lô phiên trước |
| token_hash | VARCHAR(64) | NN, UQ | SHA-256 hex của chuỗi 256 bit ngẫu nhiên; không lưu token gốc |
| expires_at | TIMESTAMPTZ | NN | = `sessions.expires_at`, chốt lúc tạo (BR-QT-13) |
| used_at | TIMESTAMPTZ | ? | NULL = còn dùng được; mỗi lần refresh đánh dấu token cũ và tạo token mới; dùng lại token đã dùng ⇒ hủy phiên |

- Index: `(session_id)`; UNIQUE partial `(session_id) WHERE used_at IS NULL` (đúng một token còn dùng mỗi phiên)
- Bảng hạ tầng ngoài 55 bảng của erd v16 (như `document_counters`): không có SM riêng, không phải model của 04.

### `otp_tokens` — LOG

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| account_id | BIGINT | ?, FK→accounts | |
| purpose | VARCHAR(20) | NN, CHECK | `REGISTER`, `RESET_PASSWORD`, `CHANGE_EMAIL`, `LINK_PROFILE` |
| target_email | VARCHAR(255) | NN | Email nhận mã (BR-TK-04) |
| customer_id | BIGINT | ?, FK→customers | Hồ sơ tại quầy cần liên kết, chỉ khi `purpose = 'LINK_PROFILE'` (BR-TK-19) |
| code_hash | VARCHAR(255) | NN | Không lưu mã gốc |
| expires_at | TIMESTAMPTZ | NN | Chốt hạn lúc sinh, nên đổi [CFG] không ảnh hưởng (BR-QT-13) |
| failed_attempts | INT | NN, DEFAULT 0 | Tối đa 5 [CFG] (BR-TK-06) |
| consumed_at | TIMESTAMPTZ | ? | Đã dùng |
| invalidated_at | TIMESTAMPTZ | ? | Bị thay bởi mã mới cùng mục đích (BR-TK-05) |

- `CHECK ((purpose = 'LINK_PROFILE') = (customer_id IS NOT NULL))`
- Index: `(target_email, created_at)` để đếm quota 5 mã/giờ và khoảng cách 60 giây (BR-TK-07)
- Index: `(account_id)` cho ST02 xóa mã của tài khoản `PENDING` và kiểm FK khi xóa `accounts` (V5)
- Index partial `(customer_id) WHERE customer_id IS NOT NULL` — kiểm FK khi xóa `customers` (hồ sơ online lúc liên kết BR-TK-19, ST02) (V9, mục 15 Nhật ký quyết định, ADR-0025)
- Là LOG nhưng cho phép cập nhật `failed_attempts`, `consumed_at`, `invalidated_at` [ERD]

### `audit_logs` — LOG

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| actor_account_id | BIGINT | ? | Không đặt FK (*Nhật ký quyết định* mục 9). NULL khi đăng nhập thất bại với email không tồn tại |
| actor_email | VARCHAR(255) | ? | Email nhập vào khi đăng nhập thất bại |
| action | VARCHAR(50) | NN | Ví dụ `LOGIN_FAILED`, `PRICE_CHANGED`, `ORDER_PAID` |
| entity_type | VARCHAR(50) | ? | Tên bảng |
| entity_id | BIGINT | ? | |
| before_data | JSONB | ? | |
| after_data | JSONB | ? | |
| reason | TEXT | ? | Lý do bắt buộc với khóa, hủy Order, gán lại lượt… |
| ip_address | VARCHAR(45) | ? | |

- Chỉ INSERT: trigger chặn `UPDATE`, `DELETE`, `TRUNCATE` với mọi user, kể cả owner (BR-QT-16, *Nhật ký quyết định* mục 6)
- Index: `(entity_type, entity_id)`, `(actor_account_id, created_at)`, `(created_at)`

### `system_configs` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| key | VARCHAR(100) | PK | Ví dụ `otp.ttl_minutes`, `appointment.max_reschedules` |
| value | VARCHAR(255) | NN | |
| value_type | VARCHAR(10) | NN, CHECK | `INT`, `DECIMAL`, `BOOL`, `TIME` |
| min_value | VARCHAR(50) | ? | Khoảng hợp lệ (BR-QT-13) |
| max_value | VARCHAR(50) | ? | |
| unit | VARCHAR(20) | ? | `phút`, `giờ`, `ngày`… |
| description | TEXT | NN | |
| updated_by | BIGINT | ?, FK→accounts | |

"Chỉ áp dụng cho giao dịch tạo sau" (BR-QT-13) cài bằng cách chốt giá trị vào giao dịch lúc tạo khi cần, ví dụ `otp_tokens.expires_at`. Lịch sử đổi tham số nằm trong `audit_logs`.

- Index: `(updated_by) WHERE updated_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `notification_templates` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| code | VARCHAR(50) | PK | Ví dụ `OTP_REGISTER`, `VACCINE_REMINDER` |
| channel | VARCHAR(10) | NN, CHECK | `EMAIL`, `IN_APP` |
| subject | VARCHAR(255) | ? | |
| body | TEXT | NN | |
| default_subject | VARCHAR(255) | ? | Để khôi phục mặc định (BR-QT-14) |
| default_body | TEXT | NN | |
| allowed_vars | JSONB | NN | Danh sách biến dùng được |
| required_vars | JSONB | NN | Danh sách biến bắt buộc |
| updated_by | BIGINT | ?, FK→accounts | |

Dữ liệu seed sẵn; ứng dụng không có chức năng thêm hay xóa mẫu.

---

- Index: `(updated_by) WHERE updated_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 2. Chi nhánh (CN)

### `branches` — ROOT · SM #2

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| name | VARCHAR(150) | NN, UQ | |
| address | VARCHAR(300) | NN | |
| phone | VARCHAR(15) | NN | Hiển thị công khai (UC15) |
| latitude | NUMERIC(9,6) | NN | |
| longitude | NUMERIC(9,6) | NN | |
| status | VARCHAR(10) | NN, CHECK | `DRAFT`, `ACTIVE` |
| accepts_after_hours_emergency | BOOLEAN | NN, DEFAULT false | BR-CN-05 |
| activated_at | TIMESTAMPTZ | ? | |

### `opening_hours` — PART của Branch

Mỗi dòng là giờ mở cửa của **một thứ trong tuần** theo một **ngày hiệu lực**. Tối đa 2 khoảng nên dùng 2 cặp cột thay vì nhiều dòng; nhờ vậy kiểm tra không chồng nhau bằng `CHECK` [ERD].

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | |
| effective_from | DATE | NN | Sớm nhất là ngày mai khi sửa (BR-CN-04) |
| day_of_week | SMALLINT | NN, CHECK 1–7 | 1 = Thứ Hai … 7 = Chủ nhật (ISO) |
| open_1 | TIME | ? | Cả 4 cột NULL = nghỉ cố định ngày đó |
| close_1 | TIME | ? | |
| open_2 | TIME | ? | |
| close_2 | TIME | ? | |

- `UNIQUE (branch_id, effective_from, day_of_week)`
- `CHECK ((open_1 IS NULL) = (close_1 IS NULL) AND (open_2 IS NULL) = (close_2 IS NULL))`
- `CHECK (open_1 IS NULL OR open_1 < close_1)`
- `CHECK (open_2 IS NULL OR (open_1 IS NOT NULL AND close_1 <= open_2 AND open_2 < close_2))`
- Tra cứu giờ áp dụng ngày D: dòng có `day_of_week` = thứ của D và `effective_from` lớn nhất ≤ D (BR-CN-02)

### `holidays` — PART của Branch

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | |
| holiday_date | DATE | NN | Nghỉ cả ngày (BR-CN-03) |
| reason | VARCHAR(200) | ? | |
| created_by | BIGINT | NN, FK→accounts | |

- `UNIQUE (branch_id, holiday_date)`
- Index: `(created_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `branch_services` — PART của Branch

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| branch_id | BIGINT | PK, FK→branches | |
| service_id | BIGINT | PK, FK→services | Gồm cả loại chuồng (BR-SP-04) |
| is_enabled | BOOLEAN | NN, DEFAULT true | UC33 |

### `branch_quota_defaults` — PART của Branch

Quota mặc định của một nhóm dịch vụ tại chi nhánh, áp dụng cho mọi khung giờ (BR-LH-03).

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| branch_id | BIGINT | PK, FK→branches | |
| service_group | VARCHAR(10) | PK, CHECK | `MEDICAL`, `GROOMING` |
| default_quota | SMALLINT | NN, CHECK ≥ 0 | |
| updated_by | BIGINT | NN, FK→accounts | |

- Index: `(updated_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `slot_quotas` — PART của Branch

Quota riêng của một khung giờ cụ thể, ghi đè quota mặc định (BR-LH-03). Quota của khung = `slot_quotas.quota` nếu có dòng, nếu không thì `branch_quota_defaults.default_quota`, nếu không thì 1.

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | |
| service_group | VARCHAR(10) | NN, CHECK | `MEDICAL`, `GROOMING` |
| slot_date | DATE | NN | |
| slot_start | TIME | NN | Khung 30 phút bắt đầu lúc này |
| quota | SMALLINT | NN, CHECK ≥ 0 | 0 = khóa khung |
| updated_by | BIGINT | NN, FK→accounts | |

- `UNIQUE (branch_id, service_group, slot_date, slot_start)`

---

- Index: `(updated_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 3. Khách hàng & thú cưng (KH)

### `customers` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| account_id | BIGINT | ?, UQ, FK→accounts | Liên kết tài khoản (BR-TK-19, BR-KH-01) |
| full_name | VARCHAR(100) | NN | |
| phone | VARCHAR(15) | ? | Không duy nhất (BR-KH-01, BR-KH-10, v16). Bắt buộc với hồ sơ tại quầy |
| email | VARCHAR(255) | ? | Không bắt buộc với hồ sơ tại quầy; quyết định kênh nhắc (BR-TB-02) |
| avatar_url | VARCHAR(500) | ? | |
| created_channel | VARCHAR(10) | NN, CHECK | `ONLINE`, `COUNTER` |
| created_by | BIGINT | ?, FK→accounts | Lễ tân tạo tại quầy |
| link_decision_pending | BOOLEAN | NN, DEFAULT false | Hồ sơ online chờ khách quyết định liên kết vào hồ sơ tại quầy (BR-TK-19) |

- `CHECK (created_channel = 'ONLINE' OR phone IS NOT NULL)` — hồ sơ tại quầy bắt buộc có SĐT (BR-KH-01)
- `CHECK (created_channel = 'COUNTER' OR account_id IS NOT NULL)` — hồ sơ online luôn gắn tài khoản
- `CHECK (created_channel = 'ONLINE' OR NOT link_decision_pending)`
- Index: `(phone)` tra cứu và tìm hồ sơ trùng SĐT (BR-KH-10, BR-TK-19), không unique; `(email)` để tra cứu; `(full_name)` dùng cho tìm kiếm (UC23)
- Index: `(created_by) WHERE created_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `addresses` — PART của Customer

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| customer_id | BIGINT | NN, FK→customers | |
| receiver_name | VARCHAR(100) | NN | |
| receiver_phone | VARCHAR(15) | NN | |
| address_line | VARCHAR(300) | NN | |
| ward | VARCHAR(100) | ? | |
| province | VARCHAR(100) | NN | |
| is_default | BOOLEAN | NN, DEFAULT false | |

- `UNIQUE (customer_id) WHERE is_default` — đúng 1 địa chỉ mặc định (BR-TK-18). Giới hạn 5 địa chỉ [CFG] kiểm tra ở ứng dụng.
- Index: `(customer_id)` — đọc / đếm sổ địa chỉ theo chủ và kiểm FK khi xóa `customers` (V10, mục 16 Nhật ký quyết định).
- Xóa cứng được (BR-TK-18: khách xóa địa chỉ; không bảng nào có FK trỏ tới `addresses`).

### `pets` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| customer_id | BIGINT | NN, FK→customers | Chủ hiện tại (BR-KH-08) |
| name | VARCHAR(100) | NN | |
| species | VARCHAR(10) | NN, CHECK | `DOG`, `CAT`, `OTHER` (BR-KH-02) |
| sex | VARCHAR(10) | NN, CHECK | `MALE`, `FEMALE`, `UNKNOWN` |
| breed | VARCHAR(100) | ? | |
| birth_date | DATE | ? | `CHECK (birth_date <= CURRENT_DATE)` kiểm tra ở ứng dụng |
| birth_date_estimated | BOOLEAN | NN, DEFAULT false | |
| color | VARCHAR(50) | ? | |
| is_neutered | BOOLEAN | ? | |
| photo_url | VARCHAR(500) | ? | |
| deceased_on | DATE | ? | Khác NULL = đã mất, chỉ đọc (BR-KH-05) |

- Index: `(customer_id)`; `(customer_id, name, species)` để cảnh báo nghi trùng
- Khóa loài (BR-KH-03) kiểm tra ở ứng dụng: tồn tại `medical_records` hoặc `vaccinations` của thú

### `weight_records` — LOG

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| pet_id | BIGINT | NN, FK→pets | |
| weight_kg | NUMERIC(6,2) | NN, CHECK > 0 | BR-KH-04 |
| source | VARCHAR(10) | NN, CHECK | `VET`, `INTAKE` (nhận lưu trú), `OWNER` (chủ tự khai) |
| visit_id | BIGINT | ?, FK→visits | |
| boarding_booking_id | BIGINT | ?, FK→boarding_bookings | |
| recorded_by | BIGINT | ?, FK→accounts | |
| measured_at | TIMESTAMPTZ | NN | |

- Index: `(pet_id, measured_at DESC)` — cân nặng hiện tại là bản ghi đầu tiên

---

- Index: `(recorded_by) WHERE recorded_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `pet_allergies` — PART (`Pet`, V69, ADR-0165)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| pet_id | BIGINT | NN, FK→pets | |
| allergen | VARCHAR(30) | NN, CHECK `ck_pet_allergies_allergen` | `CHICKEN`, `BEEF`, `PORK`, `FISH`, `LAMB`, `DAIRY`, `EGG`, `WHEAT`, `CORN`, `SOY` (BR-KH-15) |
| note | VARCHAR(200) | ? | Ghi chú ngắn |
| recorded_by | BIGINT | NN, FK→accounts | |
| removed_at | TIMESTAMPTZ | ? | Khác NULL = đã xóa mềm |
| removed_by | BIGINT | ?, FK→accounts | Cả hai `removed_*` cùng NULL hoặc cùng khác NULL (`ck_pet_allergies_removed`) |
| created_at, updated_at | TIMESTAMPTZ | NN | Xóa mềm sửa dòng tại chỗ nên bảng `PART` mang đủ cả hai cột (`SchemaMigrationIT`) |

- Index: `UNIQUE (pet_id, allergen) WHERE removed_at IS NULL` (`ux_pet_allergies_active`) — mỗi dị nguyên tối đa 1 dòng hiệu lực trên một thú
- Index: `(pet_id)` (`ix_pet_allergies_pet_id` — không partial để kiểm FK khi xóa cứng thú BR-KH-06); `(recorded_by)` (`ix_pet_allergies_recorded_by`); `(removed_by) WHERE removed_by IS NOT NULL` (`ix_pet_allergies_removed_by`)

## 4. Danh mục sản phẩm & dịch vụ (SP)

### `product_categories` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| name | VARCHAR(100) | NN, UQ | |
| is_active | BOOLEAN | NN, DEFAULT true | |

### `vaccine_types` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| name | VARCHAR(100) | NN | Ví dụ "Dại", "5 bệnh cho chó" |
| species | VARCHAR(10) | NN, CHECK | `DOG`, `CAT`, `OTHER` |
| is_active | BOOLEAN | NN, DEFAULT true | Đã dùng thì chỉ ngừng, không xóa (BR-SP-07) |

- `UNIQUE (name, species)`

### `products` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| category_id | BIGINT | NN, FK→product_categories | |
| sku | VARCHAR(50) | NN, UQ | |
| name | VARCHAR(200) | NN | |
| product_type | VARCHAR(10) | NN, CHECK | `GOODS` (bán lẻ), `DRUG` (thuốc), `VACCINE` [ERD] |
| is_prescription | BOOLEAN | NN, DEFAULT false | BR-SP-01 |
| tracks_expiry | BOOLEAN | NN, DEFAULT false | BR-SP-05 |
| vaccine_type_id | BIGINT | ?, FK→vaccine_types | Bắt buộc với vaccine (BR-SP-07) |
| unit | VARCHAR(20) | NN | `hộp`, `lọ`, `viên`, `liều`… |
| price | BIGINT | NN, CHECK ≥ 0 | Giá bán hiện tại, thống nhất toàn chuỗi |
| description | TEXT | ? | |
| image_url | VARCHAR(500) | ? | Ảnh bìa (thẻ cửa hàng, giỏ hàng, AI) |
| gallery_urls | JSONB | NN, DEFAULT '[]' | Ảnh phụ có thứ tự, tối đa 8 (V62, docs/adr/0151); chuẩn hóa trim + bỏ trùng giữ lần đầu ở ứng dụng; không kiểm giao thức URL |
| is_active | BOOLEAN | NN, DEFAULT true | Ngừng kinh doanh |

- `CHECK (jsonb_typeof(gallery_urls) = 'array' AND jsonb_array_length(gallery_urls) <= 8)` — `chk_products_gallery_urls` (V62); độ dài / rỗng của từng URL kiểm ở ứng dụng
- `CHECK ((product_type = 'VACCINE') = (vaccine_type_id IS NOT NULL))`
- `CHECK (NOT is_prescription OR product_type = 'DRUG')`
- `CHECK (NOT (is_prescription OR product_type = 'VACCINE') OR tracks_expiry)` — BR-SP-05
- Không tắt `tracks_expiry` khi còn tồn: kiểm tra ở ứng dụng

### `services` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| name | VARCHAR(150) | NN, UQ | |
| service_group | VARCHAR(10) | NN, CHECK | `MEDICAL`, `GROOMING`, `BOARDING` |
| medical_type | VARCHAR(30) | ?, CHECK | `EXAM`, `VACCINE` (BR-SP-06); tầng 3 thêm `INPATIENT` (V41, BR-LT-18, ADR-0148) và `SURGERY` (V41, đã bỏ ở ADR-0125, không dùng) |
| price | BIGINT | NN, CHECK ≥ 0 | Với nhóm `BOARDING` là giá theo đêm |
| price_is_from | BOOLEAN | NN, DEFAULT true | Hiển thị "Từ X đ" (BR-CK-02) |
| description | TEXT | ? | |
| is_active | BOOLEAN | NN, DEFAULT true | |

- `CHECK ((service_group = 'MEDICAL') = (medical_type IS NOT NULL))`
- `CHECK (service_group <> 'BOARDING' OR price > 0)` — BR-SP-04

### `kennel_types` — PART của Service (nhóm `BOARDING`)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| service_id | BIGINT | PK, FK→services | 1–1; giá đêm lấy từ `services.price` |
| species | VARCHAR(10) | NN, CHECK | Loài phù hợp |
| max_weight_kg | NUMERIC(6,2) | NN, CHECK > 0 | |

### `vaccination_protocols` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| species | VARCHAR(10) | NN, CHECK | |
| vaccine_type_id | BIGINT | NN, FK→vaccine_types | |
| dose_number | SMALLINT | NN, CHECK ≥ 1 | Mũi thứ mấy |
| interval_days | INT | NN, CHECK > 0 | Khoảng cách tới mũi kế (BR-SP-02) |
| min_age_weeks | SMALLINT | NN, CHECK ≥ 0 | |
| required_for_boarding | BOOLEAN | NN, DEFAULT false | BR-LT-05 |
| is_active | BOOLEAN | NN, DEFAULT true | |

- `UNIQUE (species, vaccine_type_id, dose_number)`
- Sửa phác đồ không ảnh hưởng mũi cũ (BR-SP-03) vì `vaccinations.next_due_date` đã được tính và lưu lúc tiêm.

---

## 5. Lịch hẹn (LH)

### `appointments` — ROOT · SM #3

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| code | VARCHAR(20) | NN, UQ | Giữ nguyên khi đổi lịch (BR-LH-06) |
| customer_id | BIGINT | NN, FK→customers | |
| pet_id | BIGINT | NN, FK→pets | |
| branch_id | BIGINT | NN, FK→branches | |
| service_id | BIGINT | NN, FK→services | Nhóm `MEDICAL` hoặc `GROOMING` (BR-LH-01) |
| service_group | VARCHAR(10) | NN, CHECK | Sao chép từ `services` lúc đặt để đếm quota nhanh [ERD] |
| slot_date | DATE | NN | |
| slot_start | TIME | NN | |
| status | VARCHAR(15) | NN, CHECK | `BOOKED`, `CHECKED_IN`, `COMPLETED`, `CANCELLED`, `NO_SHOW` |
| channel | VARCHAR(10) | NN, CHECK | `ONLINE` (khách), `COUNTER` (lễ tân đặt hộ) |
| booked_by | BIGINT | NN, FK→accounts | |
| reschedule_count | SMALLINT | NN, DEFAULT 0 | Tối đa 3 [CFG] (BR-LH-06) |
| late_cancel | BOOLEAN | NN, DEFAULT false | BR-LH-07 |
| cancel_source | VARCHAR(10) | ?, CHECK | `CUSTOMER`, `STAFF`, `CLINIC` (hủy do phòng khám, BR-LH-10) |
| cancel_reason | VARCHAR(300) | ? | |
| cancelled_at | TIMESTAMPTZ | ? | |
| reminded_at | TIMESTAMPTZ | ? | ST03 đã nhắc |
| note | VARCHAR(500) | ? | Ghi chú của khách |

- `CHECK (status = 'CANCELLED' OR (cancel_source IS NULL AND late_cancel = false))`
- `CHECK (service_group IN ('MEDICAL','GROOMING'))`
- Index đếm quota: `(branch_id, service_group, slot_date, slot_start) WHERE status IN ('BOOKED','CHECKED_IN','COMPLETED')` — xem ghi chú dưới
- Index: `(pet_id, status)` cho BR-LH-05; `(customer_id, created_at)`; `(status, slot_date, slot_start)` cho ST05
- `UNIQUE (pet_id, slot_date, slot_start) WHERE status = 'BOOKED'` — thú không trùng khung (BR-LH-05)

**Quota tính những lịch nào [ERD]:** lịch đã `CHECKED_IN`/`COMPLETED` vẫn chiếm quota của khung đó; `CANCELLED`, `NO_SHOW` trả lại quota. Đếm quota và INSERT phải trong cùng transaction có khóa (ví dụ `SELECT … FOR UPDATE` trên dòng `branches`, hoặc advisory lock theo `branch_id + service_group + slot`) để hai khách không cùng lấy khung cuối. **Đã chốt ở ADR-0045:** khóa dòng `branches` `FOR NO KEY UPDATE` (`BranchApi.lockForBooking`) + advisory theo thú cho BR-LH-05; mã `code` = `LH-<yyMMdd ngày đặt>-<số của appointment_code_seq>` (V16 — ban đầu đặt V13, đổi số 2026-10-19 vì trùng `V13__pet_customer_fk_indexes.sql` của BE-2; mục 20 Nhật ký quyết định).

- Index: `(booked_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `booking_restrictions` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| customer_id | BIGINT | NN, FK→customers | |
| starts_at | TIMESTAMPTZ | NN | |
| ends_at | TIMESTAMPTZ | NN | starts_at + 30 ngày [CFG] (BR-LH-09) |
| violation_count | SMALLINT | NN | Số lần vi phạm lúc bị hạn chế (để hiển thị) |
| lifted_at | TIMESTAMPTZ | ? | Gỡ sớm |
| lifted_by | BIGINT | ?, FK→accounts | Lễ tân hoặc BRANCH_MANAGER |
| lift_reason | VARCHAR(300) | ? | |

- Index: `(customer_id, ends_at)`
- Khách đang bị hạn chế ⇔ có dòng `starts_at ≤ now() < ends_at AND lifted_at IS NULL`

---

- Index: `(lifted_by) WHERE lifted_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 6. Tiếp nhận & khám (TN, KB)

### `visits` — ROOT · SM #4

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| code | VARCHAR(20) | NN, UQ | |
| branch_id | BIGINT | NN, FK→branches | |
| customer_id | BIGINT | NN, FK→customers | Chủ tại thời điểm tiếp nhận |
| pet_id | BIGINT | NN, FK→pets | |
| appointment_id | BIGINT | ?, UQ, FK→appointments | NULL = walk-in |
| service_group | VARCHAR(10) | NN, CHECK | `MEDICAL`, `GROOMING`; quyết định chức vụ được gán (BR-TN-05) |
| status | VARCHAR(15) | NN, CHECK | `WAITING`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED` |
| priority_class | VARCHAR(15) | NN, CHECK | `EMERGENCY`, `APPOINTMENT`, `WALK_IN` (BR-TN-03, 04) |
| queue_sort_key | TIMESTAMPTZ | NN | Giờ hẹn hoặc giờ check-in; lễ tân sắp lại thì sửa cột này |
| assignee_id | BIGINT | ?, FK→accounts | NULL khi `WAITING` chưa gán |
| needs_reassign | BOOLEAN | NN, DEFAULT false | Đánh dấu khi người phụ trách bị khóa (BR-QT-11) |
| checked_in_by | BIGINT | NN, FK→accounts | |
| checked_in_at | TIMESTAMPTZ | NN | |
| called_at | TIMESTAMPTZ | ? | |
| completed_at | TIMESTAMPTZ | ? | |
| cancelled_at | TIMESTAMPTZ | ? | |
| cancel_reason | VARCHAR(300) | ? | |

- `CHECK (status = 'WAITING' OR status = 'CANCELLED' OR assignee_id IS NOT NULL)`
- Index hàng đợi: `(branch_id, status, priority_class, queue_sort_key)`
- Index: `(assignee_id, status)`; `(pet_id, checked_in_at DESC)`
- Index: `(checked_in_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)
- Index: `(branch_id, checked_in_at)` — hàng đợi lọc theo ngày check-in, không partial (V30, ADR-0095, trả D041)

### `visit_assignments` — LOG

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| visit_id | BIGINT | NN, FK→visits | |
| from_account_id | BIGINT | ?, FK→accounts | NULL ở lần gán đầu |
| to_account_id | BIGINT | NN, FK→accounts | |
| assigned_by | BIGINT | NN, FK→accounts | |
| visit_status_at_assign | VARCHAR(15) | NN | `WAITING` hoặc `IN_PROGRESS` |
| reason | VARCHAR(300) | ? | Bắt buộc khi gán lại lượt đã gọi (BR-TN-08) |
| assignee_was_offline | BOOLEAN | NN, DEFAULT false | Đã cảnh báo, không chặn (BR-TN-06) |

- Index: `(from_account_id) WHERE from_account_id IS NOT NULL`, `(to_account_id)`, `(assigned_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `medical_records` — PART của Visit

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| visit_id | BIGINT | PK, FK→visits | 1–1, chỉ Visit nhóm `MEDICAL` |
| examination | TEXT | ? | Triệu chứng, khám lâm sàng, xét nghiệm |
| diagnosis | TEXT | ? | Bắt buộc trước khi hoàn tất nếu có dịch vụ `EXAM` (BR-KB-02) |
| treatment_plan | TEXT | ? | |
| internal_note | TEXT | ? | Không trả cho khách (BR-KB-01, BR-KH-07) |
| follow_up_date | DATE | ? | Ngày tái khám (BR-KB-06) |
| follow_up_reminded_at | TIMESTAMPTZ | ? | ST04 đã nhắc |
| follow_up_cancelled_at | TIMESTAMPTZ | ? | Nhắc bị hủy (BR-TB-06) |
| last_edited_by | BIGINT | ?, FK→accounts | |
| locked_at | TIMESTAMPTZ | ? | = `visits.completed_at` |

- Index: `(follow_up_date) WHERE follow_up_date IS NOT NULL AND follow_up_reminded_at IS NULL AND follow_up_cancelled_at IS NULL` cho ST04
- Người ghi từng phần khi gán lại lượt (BR-TN-08) lấy từ `audit_logs` [ERD]
- Index: `(last_edited_by) WHERE last_edited_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `medical_record_addenda` — LOG

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| medical_record_id | BIGINT | NN, FK→medical_records(visit_id) | |
| content | TEXT | NN | |
| is_internal | BOOLEAN | NN, DEFAULT false | Bổ sung cho ghi chú nội bộ thì khách không thấy [ERD] |
| created_by | BIGINT | NN, FK→accounts | |

- Index: `(created_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `prescription_items` — PART của MedicalRecord

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| medical_record_id | BIGINT | NN, FK→medical_records(visit_id) | |
| product_id | BIGINT | NN, FK→products | Phải là thuốc kê đơn (BR-KB-03) |
| quantity | INT | NN, CHECK > 0 | |
| dosage_instructions | VARCHAR(500) | NN | Liều dùng, in trên đơn |
| is_external_purchase | BOOLEAN | NN, DEFAULT false | Mua ngoài |
| order_line_id | BIGINT | ?, UQ, FK→order_lines | |
| external_reason | VARCHAR(30) | ?, CHECK | `OUT_OF_STOCK_AT_PRESCRIBE`, `OUT_OF_STOCK_AT_PAYMENT` (BR-BH-04) [ERD] |

- `CHECK (is_external_purchase = (order_line_id IS NULL))` — không tách một dòng thành hai phần

### `vaccinations` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| pet_id | BIGINT | NN, FK→pets | |
| vaccine_type_id | BIGINT | NN, FK→vaccine_types | Tính mọi thứ theo loại (BR-SP-07) |
| visit_id | BIGINT | NN, FK→visits | Lượt tiêm |
| branch_id | BIGINT | NN, FK→branches | Sao chép từ `visits.branch_id`; dùng cho "chi nhánh tiêm gần nhất" và báo cáo [ERD] |
| administered_on | DATE | NN | Không ở tương lai |
| protocol_id | BIGINT | NN, FK→vaccination_protocols | Dòng phác đồ VET chọn; có thể khác gợi ý (BR-KB-04) |
| dose_number | SMALLINT | NN, CHECK ≥ 1 | Sao chép từ phác đồ lúc tiêm |
| product_id | BIGINT | NN, FK→products | Nhãn hàng vaccine đã dùng |
| stock_lot_id | BIGINT | NN, FK→stock_lots | Lô đã trừ, dùng để hoàn kho khi xóa |
| order_line_id | BIGINT | NN, UQ, FK→order_lines | |
| next_due_date | DATE | NN | = administered_on + `interval_days` của phác đồ, tính lúc tiêm |
| due_reminded_at | TIMESTAMPTZ | ? | ST04 đã nhắc |
| superseded_at | TIMESTAMPTZ | ? | Đã có mũi mới cùng loại (BR-TB-03); dừng nhắc |
| recorded_by | BIGINT | NN, FK→accounts | |

- Chỉ có mũi tiêm tại hệ thống; mũi tiêm ở nơi khác không được ghi nhận (nguyên tắc 9 của domain model, BR-KB-05)
- Index: `(pet_id, vaccine_type_id, administered_on DESC)` — mũi gần nhất cùng loại (gợi ý mũi kế, BR-LT-05, BR-TB-02)
- Index cho ST04: `(next_due_date) WHERE superseded_at IS NULL`
- Xóa cứng được khi Visit còn `IN_PROGRESS` (BR-KB-04): trong cùng transaction hoàn kho đúng `stock_lot_id`, ghi `stock_movements`, xóa dòng này, rồi xóa `order_lines` (dòng này giữ FK tới `order_lines` nên phải xóa trước).

---

- Index: `(recorded_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 7. Lưu trú (LT) — tầng 2

### `kennels` — ROOT · SM #7

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | |
| kennel_type_id | BIGINT | NN, FK→kennel_types(service_id) | |
| code | VARCHAR(20) | NN | Ví dụ `C-01` |
| status | VARCHAR(15) | NN, CHECK | `AVAILABLE`, `OCCUPIED`, `MAINTENANCE` |
| note | VARCHAR(300) | ? | |

- `UNIQUE (branch_id, code)` (BR-LT-01)
- Index: `(branch_id, kennel_type_id, status)` — sức chứa và chọn chuồng lúc nhận

### `boarding_bookings` — ROOT · SM #6

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| code | VARCHAR(20) | NN, UQ | |
| customer_id | BIGINT | NN, FK→customers | |
| pet_id | BIGINT | NN, FK→pets | |
| branch_id | BIGINT | NN, FK→branches | |
| kennel_type_id | BIGINT | NN, FK→kennel_types(service_id) | |
| kennel_id | BIGINT | ?, FK→kennels | Gán lúc nhận, đúng loại đã đặt (BR-LT-08) |
| check_in_date | DATE | NN | Ngày nhận dự kiến |
| check_out_date | DATE | NN | Ngày trả dự kiến; gia hạn thì sửa cột này |
| actual_check_in_at | TIMESTAMPTZ | ? | |
| actual_check_out_at | TIMESTAMPTZ | ? | |
| nightly_price | BIGINT | NN, CHECK > 0 | Snapshot lúc đặt (BR-LT-02) |
| status | VARCHAR(15) | NN, CHECK | `BOOKED`, `CHECKED_IN`, `OVERDUE`, `CHECKED_OUT`, `CANCELLED`, `NO_SHOW` |
| end_reason | VARCHAR(15) | ?, CHECK | `RETURNED`, `PET_DECEASED` |
| end_note | TEXT | ? | Diễn biến khi thú mất (BR-LT-12) |
| channel | VARCHAR(10) | NN, CHECK | `ONLINE`, `COUNTER` |
| booked_by | BIGINT | NN, FK→accounts | |
| late_cancel | BOOLEAN | NN, DEFAULT false | |
| cancel_source | VARCHAR(10) | ?, CHECK | `CUSTOMER`, `STAFF`, `CLINIC` |
| cancel_reason | VARCHAR(300) | ? | |
| overdue_since | TIMESTAMPTZ | ? | ST15 |
| last_overdue_notice_on | DATE | ? | Thông báo khách mỗi ngày |
| manager_notified_at | TIMESTAMPTZ | ? | Quá hạn ≥ 7 ngày [CFG] |

- `CHECK (check_out_date > check_in_date)`
- `CHECK ((status = 'CHECKED_OUT') = (end_reason IS NOT NULL))`
- `CHECK (status NOT IN ('CHECKED_IN','OVERDUE','CHECKED_OUT') OR kennel_id IS NOT NULL)`
- `UNIQUE (kennel_id) WHERE status IN ('CHECKED_IN','OVERDUE')` — 1 chuồng chứa 1 thú
- Index sức chứa: `(branch_id, kennel_type_id, status, check_in_date, check_out_date)`
- Không chồng ngày cho cùng thú (BR-LT-02): PostgreSQL dùng `EXCLUDE USING gist (pet_id WITH =, daterange(check_in_date, check_out_date) WITH &&) WHERE (status IN ('BOOKED','CHECKED_IN','OVERDUE'))`, cần extension `btree_gist` (*Nhật ký quyết định* mục 8); MySQL kiểm tra ở ứng dụng.
- Đúng loại chuồng: ứng dụng kiểm tra `kennels.kennel_type_id = boarding_bookings.kennel_type_id` khi gán.
- Index: `(booked_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `boarding_check_ins` — PART của BoardingBooking

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| boarding_booking_id | BIGINT | PK, FK→boarding_bookings | 1–1 |
| weight_record_id | BIGINT | NN, UQ, FK→weight_records | Bắt buộc có cân nặng (BR-LT-08) |
| health_condition | TEXT | NN | Tình trạng quan sát được |
| belongings | TEXT | ? | Đồ gửi kèm |
| diet_instructions | TEXT | ? | Chế độ ăn riêng |
| emergency_phone | VARCHAR(15) | NN | |
| received_by | BIGINT | NN, FK→accounts | Lễ tân hoặc CARETAKER |
| received_at | TIMESTAMPTZ | NN | |

- Index: `(received_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `care_logs` — PART của BoardingBooking

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| boarding_booking_id | BIGINT | NN, FK→boarding_bookings | |
| log_date | DATE | NN | Để kiểm tra ≥ 1 mục/ngày [CFG] (BR-LT-11) |
| eating | VARCHAR(300) | ? | |
| drinking | VARCHAR(300) | ? | |
| hygiene | VARCHAR(300) | ? | |
| activity | VARCHAR(300) | ? | |
| note | TEXT | ? | |
| photo_urls | JSONB | NN, DEFAULT '[]' | Tối đa 5 ảnh [CFG], kiểm tra ở ứng dụng [ERD] |
| is_abnormal | BOOLEAN | NN, DEFAULT false | Thông báo ngay (BR-LT-12) |
| recorded_by | BIGINT | NN, FK→accounts | CARETAKER hoặc VET |

- Index: `(boarding_booking_id, log_date)`
- Sửa được trong 1 giờ [CFG] tính từ `created_at`; sau đó chỉ thêm `care_log_addenda`
- Index: `(recorded_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `care_log_addenda` — LOG (thuộc CareLog)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| care_log_id | BIGINT | NN, FK→care_logs | |
| content | TEXT | NN | |
| created_by | BIGINT | NN, FK→accounts | |

Domain model gộp "bản bổ sung" vào CareLog; tách thành bảng con để giữ nguyên tắc chỉ thêm, không sửa [ERD].

---

- Index: `(created_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 8. Bán hàng & thu ngân (BH, TG)

### `orders` — ROOT · SM #5

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| code | VARCHAR(20) | NN, UQ | |
| source | VARCHAR(10) | NN, CHECK | `VISIT`, `RETAIL`, `BOARDING` |
| customer_id | BIGINT | NN, FK→customers | Giữ chủ tại thời điểm tạo, không đổi khi chuyển chủ (BR-KH-08) |
| branch_id | BIGINT | NN, FK→branches | |
| visit_id | BIGINT | ?, UQ, FK→visits | |
| boarding_booking_id | BIGINT | ?, FK→boarding_bookings | |
| payment_id | BIGINT | ?, FK→payments | Gán khi `PAID` |
| status | VARCHAR(10) | NN, CHECK | `OPEN`, `PENDING`, `PAID`, `CANCELLED` |
| total_amount | BIGINT | NN, DEFAULT 0 | Tổng các dòng; cập nhật cùng transaction khi thêm/xóa dòng [ERD] |
| version | BIGINT | NN, DEFAULT 0 | `@Version`: lưới an toàn chống ghi đè bản cũ, không thay khóa dòng; không ra API [ERD] (V54, ADR-0132) |
| created_by | BIGINT | NN, FK→accounts | |
| pending_at | TIMESTAMPTZ | ? | Thời điểm chốt; ST13 dùng để liệt kê Order quá hạn |
| paid_at | TIMESTAMPTZ | ? | Mốc ghi nhận doanh thu (BR-BC-02) |
| cancelled_at | TIMESTAMPTZ | ? | |
| cancelled_by | BIGINT | ?, FK→accounts | |
| cancel_type | VARCHAR(20) | ?, CHECK | `VISIT_CANCELLED`, `RETAIL_UNCLOSED`, `CHECKOUT_ABORTED`, `UNPAID` [ERD] |
| cancel_reason | VARCHAR(300) | ? | Bắt buộc khi hủy từ `PENDING` |

- Đúng 1 nguồn (BR-BH-01):
  `CHECK ((source = 'VISIT' AND visit_id IS NOT NULL AND boarding_booking_id IS NULL) OR (source = 'BOARDING' AND boarding_booking_id IS NOT NULL AND visit_id IS NULL) OR (source = 'RETAIL' AND visit_id IS NULL AND boarding_booking_id IS NULL))`
- `CHECK ((status = 'PAID') = (payment_id IS NOT NULL))`
- `UNIQUE (boarding_booking_id) WHERE status IN ('OPEN','PENDING')` — tối đa 1 Order lưu trú chưa kết thúc
- Index: `(branch_id, status, pending_at)`; `(branch_id, paid_at)` cho báo cáo; `(customer_id, status)` cho thu gộp; `(payment_id) WHERE payment_id IS NOT NULL` — xem phiếu thu → các Order (V19, ADR-0064)

**Thất thu (BR-BC-02)** = Order có `cancel_type = 'UNPAID'`. Order có `cancel_type = 'CHECKOUT_ABORTED'` không tính thất thu. Đây là lý do cần cột `cancel_type` thay vì suy ra từ người hủy.

- Index: `(created_by)`, `(cancelled_by) WHERE cancelled_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `order_lines` — PART của Order

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| order_id | BIGINT | NN, FK→orders | |
| line_type | VARCHAR(10) | NN, CHECK | `SERVICE`, `GOODS`, `DRUG`, `VACCINE`, `BOARDING` |
| service_id | BIGINT | ?, FK→services | `SERVICE`, `BOARDING` |
| product_id | BIGINT | ?, FK→products | `GOODS`, `DRUG`, `VACCINE` |
| description | VARCHAR(200) | NN | Tên lúc thêm dòng, để hóa đơn không đổi khi đổi tên sản phẩm |
| quantity | INT | NN, CHECK > 0 | Với `BOARDING` là số đêm |
| unit_price | BIGINT | NN, CHECK ≥ 0 | Snapshot (BR-BH-03) |
| line_total | BIGINT | NN | = quantity × unit_price |
| is_auto_generated | BOOLEAN | NN, DEFAULT false | Dòng dịch vụ tự sinh khi tiếp nhận (BR-TN-01) |
| added_by | BIGINT | NN, FK→accounts | Người thêm, không đổi |
| owner_account_id | BIGINT | NN, FK→accounts | Người có quyền xóa; chuyển sang người mới khi gán lại lượt (BR-TN-08) [ERD] |

- `CHECK ((line_type IN ('SERVICE','BOARDING')) = (service_id IS NOT NULL))`
- `CHECK ((line_type IN ('GOODS','DRUG','VACCINE')) = (product_id IS NOT NULL))`
- `CHECK (line_total = quantity * unit_price)`
- Dòng tự sinh có `owner_account_id` = nhân viên được gán lượt (cập nhật khi gán), để VET đổi/xóa được theo BR-TN-01.
- Liên kết 1–1 với đơn thuốc và mũi tiêm đặt FK ở phía `prescription_items.order_line_id` và `vaccinations.order_line_id`, không đặt ngược lại ở `order_lines`, để tránh vòng khóa ngoại [ERD].
- Index: `(added_by)`, `(owner_account_id)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `cashier_shifts` — ROOT · SM #8

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | |
| cashier_id | BIGINT | NN, FK→accounts | Lễ tân |
| is_after_hours | BOOLEAN | NN, DEFAULT false | Ca ngoài giờ thu tiền cấp cứu (BR-CN-05, BR-TG-05); đặt lúc mở, không đổi |
| business_date | DATE | NN | Ngày mở ca; ca ngoài giờ qua nửa đêm vẫn thuộc ngày này |
| status | VARCHAR(12) | NN, CHECK | `OPEN`, `CLOSED`, `RECONCILED` |
| opened_at | TIMESTAMPTZ | NN | |
| closed_at | TIMESTAMPTZ | ? | |
| auto_closed | BOOLEAN | NN, DEFAULT false | ST13 |
| expected_cash | BIGINT | ? | Tổng tiền mặt hệ thống ghi nhận, tính lúc chốt |
| expected_transfer | BIGINT | ? | Tổng chuyển khoản, tính lúc chốt |
| counted_cash | BIGINT | ? | Tiền mặt thực đếm; NULL nếu tự chốt |
| difference | BIGINT | ? | counted_cash − expected_cash, ghi khi đối soát |
| reconcile_note | TEXT | ? | |
| reconciled_by | BIGINT | ?, FK→accounts | BRANCH_MANAGER |
| reconciled_at | TIMESTAMPTZ | ? | |

- `UNIQUE (cashier_id) WHERE status = 'OPEN'` — tối đa 1 ca mở (BR-TG-05)
- `CHECK (status <> 'RECONCILED' OR counted_cash IS NOT NULL)`
- `CHECK (status <> 'CLOSED' OR auto_closed OR counted_cash IS NOT NULL)`
- Index cho ST13: `(branch_id, is_after_hours) WHERE status = 'OPEN'`
- Điều kiện mở ca (trong/ngoài giờ mở cửa, cờ cấp cứu của chi nhánh) kiểm tra ở ứng dụng vì phụ thuộc `opening_hours`, `holidays`.
- Index: `(cashier_id)`, `(reconciled_by) WHERE reconciled_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)
- Index: `(branch_id, business_date DESC, id DESC)` — danh sách ca của chi nhánh (V19, ADR-0064)

### `payments` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| code | VARCHAR(20) | NN, UQ | Số phiếu thu |
| branch_id | BIGINT | NN, FK→branches | |
| customer_id | BIGINT | NN, FK→customers | Thu gộp chỉ cùng khách, cùng chi nhánh (BR-TG-03) |
| cashier_shift_id | BIGINT | NN, FK→cashier_shifts | |
| method | VARCHAR(10) | NN, CHECK | `CASH`, `TRANSFER` |
| amount | BIGINT | NN, CHECK ≥ 0 | = tổng các Order (BR-TG-02); cho phép 0 (*Nhật ký quyết định* mục 10) |
| received_by | BIGINT | NN, FK→accounts | |
| paid_at | TIMESTAMPTZ | NN | |

- Index: `(cashier_shift_id, method)` để tổng hợp khi chốt ca
- Thu tiền là một transaction: khóa các `orders` (`FOR UPDATE`), kiểm tra `PENDING` và cùng khách/chi nhánh, khóa `stock_lots` liên quan, kiểm tra tồn, INSERT `payments`, cập nhật `orders`, trừ `stock_lots`, ghi `stock_movements`, ghi `audit_logs` (BR-BH-04, BR-TG-04).

---

- Index: `(received_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 9. Kho (KO) — tầng 2

### `suppliers` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| name | VARCHAR(200) | NN | |
| phone | VARCHAR(15) | NN | |
| address | VARCHAR(300) | ? | |
| is_active | BOOLEAN | NN, DEFAULT true | Ngừng hợp tác (BR-KO-02) |

### `inventory_items` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | |
| product_id | BIGINT | NN, FK→products | |
| min_quantity | INT | NN, DEFAULT 0, CHECK ≥ 0 | Tồn tối thiểu (BR-KO-07) |

- `UNIQUE (branch_id, product_id)`
- Tồn khả dụng không lưu, tính bằng tổng `stock_lots.quantity` của lô chưa hết hạn (BR-KO-01). Nếu cần nhanh cho trang công khai (BR-CK-03) thì tạo view.

### `stock_lots` — PART của InventoryItem

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| inventory_item_id | BIGINT | NN, FK→inventory_items | |
| lot_number | VARCHAR(50) | ? | NULL với lô mặc định |
| expiry_date | DATE | ? | NULL với lô mặc định |
| quantity | INT | NN, CHECK ≥ 0 | Số dư; không bao giờ âm (BR-KO-01) |
| is_default | BOOLEAN | NN, DEFAULT false | Lô duy nhất của sản phẩm không quản lý hạn dùng |

- `UNIQUE (inventory_item_id) WHERE is_default`
- `UNIQUE (inventory_item_id, lot_number, expiry_date) WHERE NOT is_default` — nhập lại cùng số lô và hạn thì cộng vào lô cũ [ERD]
- `CHECK (is_default = (lot_number IS NULL AND expiry_date IS NULL))`
- Index FEFO: `(inventory_item_id, expiry_date) WHERE quantity > 0`

### `stock_receipts` — ROOT · SM #9

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| code | VARCHAR(20) | NN, UQ | Dãy số liên tục, không xóa phiếu (BR-KO-03) |
| branch_id | BIGINT | NN, FK→branches | |
| supplier_id | BIGINT | NN, FK→suppliers | |
| receipt_date | DATE | NN | |
| status | VARCHAR(10) | NN, CHECK | `DRAFT`, `CONFIRMED`, `CANCELLED` |
| note | TEXT | ? | |
| created_by | BIGINT | NN, FK→accounts | |
| confirmed_by | BIGINT | ?, FK→accounts | |
| confirmed_at | TIMESTAMPTZ | ? | |
| cancelled_by | BIGINT | ?, FK→accounts | |
| cancelled_at | TIMESTAMPTZ | ? | |
| cancel_reason | VARCHAR(300) | ? | |

- Index: `(created_by)`, `(confirmed_by) WHERE confirmed_by IS NOT NULL`, `(cancelled_by) WHERE cancelled_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `stock_receipt_lines` — PART của StockReceipt

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| stock_receipt_id | BIGINT | NN, FK→stock_receipts | |
| product_id | BIGINT | NN, FK→products | |
| quantity | INT | NN, CHECK > 0 | |
| unit_cost | BIGINT | NN, CHECK ≥ 0 | Giá nhập |
| lot_number | VARCHAR(50) | ? | Bắt buộc nếu `tracks_expiry` |
| expiry_date | DATE | ? | Bắt buộc nếu `tracks_expiry`, sau ngày nhập |
| stock_lot_id | BIGINT | ?, FK→stock_lots | Gán khi xác nhận; dùng để hủy phiếu đúng lô (BR-KO-04) |

### `stock_adjustments` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| code | VARCHAR(20) | NN, UQ | |
| branch_id | BIGINT | NN, FK→branches | |
| reason | VARCHAR(20) | NN, CHECK | `DAMAGED`, `EXPIRED`, `COUNT_MISMATCH`, `OTHER` (BR-KO-06) |
| note | TEXT | ? | Bắt buộc khi `OTHER` |
| created_by | BIGINT | NN, FK→accounts | |

- `CHECK (reason <> 'OTHER' OR note IS NOT NULL)`
- Không có trạng thái: lưu là có hiệu lực ngay.
- Index: `(created_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `stock_adjustment_lines` — PART của StockAdjustment

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| stock_adjustment_id | BIGINT | NN, FK→stock_adjustments | |
| stock_lot_id | BIGINT | NN, FK→stock_lots | |
| quantity_delta | INT | NN, CHECK ≠ 0 | Âm = giảm, dương = tăng |

### `stock_movements` — LOG

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| stock_lot_id | BIGINT | NN, FK→stock_lots | |
| movement_type | VARCHAR(20) | NN, CHECK | `RECEIPT`, `RECEIPT_CANCEL`, `SALE`, `VACCINATION`, `VACCINATION_REVERT`, `ADJUSTMENT` (`SALE_RETURN` của ADR-0138 không làm: trả hàng bỏ ở ADR-0156) |
| quantity_delta | INT | NN, CHECK ≠ 0 | |
| balance_after | INT | NN, CHECK ≥ 0 | Số dư lô sau biến động |
| source_type | VARCHAR(30) | NN | `stock_receipts`, `orders`, `vaccinations`, `stock_adjustments` |
| source_id | BIGINT | NN | Không đặt FK vì đa hình; mũi tiêm bị xóa vẫn giữ `source_id` để truy vết |
| created_by | BIGINT | NN, FK→accounts | |

- Index: `(stock_lot_id, created_at)`; `(source_type, source_id)`
- Mọi cập nhật `stock_lots.quantity` phải INSERT một dòng ở đây trong cùng transaction (nguyên tắc 5 của domain model).

---

- Index: `(created_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 10. Nội dung & feedback (BV, CK, DG) — tầng 2

### `article_categories` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| name | VARCHAR(100) | NN, UQ | |
| slug | VARCHAR(120) | NN, UQ | |
| is_hidden | BOOLEAN | NN, DEFAULT false | BR-BV-04 |

### `articles` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| category_id | BIGINT | NN, FK→article_categories | |
| title | VARCHAR(250) | NN | |
| slug | VARCHAR(270) | NN, UQ | Khóa sau lần xuất bản đầu (BR-BV-01) |
| cover_image_url | VARCHAR(500) | ? | |
| summary | VARCHAR(500) | ? | |
| content | TEXT | NN | HTML đã lọc |
| author_display_name | VARCHAR(100) | NN | |
| status | VARCHAR(10) | NN, CHECK | `DRAFT`, `PUBLISHED`, `HIDDEN` (BR-BV-02) |
| first_published_at | TIMESTAMPTZ | ? | Khác NULL thì không xóa, không đổi slug |
| created_by | BIGINT | NN, FK→accounts | SUPER_MANAGER |

- Index: `(status, first_published_at DESC)`; `(category_id, status)`
- Index: `(created_by)` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `page_contents` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| key | VARCHAR(50) | PK | `HOME_BANNER`, `ABOUT`, `POLICY`, `FAQ` |
| title | VARCHAR(250) | ? | |
| content | JSONB | NN | Cấu trúc tùy trang: danh sách banner, câu hỏi FAQ… |
| updated_by | BIGINT | ?, FK→accounts | |

- Index: `(updated_by) WHERE updated_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

### `feedbacks` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| customer_id | BIGINT | NN, FK→customers | |
| topic | VARCHAR(20) | NN, CHECK | `BRANCH_SERVICE`, `WEBSITE`, `OTHER` |
| branch_id | BIGINT | ?, FK→branches | |
| rating | SMALLINT | ?, CHECK 1–5 | |
| content | VARCHAR(2000) | NN | Tối thiểu 10 ký tự |

- `CHECK (topic <> 'BRANCH_SERVICE' OR branch_id IS NOT NULL)`
- `CHECK (char_length(content) >= 10)`
- Không trạng thái (ADR-0122); xóa cứng sau 30 ngày bởi ST24 (BR-DG-05). Index: `(customer_id, created_at)` cho giới hạn 5/ngày; `(branch_id, created_at)`; `(created_at)` cho ST24. Cột `status`, `seen_at`, `resolved_by`, `resolved_at`, `resolution_note` của V1 bỏ ở V51

---

- Index: `(resolved_by) WHERE resolved_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 11. Chăm sóc khách & thông báo (TB)

### `care_tasks` — ROOT · SM #10

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | Chi nhánh phụ trách (BR-TB-02) |
| customer_id | BIGINT | NN, FK→customers | Chủ tại thời điểm sinh task |
| pet_id | BIGINT | NN, FK→pets | |
| task_type | VARCHAR(20) | NN, CHECK | `VACCINE_DUE`, `VACCINE_OVERDUE`, `FOLLOW_UP_DUE`, `PICKUP_OVERDUE` |
| vaccination_id | BIGINT | ?, FK→vaccinations | |
| medical_record_id | BIGINT | ?, FK→medical_records(visit_id) | |
| boarding_booking_id | BIGINT | ?, FK→boarding_bookings | |
| due_date | DATE | NN | Ngày tái chủng / tái khám / ngày quá hạn |
| status | VARCHAR(10) | NN, CHECK | `OPEN`, `DONE`, `CANCELLED` |
| result | VARCHAR(15) | ?, CHECK | `REACHED`, `UNREACHABLE` |
| note | TEXT | ? | |
| cancel_reason | VARCHAR(300) | ? | |
| handled_by | BIGINT | ?, FK→accounts | Lễ tân |
| handled_at | TIMESTAMPTZ | ? | |

- Đúng 1 đối tượng theo loại:
  `CHECK ((task_type IN ('VACCINE_DUE','VACCINE_OVERDUE') AND vaccination_id IS NOT NULL AND medical_record_id IS NULL AND boarding_booking_id IS NULL) OR (task_type = 'FOLLOW_UP_DUE' AND medical_record_id IS NOT NULL AND vaccination_id IS NULL AND boarding_booking_id IS NULL) OR (task_type = 'PICKUP_OVERDUE' AND boarding_booking_id IS NOT NULL AND vaccination_id IS NULL AND medical_record_id IS NULL))`
- `CHECK ((status = 'DONE') = (result IS NOT NULL))`
- `UNIQUE (vaccination_id) WHERE task_type = 'VACCINE_OVERDUE'` — tối đa 1 task quá hạn/mũi (BR-TB-04)
- `UNIQUE (boarding_booking_id) WHERE task_type = 'PICKUP_OVERDUE'` [ERD]
- Index: `(branch_id, status, due_date)` — danh sách việc của lễ tân
- Index: `(handled_by) WHERE handled_by IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)
- Index: `(vaccination_id) WHERE vaccination_id IS NOT NULL`, `(medical_record_id) WHERE medical_record_id IS NOT NULL` — hủy task hệ thống, kiểm FK khi xóa mũi (V22, ADR-0081)
- `CHECK` trạng thái ↔ cột xử lý (V22, ADR-0081): `OPEN` không `note / cancel_reason / handled_by / handled_at`; `DONE` có `note, handled_by, handled_at`, không `cancel_reason`; `CANCELLED` có `cancel_reason, handled_at` (`handled_by` NULL = hệ thống hủy)

### `notifications` — ROOT

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| account_id | BIGINT | NN, FK→accounts | |
| type | VARCHAR(40) | NN | Ví dụ `APPOINTMENT_REMINDER`, `CARE_LOG_ABNORMAL` |
| title | VARCHAR(200) | NN | |
| body | TEXT | NN | |
| link_url | VARCHAR(500) | ? | Ví dụ link form đặt lịch điền sẵn (BR-TB-01) |
| read_at | TIMESTAMPTZ | ? | |

- Index: `(account_id, read_at, created_at DESC)`

### `notification_outbox` — LOG

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| channel | VARCHAR(10) | NN, CHECK | `EMAIL`, `IN_APP` |
| template_code | VARCHAR(50) | NN, FK→notification_templates | |
| recipient_email | VARCHAR(255) | ? | |
| recipient_account_id | BIGINT | ?, FK→accounts | |
| payload | JSONB | NN | Giá trị biến của mẫu |
| status | VARCHAR(10) | NN, CHECK | `PENDING`, `SENT`, `FAILED` |
| attempts | SMALLINT | NN, DEFAULT 0 | |
| next_attempt_at | TIMESTAMPTZ | NN | |
| last_error | TEXT | ? | |
| sent_at | TIMESTAMPTZ | ? | |

- Index: `(status, next_attempt_at)` cho ST20
- Index partial `(next_attempt_at, id) WHERE status = 'PENDING' AND channel = 'IN_APP'` cho luồng IN_APP của ST20 (V6, mục 13 Nhật ký quyết định)
- Ghi outbox trong cùng transaction với sự kiện nghiệp vụ, worker gửi sau. Nhờ vậy rollback nghiệp vụ thì không gửi nhầm thông báo.

---

- Index: `(recipient_account_id) WHERE recipient_account_id IS NOT NULL` — kiểm FK khi xóa `accounts` (V7, ADR-0018)

## 12. Đối chiếu domain model → bảng

| Model | Bảng | Model | Bảng |
|---|---|---|---|
| Account | `accounts` | Visit | `visits` |
| StaffProfile | `staff_profiles` | VisitAssignment | `visit_assignments` |
| OtpToken | `otp_tokens` | MedicalRecord | `medical_records` |
| Session | `sessions` | MedicalRecordAddendum | `medical_record_addenda` |
| AuditLog | `audit_logs` | PrescriptionItem | `prescription_items` |
| SystemConfig | `system_configs` | Vaccination | `vaccinations` |
| NotificationTemplate | `notification_templates` | Kennel | `kennels` |
| Branch | `branches` | BoardingBooking | `boarding_bookings` |
| OpeningHours | `opening_hours` | BoardingCheckIn | `boarding_check_ins` |
| Holiday | `holidays` | CareLog | `care_logs`, `care_log_addenda` |
| BranchService | `branch_services` | Order | `orders` |
| BranchQuotaDefault, SlotQuota | `branch_quota_defaults`, `slot_quotas` | OrderLine | `order_lines` |
| Customer | `customers` | Payment | `payments` |
| Address | `addresses` | CashierShift | `cashier_shifts` |
| Pet | `pets` | Supplier | `suppliers` |
| WeightRecord | `weight_records` | InventoryItem | `inventory_items` |
| PetAllergy | `pet_allergies` | — | — |
| ProductCategory | `product_categories` | StockLot | `stock_lots` |
| Product | `products` | StockReceipt | `stock_receipts`, `stock_receipt_lines` |
| Service | `services` | StockAdjustment | `stock_adjustments`, `stock_adjustment_lines` |
| KennelType | `kennel_types` | StockMovement | `stock_movements` |
| VaccineType | `vaccine_types` | ArticleCategory, Article | `article_categories`, `articles` |
| VaccinationProtocol | `vaccination_protocols` | PageContent | `page_contents` |
| Appointment | `appointments` | Feedback | `feedbacks` |
| BookingRestriction | `booking_restrictions` | CareTask | `care_tasks` |
| | | Notification, NotificationOutbox | `notifications`, `notification_outbox` |

Tổng: 55 bảng = 52 model + 3 bảng con tách ra (`care_log_addenda`, `stock_receipt_lines`, `stock_adjustment_lines`).

---

## 13. Nhật ký quyết định

Mục 1–4: các câu hỏi mở của bản v14, chốt ở v15. Mục 5: thay đổi ở v16. Mục 6–10: quyết định khi viết migration `V1__init_schema.sql` (2026-10-03). Mục 11: worker ST20 (2026-10-07). Mục 12: ST02 (2026-10-07). Mục 13: ST20 kênh IN_APP (2026-10-07). Mục 15: OTP liên kết hồ sơ (2026-10-09). Mục 16: sổ địa chỉ (2026-10-10). Mục 17–19: index và mã chứng từ của BE-2 (T17–T19, 2026-10-16/17). Mục 20: mã lịch hẹn (2026-10-15). Mục 21: xóa dòng đơn thuốc (2026-10-26). Mục 22: ràng buộc `care_tasks` (2026-10-27).

| # | Vấn đề | Quyết định | Ảnh hưởng tới bảng |
|---|---|---|---|
| 1 | Quota mặc định theo chi nhánh | Thêm quota mặc định theo chi nhánh × nhóm dịch vụ; quota từng khung là ngoại lệ (BR-LH-03) | Thêm `branch_quota_defaults` |
| 2 | Báo cáo công suất chuồng | Bỏ báo cáo; tình trạng chuồng xem trực tiếp ở UC54 (BR-BC-03) | Không cần lịch sử trạng thái `kennels` |
| 3 | Mũi tiêm ngoài hệ thống | Không ghi nhận. Hệ thống chỉ tin dữ liệu tiêm do chính hệ thống ghi nhận; tiền sử do chủ khai ghi trong bệnh án (bỏ BR-KB-05) | `vaccinations` bỏ `is_external`, `external_brand`, `external_place`; `protocol_id`, `product_id`, `stock_lot_id`, `order_line_id`, `next_due_date` thành NOT NULL |
| 4 | Thu tiền cấp cứu ngoài giờ | Thu như bình thường, giá như trong giờ, qua ca thu ngân ngoài giờ; ca tự chốt khi đến giờ mở cửa kế tiếp (BR-CN-05, BR-TG-05) | `cashier_shifts` thêm `is_after_hours` |
| 5 | Định danh bằng SĐT chưa xác thực (v16) | Email là định danh duy nhất. SĐT không duy nhất ở mọi nơi, không bắt buộc với tài khoản và hồ sơ online; liên kết hồ sơ chuyển thành gợi ý sau khi xác thực email (BR-TK-01, 15, 16, 19, BR-KH-01, 10). CCCD không lưu | `accounts`: bỏ `UQ` của `phone`, `phone` chỉ dùng cho nhân viên, bỏ `pending_customer_id`. `customers`: bỏ `UQ` của `phone`, `phone` cho phép NULL với hồ sơ online, thêm `link_decision_pending`. `otp_tokens`: thêm `customer_id` |
| 6 | `audit_logs` chỉ thêm mới (BR-QT-16) | Ứng dụng kết nối bằng owner của DB nên không thu hồi quyền được; dùng trigger `BEFORE UPDATE OR DELETE` và `BEFORE TRUNCATE` ném lỗi, có hiệu lực với mọi user | `audit_logs`: trigger `trg_audit_logs_no_update_delete`, `trg_audit_logs_no_truncate`. **Đã gỡ ở V31 (2026-11-03, docs/adr/0098)**: BR-QT-16 chỉ còn ở tầng ứng dụng |
| 7 | Độ dài cột trạng thái/loại | §0 ghi `VARCHAR(30)` nhưng từng bảng ghi 10–20, và `external_reason VARCHAR(20)` không chứa nổi `OUT_OF_STOCK_AT_PRESCRIBE` (25 ký tự). Thống nhất `VARCHAR(30)` cho mọi cột có `CHECK` danh sách giá trị | Mọi cột enum |
| 8 | `EXCLUDE` chồng ngày lưu trú | `pet_id WITH =` trong index gist cần extension `btree_gist` | Migration chạy `CREATE EXTENSION IF NOT EXISTS btree_gist` (cần quyền owner/superuser) |
| 9 | FK của `audit_logs.actor_account_id` | BR-QT-15 ghi audit cả đăng nhập thất bại nên có thể trỏ tới tài khoản `PENDING`; BR-TK-08 buộc xóa tài khoản đó sau 24h, trong khi BR-QT-16 cấm xóa audit. Bỏ FK để audit tồn tại độc lập với vòng đời tài khoản; ứng dụng luôn ghi kèm `actor_email` | `audit_logs.actor_account_id` không có FK |
| 10 | Phiếu thu 0đ | Giá dịch vụ/sản phẩm cho phép 0 và BR-TG-02 buộc số thu = tổng Order, nên Order 0đ phải thu được (vẫn qua ca thu ngân, có audit) | `payments.amount CHECK ≥ 0` (trước: `> 0`) |
| 11 | `notification_outbox` (LOG) được cập nhật; index cho luồng gửi | Worker ST20 (ADR-0012) cập nhật `status`, `attempts`, `next_attempt_at`, `last_error`, `sent_at` và xóa khóa nhạy cảm (mã OTP, mật khẩu tạm) khỏi `payload` khi dòng vào `SENT`/`FAILED`; các cột còn lại ghi một lần. Thêm index cho luồng OTP để không quét qua tồn đọng thư hàng loạt | `notification_outbox`: index `(status, template_code, next_attempt_at)` (V4) |
| 12 | Hạn của tài khoản `PENDING` (BR-TK-08, ST02) | BR-QT-13 (ưu tiên cao hơn erd) buộc chốt hạn lúc đăng ký: đổi [CFG] `account.pending_ttl_hours` không được làm đổi hạn của tài khoản đang chờ. Thêm cột snapshot như `sessions.expires_at`, `otp_tokens.expires_at` (ADR-0013) | `accounts`: thêm `pending_expires_at`, CHECK có hạn ⇔ `PENDING`, index partial `(pending_expires_at) WHERE status = 'PENDING'`. `otp_tokens`: index `(account_id)` (V5) |
| 13 | Giao thông báo kênh IN_APP (ST20, UC88) | Erd không nói `notifications.type`, `title` lấy từ đâu, và index V1 `(status, next_attempt_at)` không có `channel` nên câu chọn IN_APP phải đọc qua tồn đọng email (ADR-0014) | `notifications.type` = mã mẫu bỏ hậu tố `_APP`; `title` = `subject` của mẫu (mẫu IN_APP bắt buộc có `subject`, quá 200 ký tự thì cắt). `notification_outbox`: index partial `(next_attempt_at, id) WHERE status = 'PENDING' AND channel = 'IN_APP'` (V6) |
| 14 | Index cho cột FK trỏ tới `accounts` | Xóa một dòng `accounts` (ST02, BR-TK-08) kiểm FK `RESTRICT` ở 43 cột / 34 bảng; 38 cột không có index dùng được → quét toàn bảng mỗi cột (ADR-0018, trả nợ D009). Erd không liệt kê index cho các cột `*_by` | V7: index `(<cột>)` cho cột NOT NULL, partial `(<cột>) WHERE <cột> IS NOT NULL` cho cột nullable, ở 34 bảng (dòng `- Index:` ghi "V7, ADR-0018" trong từng bảng) |
| 15 | OTP liên kết hồ sơ (`LINK_PROFILE`, BR-TK-19) | Mã gắn `(account_id, customer_id, target_email)`; xác thực lọc theo cả `customer_id` vì `customers.email` không duy nhất; mã mới hủy mã `LINK_PROFILE` cũ theo tài khoản, không theo email (ADR-0025). Cột `customer_id` (FK → `customers`) chưa có index cho kiểm FK khi xóa hồ sơ online. Các FK khác trỏ tới `customers` thiếu index: nợ D013 | `otp_tokens`: index partial `ix_otp_tokens_customer_id (customer_id) WHERE customer_id IS NOT NULL` (V9). `notification_templates`: seed `OTP_PROFILE_LINK` (V9) |
| 16 | Sổ địa chỉ tự sửa (UC06, BR-TK-18) | §0 không liệt kê BR-TK-18 trong danh sách xóa cứng, dù UC06 / BR-TK-18 cho khách xóa địa chỉ và `addresses` không có cột trạng thái; không bảng nào có FK trỏ tới `addresses`. Chốt **xóa cứng**, thêm BR-TK-18 vào §0. Đọc / đếm theo chủ cần index (ADR-0028) | `addresses`: index `ix_addresses_customer_id (customer_id)` (V10) — trả phần `addresses` của nợ D013 |
| 17 | Index cho FK trỏ tới `pets` / `customers` còn thiếu (T17, ADR-0041) | Xóa thú (BR-KH-06), xóa hồ sơ online (BR-TK-08, BR-TK-19) và `existsByPet` / `isPetInStay` / `existsByCustomer` phải quét toàn bảng; V1 chỉ có index cho `appointments`, `visits.pet_id`, `vaccinations`, `orders`, `feedbacks` | `boarding_bookings (pet_id)`, `boarding_bookings (customer_id)`, `care_tasks (pet_id)`, `care_tasks (customer_id)`, `visits (customer_id)`, `payments (customer_id)` (V13) — trả hết nợ D013 |
| 18 | Mã chứng từ liên tục và index module kho (T18, ADR-0042, 0043) | BR-KO-03 đòi dãy số phiếu liên tục nhưng ERD không có nơi sinh số; `SEQUENCE` / `IDENTITY` để lỗ khi rollback. V1 chỉ có index FEFO, movement và unique của kho | Bảng ngoài ERD `document_counters (doc_type, period, last_value)`, PK `(doc_type, period)` (V14, chỉ `platform/sequence/DocumentCodeGenerator` ghi); index `inventory_items (product_id)`, `stock_receipts (branch_id, receipt_date DESC, id DESC)` và `(supplier_id)`, `stock_receipt_lines (stock_receipt_id)`, `(product_id)`, `(stock_lot_id) WHERE NOT NULL`, `stock_adjustments (branch_id, created_at DESC, id DESC)`, `stock_adjustment_lines (stock_adjustment_id)`, `(stock_lot_id)` |
| 19 | Index `order_lines (order_id)` (T19, ADR-0044) | V1 không có index cho `order_lines.order_id`: mọi thao tác trên dòng của một Order, tính lại tổng tiền và kiểm FK khi xóa Order đều quét cả bảng | `V15__order_lines_index.sql`: `ix_order_lines_order_id` |
| 20 | Mã chứng từ của lịch hẹn (`appointments.code`, BR-LH-06 giữ mã khi đổi khung) | §0 chỉ có ví dụ `LH-260115-0007`, không nói cách sinh. Chốt sequence toàn cục: mã = `LH-` + `yyMMdd` (ngày đặt, giờ Việt Nam) + `-` + số của sequence (≥ 4 chữ số, đệm 0). Duy nhất theo cấu tạo, không cần khóa; không reset theo ngày; nhảy cóc khi rollback — chấp nhận vì lịch hẹn không yêu cầu số liên tục (khác phiếu nhập BR-KO-03). `MAXVALUE 9999999999` giữ mã ≤ 20 ký tự, `NO CYCLE` (hết số → lỗi, không trùng) (ADR-0045) | V16 (ban đầu V13, đổi số 2026-10-19 khi sửa rebase vì trùng `V13__pet_customer_fk_indexes.sql`): `appointment_code_seq AS BIGINT MAXVALUE 9999999999 NO CYCLE` |
| 21 | Xóa dòng đơn thuốc (`prescription_items`, visit-v1 #17, BR-KB-03) | §0 chưa liệt kê BR-KB-03 trong các trường hợp xóa cứng, dù BR-BH-02 cho người thêm xóa dòng khi Order `OPEN` và contract #17 có sẵn. Bảng không có cột trạng thái và không bảng nào có FK trỏ tới `prescription_items`. Chốt **xóa cứng**, thêm BR-KB-03 vào §0 (tiền lệ mục 16); ứng dụng xóa dòng đơn trước dòng Order `DRUG` trong cùng transaction vì `order_line_id` là FK `RESTRICT` (ADR-0078). Bệnh án không bị xóa kèm | Không đổi schema (không migration) |
| 22 | Ràng buộc `care_tasks` (nợ D049, T39 phần 2) | Hai câu hủy hệ thống và câu kiểm FK khi xóa mũi ghi nhầm (BR-KB-04) quét bảng (index V1 partial theo `task_type`); DB chưa giữ cột xử lý theo trạng thái (BR-TB-05). Thêm 2 index partial `IS NOT NULL` không lọc trạng thái và 3 CHECK (ADR-0081). Cùng migration seed 4 mẫu nhắc ST04 | `care_tasks`: `ix_care_tasks_vaccination_id`, `ix_care_tasks_medical_record_id`, `ck_care_tasks_open_unhandled`, `ck_care_tasks_done_handled`, `ck_care_tasks_cancelled_reason` (V22) |
| 23 | Index FK của bệnh án / mũi tiêm và CHECK lý do mua ngoài (nợ D043, ADR-0093) | Xem bệnh án (#12), hồ sơ sức khỏe (#21), `existsByVaccineTypeId` và kiểm FK khi xóa dòng cha quét bảng (V1, V7 không tạo index cho bốn cột); `prescription_items.external_reason` chỉ có `IN (...)` nên NULL lọt khi mua ngoài. Thêm 4 index một cột và CHECK `is_external_purchase = (external_reason IS NOT NULL)`. Trigger chặn sửa bệnh án đã khóa / sửa-xóa bản bổ sung: ADR-0093 chấp nhận không làm, ADR-0153 làm ở V65 (hàng 30) | `medical_record_addenda`: `ix_medical_record_addenda_medical_record_id`; `prescription_items`: `ix_prescription_items_medical_record_id`, `ck_prescription_items_external_reason_tied`; `vaccinations`: `ix_vaccinations_visit_id`, `ix_vaccinations_vaccine_type_id` (V28) |
| 24 | Bảng Nhân sự (T51, GĐ2, duyệt T54 ngày 5/11/2026) | Hai ca khác nhau của cùng một nhân viên có thể chồng giờ, nhưng giờ nằm ở `shift_definitions` nên `UNIQUE` không bắt được. Chốt: `UNIQUE` partial chỉ chặn trùng đúng cặp ca – ngày; chồng giờ kiểm trong service dưới khóa dòng `accounts` của nhân viên (BR-NS-02). **BE-1 đã chốt (ADR-0123):** chỉ kiểm trong service dưới khóa `accounts` của nhân viên (`FOR NO KEY UPDATE`) cộng `UNIQUE` partial ở DB, không dùng `EXCLUDE USING gist` (không sao chép giờ vào `shift_assignments`) | `shift_definitions`, `shift_assignments`, `shift_requests` |
| 25 | Kho vector của AI dùng pgvector (T53, ADR-0109 D3) | Cột `ai_chunks.embedding` kiểu `vector(768)`; mọi môi trường (docker-compose, Testcontainers, Postgres của dev) phải dùng ảnh có pgvector; migration `CREATE EXTENSION IF NOT EXISTS vector` cần quyền owner như `btree_gist` (mục 8). Truy hồi lọc `PUBLISHED` và `doc_version = indexed_version` ngay trong SQL | `ai_chunks` |
| 26 | Cột và giá trị mới của bảng có sẵn (T51, T52) | `orders.source` thêm `ONLINE`; `order_lines.line_type` thêm `HOME_FEE` (không `service_id`, `product_id`; sửa hai `CHECK` ở §8); `services.medical_type` thêm `SURGERY`, `INPATIENT`; `appointments` thêm `is_home_visit`, `home_address`, `home_contact_phone`, `home_fee`; `visits.is_home_visit`; `branches.status` thêm `SUSPENDED`, `CLOSED` và `suspended_at`, `suspend_reason`, `expected_resume_on`, `closed_at`, `close_reason`; `customers.merged_into_id`; `articles.status` thêm `PENDING_REVIEW`, `REJECTED` và `author_account_id`, `review_note`, `submitted_at`, `reviewed_by`, `reviewed_at`; `stock_movements.type` thêm `TRANSFER_OUT`, `TRANSFER_IN`, `TRANSFER_CANCEL`, `SALE_RETURN` (`SALE_RETURN` và nguồn `return_requests` thêm ở task 137, ADR-0138); `stock_adjustments.reason` thêm `COUNT_DIFF` (`RETURN_DISCARD` thêm ở V47, gỡ ở V66, ADR-0156); mã chứng từ thêm tiền tố `DH`, `CK`, `KK`, `TH`, `HT`, `NT`, `KN` (`document_code_sequences`, ADR-0043) | nhiều bảng |
| 27 | Migration tầng 3 phần BE-1 (T55b, 6/11/2026, ADR-0113) | `09` ghi cột enum ngắn `VARCHAR(10/20)`: làm `VARCHAR(30)` theo mục 7; `complaint_messages.author_type`, `kind` thêm `NOT NULL`; CHECK cột ↔ trạng thái cho `surgeries`, `admissions`, `admission_orders`, `complaints` (khuôn mục 22); thêm index `admissions (visit_id)`, `admission_orders (prescription_item_id)` một phần và index cho mọi FK → `accounts` (mục 14); `EXCLUDE` chống chồng giờ ca (mục 24) **chưa làm**; `orders.source = ONLINE` đã có ở V42 (ADR-0116: 4 CHECK của `orders`, tiền online ở `payment_transactions`, không vào `payments`); `HOME_FEE`, `SURGERY`, `INPATIENT` đã có ở V41 | `shift_definitions`, `shift_assignments`, `shift_requests`, `surgeries`, `visit_material_usages`, `admissions`, `admission_orders`, `admission_observations`, `complaints`, `complaint_messages`; `appointments`, `visits`, `services`, `order_lines` (V36–V39, V41), `orders` (V42) |
| 28 | Bỏ khiếu nại; `feedbacks` không trạng thái, xóa sau 30 ngày (ADR-0122, 2026-11-08) | `complaints`, `complaint_messages` (V39) bỏ ở V51 chưa viết; `feedbacks` bỏ `status`, `seen_at`, `resolved_by`, `resolved_at`, `resolution_note` và index `(branch_id, status)`, thêm `(branch_id, created_at)` và `(created_at)`. Các dòng liên quan tới `complaints` ở mục 27 và §14 là lịch sử của V39 | Hiện trạng code còn theo V39 (nợ D061) |
| 29 | Nội trú, nền module (T69 N1, 22/11/2026, ADR-0149) | V63 thêm `ck_admissions_source`: `CHECK ((boarding_booking_id IS NULL) <> (kennel_id IS NULL))` — mỗi ca nhập viện có đúng **một** nguồn (nhập từ khám: chuồng điều trị; nhập từ lưu trú: đặt chỗ), V38 và `09` §C chưa nêu; seed hai mẫu `INPATIENT_OBSERVATION_ABNORMAL` / `_APP`. Bảng rỗng nên không dọn dữ liệu | `admissions`, `notification_templates` |
| 30 | Trigger khóa bệnh án (V65, 25/11/2026, ADR-0153; thay quyết định "không làm" của ADR-0093) | Hai trigger làm lớp phòng thủ thứ hai cho BR-KB-01 (lớp thứ nhất vẫn là ứng dụng): `BEFORE UPDATE` trên `medical_records` chặn đổi 5 cột nội dung, `visit_id`, `locked_at` khi `locked_at IS NOT NULL` (cho `follow_up_reminded_at`, `follow_up_cancelled_at`, `last_edited_by`, `updated_at` và lần khóa đầu); `BEFORE UPDATE OR DELETE` và `BEFORE TRUNCATE` trên `medical_record_addenda` (chỉ INSERT). Lỗi là SQLSTATE 23514. `DELETE medical_records` không bị chặn (FK `RESTRICT` chặn khi còn bản bổ sung hoặc đơn thuốc) | `medical_records`, `medical_record_addenda` |

---

## 14. Tầng 3 — bảng bổ sung (GĐ2)

> Đặc tả bổ sung đầu GĐ2 (T51–T53), **duyệt ở T54 ngày 5/11/2026**; migration (T55): AI V34–V35 (T55a, ADR-0110); phần BE-1 V36–V41 (T55b, ADR-0113: Nhân sự, khám tại nhà, phẫu thuật, vật tư tiêu hao, nội trú, khiếu nại, [CFG] + mẫu thông báo, giá trị mới của `medical_type` / `line_type`); Order `ONLINE` V42 (ADR-0116, BE-1 làm thay BE-2); phần BE-2 còn lại (V43–V49, T55c) chưa có. Cột chung `created_at`, `updated_at` như §0. Mọi khóa ngoại `ON DELETE RESTRICT`. Quy tắc ở `02`, trạng thái ở `03`, model ở `04` §12.

### 14.1 Nhân sự (NS) — T51

### `shift_definitions` — REF

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | Ca thuộc đúng một chi nhánh (BR-NS-01) |
| name | VARCHAR(60) | NN | Ví dụ "Ca sáng" |
| start_time | TIME | NN | Giờ Việt Nam |
| end_time | TIME | NN | Giờ Việt Nam |
| is_active | BOOLEAN | NN, DEFAULT true | Ngừng dùng thay cho xóa |

- `CHECK (start_time < end_time)` — không có ca qua nửa đêm (BR-NS-01)
- `UNIQUE INDEX (branch_id, lower(name))` (index theo biểu thức, không phải ràng buộc bảng) — tên không trùng trong chi nhánh, không phân biệt hoa thường
- Index: `(branch_id, is_active)` — danh sách ca khi phân ca

### `shift_assignments` — ROOT · SM #12

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| branch_id | BIGINT | NN, FK→branches | Chi nhánh của ca; phải trùng `shift_definitions.branch_id` và chi nhánh của nhân viên lúc phân (kiểm trong service) |
| staff_id | BIGINT | NN, FK→accounts | Nhân viên A06–A08 |
| shift_definition_id | BIGINT | NN, FK→shift_definitions | Đổi khi duyệt `SWAP` (Phân ca#5) |
| work_date | DATE | NN | Theo giờ Việt Nam |
| status | VARCHAR(30) | NN, CHECK | `SCHEDULED`, `ON_LEAVE`, `ABSENT`, `CANCELLED` |
| source | VARCHAR(30) | NN, CHECK | `SELF` (nhân viên tự đăng ký, BR-NS-11), `MANAGER` (quản lý phân hộ, BR-NS-02). *(ADR-0123; V36 chưa có cột, thêm ở V61 của T58, đánh số lại từ V55 ngày 23/11/2026)* |
| reason | VARCHAR(300) | ? | Lý do vắng đột xuất, hủy, hoặc nghỉ được duyệt (`ON_LEAVE`: chép lý do của yêu cầu nghỉ, ADR-0149) |
| status_changed_by | BIGINT | ?, FK→accounts | Người xử lý; NULL nếu hệ thống chuyển |
| status_changed_at | TIMESTAMPTZ | ? | Lúc rời `SCHEDULED` |

- `CHECK ((status = 'SCHEDULED') = (status_changed_at IS NULL))`
- `CHECK (status NOT IN ('ABSENT', 'CANCELLED') OR reason IS NOT NULL)` (BR-NS-02, 07)
- `UNIQUE (staff_id, shift_definition_id, work_date) WHERE status = 'SCHEDULED'` — chặn trùng đúng cặp ca – ngày; chồng giờ giữa hai ca khác nhau kiểm trong service (§13 mục 24)
- Index: `(branch_id, work_date)` — lịch chi nhánh (UC34); `(staff_id, work_date)` — lịch của tôi (UC35) và kiểm chồng giờ
- Index: `(shift_definition_id) WHERE status = 'SCHEDULED'` — kiểm "ngừng dùng ca còn phân ca" (BR-NS-01)
- Index: `(status_changed_by) WHERE status_changed_by IS NOT NULL` — kiểm FK khi xóa `accounts` (cùng mẫu V7, ADR-0018)

### `shift_requests` — ROOT · SM #11

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | BIGINT | PK | |
| assignment_id | BIGINT | NN, FK→shift_assignments | |
| requester_id | BIGINT | NN, FK→accounts | Người gửi = nhân viên của phân ca (BR-NS-04) |
| request_type | VARCHAR(30) | NN, CHECK | `LEAVE`, `SWAP` |
| current_shift_definition_id | BIGINT | NN, FK→shift_definitions | Ca của phân ca **lúc gửi** (ảnh chụp; V60, ADR-0150): duyệt `SWAP` đổi ca của phân ca nên yêu cầu tự giữ ca gốc |
| target_shift_definition_id | BIGINT | ?, FK→shift_definitions | Ca đích của `SWAP` |
| reason | VARCHAR(300) | NN | Lý do của nhân viên |
| status | VARCHAR(30) | NN, CHECK | `PENDING`, `APPROVED`, `REJECTED`, `WITHDRAWN` |
| decided_by | BIGINT | ?, FK→accounts | BRANCH_MANAGER duyệt / từ chối; NULL nếu hệ thống từ chối hoặc người gửi rút |
| decision_note | VARCHAR(300) | ? | Lý do từ chối (hoặc câu do hệ thống ghi) |
| closed_at | TIMESTAMPTZ | ? | Lúc rời `PENDING` |

- `CHECK ((request_type = 'SWAP') = (target_shift_definition_id IS NOT NULL))`
- `CHECK (target_shift_definition_id IS NULL OR target_shift_definition_id <> current_shift_definition_id)` (V60)
- `CHECK ((status = 'PENDING') = (closed_at IS NULL))`
- `CHECK (status <> 'REJECTED' OR decision_note IS NOT NULL)`; `CHECK (status <> 'APPROVED' OR decided_by IS NOT NULL)`
- `UNIQUE (assignment_id) WHERE status = 'PENDING'` — tối đa 1 yêu cầu chờ mỗi phân ca (BR-NS-04)
- Index: `(requester_id, created_at DESC)` — yêu cầu của tôi; `(status, created_at, id)` — danh sách chờ duyệt của chi nhánh (nối `shift_assignments.branch_id`)
- Index: `(assignment_id)`, `(target_shift_definition_id) WHERE target_shift_definition_id IS NOT NULL`, `(decided_by) WHERE decided_by IS NOT NULL` — kiểm FK khi xóa dòng cha

### 14.2 Bảng ở file chuyên đề

> Cột, kiểu, ràng buộc và index ở file nguồn; **không chép lại ở đây**. Quy ước cột ở đầu `08` và `09` (`*_at` là `TIMESTAMPTZ`, `*_by` / `*_id` là `BIGINT` khóa ngoại, `?` là cho phép NULL). `07` đã viết đủ kiểu từng cột.

| Bảng | Loại | SM | Nguồn |
|---|---|---|---|
| `ai_documents` | ROOT | #13 | `07` §8 |
| `ai_chunks` | PART |  | `07` §8 |
| `ai_chat_logs` | LOG |  | `07` §8 |
| `ai_item_profiles` | REF |  | `07` §8 |
| `ai_reco_events` | LOG |  | `07` §8 |
| `shipping_fee_configs` | REF |  | `08` §A |
| `branch_home_visit_fees` | REF |  | `08` §A |
| `service_material_norms` | REF |  | `08` §A |
| `carts` | ROOT |  | `08` §B |
| `cart_items` | PART |  | `08` §B |
| `online_orders` | ROOT | #14 | `08` §B |
| `stock_reservations` | PART |  | `08` §B |
| `payment_transactions` | ROOT | #15 | `08` §C |
| ~~`payment_reconciliations`~~ (gỡ ở V68, ADR-0162) | ROOT |  | `08` §C |
| ~~`reconciliation_items`~~ (gỡ ở V68, ADR-0162) | PART |  | `08` §C |
| ~~`return_requests`, `return_request_lines`, `refunds`~~ | — | ~~#16, #17~~ | bỏ ở ADR-0156; V46 tạo, V66 gỡ |
| `stock_transfers` | ROOT | #18 | `08` §E |
| `stock_transfer_lines` | PART |  | `08` §E |
| `stock_counts` | ROOT | #19 | `08` §E |
| `stock_count_lines` | PART |  | `08` §E |
| `customer_merges` | LOG |  | `08` §F.2 |
| `article_comments` | ROOT |  | `08` §F.3 |
| ~~`surgeries`~~ | — | ~~#23~~ | bỏ ở ADR-0125; bảng còn trong DB tới V51 (D063) |
| `admissions` | ROOT | #24 | `09` §C |
| `admission_orders` | ROOT | #25 | `09` §C |
| `admission_observations` | LOG |  | `09` §C |
| `visit_material_usages` | LOG |  | `09` §E |
