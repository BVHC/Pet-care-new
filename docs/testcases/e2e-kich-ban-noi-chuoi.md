# Kịch bản E2E nối chuỗi: một ngày làm việc của PetCare

Kịch bản này chạy **toàn bộ các luồng chính trong một ngày**, trên stack Docker thật (FE ↔ BE ↔ Postgres ↔ Mailpit). Khác với `e2e-huong-dan-test-tay.md` (mỗi luồng chạy riêng), ở đây **kết quả của bước trước là đầu vào của bước sau**. Ví dụ:
- khách mới đăng ký ở P1 bị NO_SHOW ở P8, bị hạn chế, được gỡ, rồi được bác sĩ mới tạo ở P2 khám;
- mũi tiêm ghi ở P4 là điều kiện để nhận lưu trú ở P10;
- tổng các phiếu thu từ P4 đến P11 phải khớp số chốt ca và báo cáo doanh thu ở P17.

Đối chiếu với code ở nhánh `manh` @ `5cdb6a2d` và seed `BE/scripts/seed/` ngày 20/12/2026 (lô `RAB2612` hết hạn 05/01/2027). `origin/dev` có commit `3fae614e` đổi sidebar nhân viên, nên tên menu có thể lệch đôi chút: lấy đường dẫn (`/admin/...`) làm chuẩn.

---

## 0. Cách dùng

### 0.1 Quy ước

- **Mỗi bước** có: mã (`P4.3`), người làm, việc làm, **mong đợi**, và khi cần thì **Ghi** một biến `{TÊN}` vào *Sổ biến* (§0.4).
  - Bước sau dùng biến đã ghi, không tự tạo dữ liệu mới ngoài kịch bản.
  - Nếu một bước hỏng, **các bước dùng biến của nó cũng không chạy được**. Bảng phụ thuộc ở §0.3 cho biết phải dừng tới đâu.
- **Giao diện:** http://localhost:5173. Mỗi vai trò dùng một cửa sổ riêng (Chrome profile khác, hoặc ẩn danh), vì phiên đăng nhập lưu trong trình duyệt.
- **Email:** http://localhost:8025 (Mailpit).
- **SQL kiểm tra:** `docker exec -it petcare-postgres psql -U postgres -d petcare`. Các câu dùng chung ở §0.5.
- **Mật khẩu seed:** `Petcare123`. Tài khoản: `e2e-huong-dan-test-tay.md` §0.2 hoặc `BE/scripts/seed/README.md`.
- Gặp lỗi thì ghi vào **Bảng ghi lỗi** ở cuối file, kèm mã bước.

### 0.2 Chọn ngày chạy và lịch trong ngày

- **Chạy vào một ngày T2–T7.** Chi nhánh mở 08:00–12:00 và 13:30–19:00. Chủ nhật chỉ mở buổi sáng, không đủ thời gian cho cả kịch bản.
- Gọi ngày chạy là **D**. Các ngày D+1, D+2… dùng cho lịch hẹn tương lai.
- Bắt đầu khoảng **07:30**, xong khoảng **17:00**.

Một số bước phụ thuộc job chạy nền, nên phải làm đúng thứ tự thời gian:

| Mốc | Việc | Vì sao |
|---|---|---|
| Trước 08:00 | P0, P1, P2 | Không cần giờ mở cửa |
| 08:00 | P3: mở ca thu ngân, đặt lịch NO_SHOW cho Bin | NO_SHOW cần ≈ 25 phút sau giờ hẹn |
| 08:15–09:00 | P4–P7 | Lượt khám trong ngày |
| ≈ 09:00 | P8: kiểm NO_SHOW, gỡ hạn chế, khám Bin | ST05 chạy mỗi 5 phút |
| 09:00–11:30 | P9–P12 | |
| Phút 10 / 40 của các giờ sau P4–P5 | P13: kiểm nhắc tiêm / tái khám | ST04 chạy mỗi giờ (07–20h) ở phút 10 và 40 |
| 13:30–16:30 | P14–P16 | |
| 16:30 | P17: chốt ca, đối soát, báo cáo | Trước giờ ST13 tự chốt ca (19:00 + 30 phút) |
| Cuối ngày | P18: dọn dẹp | Trả [CFG] về mặc định |

### 0.3 Chuỗi phụ thuộc

```
P0 Chuẩn bị ([CFG], phí ship, dịch vụ nội trú, quota)
 ├─► P1 Định danh ──► {KH_MOI}, {BIN} ─┬─► P8 NO_SHOW → hạn chế → gỡ → khám Bin ─► P15 AI gợi ý (dị ứng)
 │        │                            └─► P12 Đơn online ─────────────────────────► P17 Báo cáo HBT
 │        ├─► Bích liên kết hồ sơ ─────────► P7 Tom: khách bỏ về
 │        └─► Hoa đặt lại mật khẩu ────────► P3 Miu: đổi lịch, hủy, hủy muộn
 ├─► P2 Nhân sự ──► {VET_MOI} ─┬─► P8 khám Bin ─► P17 khóa / mở khóa tài khoản
 │                             └─► P16 Ca làm việc
 └─► P3 Mở ca ──► {CA_1} ──► mọi lần thu tiền P4–P11 ──► P17 chốt ca, đối soát (tổng phải khớp)
P4 Tiêm Rex ─► P10 Lưu trú Rex ─► nội trú đường (b) ─► thu gộp
P4 Tiêm Mochi, Mực ─► P13 nhắc tiêm (email cho Mochi; Care Task cho Mực vì khách không có email) ─► P14 Mochi mất
P5 Khám Lu (hẹn tái khám) ─► P13 nhắc tái khám ─► đặt lại từ link ─► ST03 nhắc lịch
P6 Grooming Na ─► P14 chuyển chủ Na sang {KH_MOI}
P9 Bán lẻ (FEFO 2 lô), P11 Nội trú Vàng (đường a) ─► P17
```

### 0.4 Sổ biến (điền khi chạy)

| Biến | Ghi ở | Giá trị | Dùng ở |
|---|---|---|---|
| `{D}` ngày chạy | P0 | | mọi nơi |
| `{T0}` giờ bắt đầu (để lọc audit) | P0 | | P17 |
| `{KH_MOI}` email khách mới | P1.1 | | P1, P8, P12, P14, P15 |
| `{BIN}` id thú Bin | P1.3 | | P8, P15 |
| `{VET_MOI}` email bác sĩ mới | P2.1 | | P8, P16, P17 |
| `{CA_1}` id ca thu ngân CG | P3.1 | | P4–P11, P17 |
| `{S_NS}` khung giờ NO_SHOW của Bin | P3.4 | | P8 |
| `{LH_REX}` mã lịch tiêm của Rex | P4.1 | | P4 |
| `{PT_VIET}` mã phiếu thu Rex + Na | P6.4 | | P17 |
| `{PT_MINHANH}` mã phiếu thu Lu + Mochi (chuyển khoản) | P5.7 | | P17 |
| `{T_NA}` tổng Order grooming của Na | P6.3 | (dự kiến 150 000) | P6, P17 |
| `{LT_REX}` mã đặt chỗ lưu trú Rex | P10.1 | | P10 |
| `{DO_1}` `{DO_2}` `{DO_3}` mã đơn online | P12 | | P12, P17 |
| `{GD_1}` mã giao dịch thanh toán của `{DO_1}` | P12.3 | | P12.4 |

### 0.5 SQL dùng chung

```sql
-- H1. Các lượt hôm nay của một thú, kèm lịch hẹn và Order (đổi tên thú)
SELECT v.code AS luot, v.status AS luot_tt, v.priority_class, a.code AS lich, a.status AS lich_tt,
       o.code AS order_code, o.source, o.status AS order_tt, o.total_amount
FROM visits v JOIN pets p ON p.id = v.pet_id
LEFT JOIN appointments a ON a.id = v.appointment_id
LEFT JOIN orders o ON o.visit_id = v.id
WHERE p.name = 'Rex' ORDER BY v.id;

-- H2. Mọi lịch hẹn của một thú
SELECT a.code, a.slot_date, a.slot_start, a.status, a.channel, a.reschedule_count, a.late_cancel,
       a.cancel_source, a.reminded_at IS NOT NULL AS da_nhac
FROM appointments a JOIN pets p ON p.id = a.pet_id WHERE p.name = 'Miu' ORDER BY a.id;

-- H3. Tồn kho theo lô (đổi danh sách SKU)
SELECT br.name, p.sku, l.lot_number, l.expiry_date, l.quantity
FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
JOIN products p ON p.id = i.product_id JOIN branches br ON br.id = i.branch_id
WHERE p.sku IN ('VC-DHPPI','VC-RAB-DOG','VAC-FEL4','TH-AMOX-250','CEPH-250','FS-LACTO-30','TA-RC-MINI-2KG','VS-SUATAM-500')
ORDER BY 1, 2, 4;

-- H4. Hàng đang giữ cho đơn online
SELECT o.code, p.sku, r.quantity, r.status FROM stock_reservations r
JOIN online_orders o ON o.id = r.online_order_id JOIN products p ON p.id = r.product_id ORDER BY r.id;

-- H5. Thông báo đã xếp hàng gửi cho một email (email + in-app)
SELECT n.template_code, n.channel, n.status, n.created_at FROM notification_outbox n
WHERE n.recipient_email = 'nguyen_minh_anh@gmail.com'
   OR n.recipient_account_id = (SELECT id FROM accounts WHERE email = 'nguyen_minh_anh@gmail.com')
ORDER BY n.id;

-- H6. Audit từ lúc bắt đầu kịch bản (thay {T0})
SELECT action, entity_type, entity_id, actor_email, reason, created_at
FROM audit_logs WHERE created_at >= TIMESTAMPTZ '{D} {T0}+07' ORDER BY id;
```

---

## P0. Chuẩn bị

**Mục đích:** DB sạch, và đổi một số [CFG] để chạy trọn kịch bản trong một ngày. Bản thân việc đổi [CFG] cũng là test luồng quản trị: mỗi lần đổi phải có audit.

### P0.1 Dựng stack và seed (xóa sạch DB cũ)

```bash
cp -n .env.example .env     # kiểm: MAIL_HOST=mailpit, PAYMENT_GATEWAY=FAKE
docker compose stop backend
docker compose rm -sf postgres
docker volume rm pet-care-new_postgres_data
docker compose up -d --build postgres redis mailpit backend frontend   # chờ petcare-api healthy
for f in 01-base 02-catalog-stock 03-articles; do
  docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction < BE/scripts/seed/$f.sql
done
docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 < BE/scripts/seed/03-ai-reco-enrichment.sql
```

- [ ] Có 2 chi nhánh ACTIVE: `SELECT name, status FROM branches;`
- [ ] Ghi `{D}` (ngày hôm nay) và `{T0}` (giờ hiện tại, ví dụ `07:30`).
- Nếu build `frontend` lỗi TS ở `FE/src/test/seed-dev.dry-run.test.ts`: chạy FE bằng `npm run dev` trong `FE/`, với `VITE_API_MOCK=false` và `VITE_API_URL=http://localhost:8080`.
- Muốn test AI ở P15 thì `.env` phải có `OPENAI_API_KEY` (mặc định `AI_PROVIDER=openai`, ADR-0176) hoặc `GEMINI_API_KEY`.

### P0.2 ADMIN đổi tham số

ADMIN `nguyen_quoc_bao@gmail.com`, màn **Tham số** (`/admin/system-configs`):

| Khóa | Mặc định | Đặt thành | Để làm gì |
|---|---|---|---|
| `appointment.min_lead_hours` | 24 | **0** | Khách tự đặt được khung giờ ngay hôm nay |
| `boarding.min_lead_days` | 1 | **0** | Khách tự đặt lưu trú nhận ngay hôm nay |
| `appointment.no_show_after_minutes` | 30 | **20** | NO_SHOW sau 20 phút thay vì 30 |
| `booking_restriction.violation_threshold` | 3 | **1** | 1 lần vi phạm đã bị hạn chế đặt online |
| `reminder.vaccine_days_before` | 7 | **30** | Mũi có ngày tái chủng D+21 được nhắc ngay trong ngày |
| `reminder.follow_up_days_before` | 3 | **14** | Ngày tái khám D+7 được nhắc ngay trong ngày |

- [ ] **P0.2a** Đặt `appointment.no_show_after_minutes` = **15** → **bị từ chối**. Lý do: phải lớn hơn hẳn `visit.late_priority_minutes` (15), ràng buộc chéo trong `ConfigConstraints`. Sau đó đặt **20** → được.
- [ ] **P0.2b** Đặt `appointment.min_lead_hours` = `-1` → bị từ chối (min 0).
- [ ] **P0.2c** Kiểm audit: H6 có 6 dòng `SYSTEM_CONFIG_UPDATED`. Lần bị từ chối không ghi audit.
- Hai ngưỡng nhắc (`reminder.*`) và ngưỡng NO_SHOW được đọc lúc job chạy, nên áp dụng ngay (ADR-0057). Không cần khởi động lại BE.

### P0.3 SUPER_MANAGER chuẩn bị danh mục

SUPER_MANAGER `tran_thi_thu_ha@gmail.com`:

- [ ] **P0.3a** Màn **Sản phẩm & dịch vụ** (`/admin/catalog`) → tạo dịch vụ **"Nội trú theo ngày"**: nhóm Khám/Tiêm, loại **INPATIENT**, giá **300 000**, không ghi "giá từ".
  - Bật dịch vụ này ở **Cầu Giấy** (trang chi nhánh, tab dịch vụ).
- [ ] **P0.3b** Cùng màn, tab **Phí** (`FeesTab`) → phí vận chuyển cơ bản **30 000**, ngưỡng miễn phí **1 000 000**.
  - [ ] Audit có `SHIPPING_FEE_CONFIG_UPDATED`.

### P0.4 Quản lý CG thử quota (BR-LH-03)

Quản lý CG `le_van_hung@gmail.com`, **Chi nhánh** (`/admin/branches/<id CG>`), tab quota. Quota mặc định của seed: Khám/Tiêm 4, Thẩm mỹ 2.

- [ ] **P0.4a** Đặt quota riêng **0** cho khung **D 18:30**, nhóm Khám/Tiêm.
- [ ] **P0.4b** Đặt quota riêng cho khung **D 18:15** (không đúng bước 30 phút) → bị từ chối BR-LH-02.
- [ ] **P0.4c** Khách bất kỳ vào `/booking`, chọn CG, Khám tổng quát, ngày D → khung 18:30 hiện **Hết chỗ**.
- [ ] **P0.4d** Xóa quota riêng của khung 18:30 → khung quay về quota mặc định (4), hiện còn chỗ.

---

## P1. Định danh (tạo khách mới, liên kết hồ sơ, khóa và mở lại)

### P1.1–P1.4 Khách mới đăng ký

- [ ] **P1.1** Mở `/auth/register` (cửa sổ khách mới).
  - Đăng ký: email `e2e.khach.{MMDD}@gmail.com`, họ tên `Khách E2E`, SĐT `0909000111`, mật khẩu `Petcare123`, tích cả hai ô xác nhận.
  - **Ghi `{KH_MOI}`** = email này.
- [ ] **P1.2** OTP gửi tới Mailpit → nhập ở `/auth/verify-otp` → đăng nhập được.
  - [ ] Bấm **Gửi lại** ngay lập tức → bị từ chối, báo chờ N giây (BR-TK-07, cách nhau 60 s).
  - SQL: `SELECT status FROM accounts WHERE email = '{KH_MOI}';` → `ACTIVE`.
- [ ] **P1.3** `/pets` → thêm thú **Bin**: chó, đực, Poodle lai, sinh `2025-06-01`.
  - **Ghi `{BIN}`**: `SELECT id FROM pets WHERE name = 'Bin';`
- [ ] **P1.4** `/account` → sổ địa chỉ → thêm một địa chỉ ở Hà Nội và đặt mặc định. Địa chỉ này dùng ở P12.

### P1.5–P1.6 Khách tại quầy liên kết tài khoản (BR-TK-19)

- [ ] **P1.5** Cửa sổ khác: đăng ký bằng `vo_thi_bich@gmail.com`. Email này đã có hồ sơ khách tại quầy (Võ Thị Bích, thú Tom). Mật khẩu `Petcare123`, xác thực OTP.
- [ ] **P1.6** Đăng nhập → được hỏi có liên kết hồ sơ tại phòng khám không → **đồng ý** → nhập OTP liên kết → `/pets` hiện **Tom**.
  - [ ] Audit có `CUSTOMER_PROFILE_LINKED`.
  - SQL: `SELECT account_id IS NOT NULL, link_decision_pending FROM customers WHERE full_name = 'Võ Thị Bích';` → `true | false`.

### P1.7–P1.9 Khóa tạm do sai mật khẩu, rồi đặt lại mật khẩu

- [ ] **P1.7** Đăng nhập `le_thi_hoa@gmail.com` sai mật khẩu **5 lần** → lần thứ 5 bị khóa tạm 15 phút (BR-TK-09).
  - [ ] Mailpit có email cảnh báo gửi cho Hoa.
  - [ ] Audit có `ACCOUNT_TEMPORARILY_LOCKED`.
- [ ] **P1.8** `/auth/forgot` với email của Hoa → OTP → đặt mật khẩu mới `Petcare456`.
  - [ ] Đăng nhập được ngay, không cần chờ hết 15 phút, vì đặt lại mật khẩu thì gỡ khóa tạm (BR-TK-13).
- [ ] **P1.9** Đăng nhập Hoa bằng mật khẩu cũ `Petcare123` → bị từ chối.

**Đầu ra P1:** `{KH_MOI}`, `{BIN}`, địa chỉ của `{KH_MOI}`; Bích có tài khoản; Hoa dùng mật khẩu `Petcare456`.

---

## P2. Nhân sự: tạo bác sĩ mới

- [ ] **P2.1** Quản lý CG `le_van_hung` → **Người dùng** (`/admin/users`) → tạo nhân viên:
  - vai trò **VET**, chi nhánh CG (chỉ chọn được CG);
  - họ tên `BS E2E`, email `e2e.vet.{MMDD}@gmail.com`, SĐT `0909000222`.
  - **Ghi `{VET_MOI}`** = email này.
  - [ ] Khi tạo, không chọn được vai trò BRANCH_MANAGER và không chọn được chi nhánh HBT (BR-QT-01).
  - [ ] Audit có `STAFF_CREATED`.
- [ ] **P2.2** Mailpit có email mật khẩu tạm gửi cho `{VET_MOI}`.
  - Đăng nhập bằng mật khẩu tạm → bị **bắt đổi mật khẩu** trước khi làm việc (BR-TK-17). Gọi API khác lúc này thì nhận 400 `BR-TK-17`.
  - Đổi sang `Petcare123` → vào được **Phòng khám** (`/staff/doctor`).
- [ ] **P2.3** **Giữ cửa sổ `{VET_MOI}` mở** đến hết P17.

**Đầu ra P2:** `{VET_MOI}`, đang đăng nhập.

---

## P3. Mở quầy: ca thu ngân và các lịch hẹn để dành

### P3.1–P3.2 Mở ca

- [ ] **P3.1** Lễ tân CG `pham_thi_mai` → **Quầy lễ tân** → **Mở ca thường**.
  - **Ghi `{CA_1}`**: `SELECT id, status, business_date FROM cashier_shifts ORDER BY id DESC LIMIT 1;` → `OPEN`.
  - [ ] Bấm mở ca lần nữa → bị từ chối, vì mỗi lễ tân tối đa 1 ca `OPEN`.
- [ ] **P3.2** Lễ tân CG thứ hai `vu_ngoc_anh` **không** mở ca. Người này dùng ở P4.7 để thử thu tiền khi không có ca.

### P3.3 Hoa đặt lịch cho Miu, đổi giờ, hủy

Đầu vào: Hoa đăng nhập bằng `Petcare456` (từ P1.8).

- [ ] **P3.3a** Hoa đặt lịch ở `/booking`: Miu, CG, **Khám tổng quát**, ngày **D+2**, khung 09:00.
- [ ] **P3.3b** Đổi giờ **3 lần** (09:30 → 10:00 → 10:30) → đều được.
  - Lần thứ 4 → bị từ chối, vì tối đa 3 lần (BR-LH-06).
  - H2 (Miu): `reschedule_count = 3`, mã lịch không đổi.
- [ ] **P3.3c** Hoa hủy lịch → `CANCELLED`, `late_cancel = false`, vì còn hơn 12 giờ tới giờ hẹn.
- [ ] **P3.3d** Hoa đặt Miu khung **D 15:00** (cùng ngày) rồi hủy ngay → `CANCELLED`, **`late_cancel = true`**, vì còn dưới 12 giờ.
  - Ngưỡng vi phạm đang là 1 (P0.2), nên Hoa **bị hạn chế đặt online**.
  - [ ] Hoa thử đặt lịch → bị từ chối BR-LH-09, kèm giờ và ngày hết hạn chế.
  - SQL: `SELECT starts_at, ends_at, violation_count FROM booking_restrictions br JOIN customers c ON c.id = br.customer_id WHERE c.full_name = 'Lê Thị Hoa';`
  - Hạn chế này **để nguyên tới P18**. P8 sẽ gỡ hạn chế của một khách khác.

### P3.4 Khách mới đặt lịch để test NO_SHOW (dùng ở P8)

- [ ] `{KH_MOI}` đặt ở `/booking`: Bin, CG, Khám tổng quát, ngày D, **khung sắp tới gần nhất** (ví dụ 08:30).
  - Vì `min_lead_hours = 0` nên khách đặt được ngay trong ngày.
  - **Ghi `{S_NS}`** = khung giờ đó.
  - **Không check-in lịch này.**

### P3.5 Trần Gia Huy đặt grooming cho Bông (dùng ở P14.1)

- [ ] `tran_gia_huy` đặt ở `/booking`: Bông, CG, **Tắm vệ sinh**, ngày **D+3**, khung 10:00 → `BOOKED`.

---

## P4. Tiêm phòng: Rex, Mochi, Mực (CG)

### P4.1–P4.5 Rex (khách tự đặt online)

- [ ] **P4.1** `pham_quoc_viet` đặt ở `/booking`: Rex, CG, **Tiêm phòng**, ngày D, khung sắp tới gần nhất.
  - **Ghi `{LH_REX}`**. Kênh `ONLINE`.
  - [ ] Đặt thêm lịch **Khám tổng quát** cho Rex cùng ngày D → bị từ chối BR-LH-05 (cùng nhóm Khám/Tiêm trong một ngày).
- [ ] **P4.2** Lễ tân `pham_thi_mai` → **Quầy lễ tân** → tab **Đón tiếp** → **Tiếp nhận** Rex.
  - Tab này chỉ hiện lịch từ 30 phút trước giờ hẹn.
  - Gán **Đặng Minh Khôi** (`dang_minh_khoi`).
  - H1 (Rex): lượt `WAITING`, lịch `CHECKED_IN`, Order `VISIT` `OPEN` **50 000**.
- [ ] **P4.3** VET `dang_minh_khoi` → **Gọi lượt** → ghi bệnh án.
  - Phần khám: `Chủ cho biết đã tiêm 7 bệnh mũi 1 ở nơi khác`.
  - Tiêm **7 bệnh (chó)**, chọn **mũi 2** (không theo gợi ý; BR-KB-04 cho VET chọn), sản phẩm **Vaccine 7 bệnh chó**, lô DHP2611.
  - Tiêm **Dại (chó)**, mũi 1, sản phẩm **Vaccine Dại chó** (`VC-RAB-DOG`, lô VC2709).
  - [ ] Order có 3 dòng: Tiêm phòng 50 000, vaccine 7 bệnh 250 000, vaccine Dại 120 000 → **420 000**.
  - [ ] H3: tồn **trừ ngay** khi ghi mũi tiêm: DHP2611 30→**29**, VC2709 (VC-RAB-DOG ở CG) 30→**29**.
- [ ] **P4.4** VET bấm **Hoàn tất** → lượt `COMPLETED`, lịch `COMPLETED`, Order `PENDING`, bệnh án khóa.
  - [ ] Sửa bệnh án sau khi khóa → 409. Thêm **bản bổ sung** → được (audit `MEDICAL_RECORD_ADDENDUM_ADDED`).
- [ ] **P4.5** **Chưa thu tiền Rex.** Order này sẽ thu gộp với Na ở P6.4.
  - SQL: `SELECT vt.name, v.dose_number, v.next_due_date FROM vaccinations v JOIN vaccine_types vt ON vt.id = v.vaccine_type_id JOIN pets p ON p.id = v.pet_id WHERE p.name = 'Rex';`
  - Mong đợi: cả hai mũi có ngày tái chủng **D+365**. Rex giờ đủ điều kiện lưu trú (dùng ở P10).

### P4.6 Mochi (walk-in, khách Nguyễn Minh Anh)

- [ ] Lễ tân tiếp nhận **walk-in** Mochi, dịch vụ **Tiêm phòng**, gán `dang_minh_khoi`.
- [ ] VET gọi lượt → tiêm **4 bệnh (mèo)** mũi 1, sản phẩm **Vaccine 4 bệnh mèo Felocell 4** (`VAC-FEL4`).
  - Order **270 000** (50 000 + 220 000). Ngày tái chủng **D+21**.
- [ ] Hoàn tất. **Chưa thu.** Sẽ thu gộp với Lu ở P5.7.

### P4.7 Mực (lễ tân đặt hộ; khách Lương Văn Đức không có email)

- [ ] Lễ tân **Lịch hẹn** (`/admin/appointments`) → **Đặt lịch hộ** → SĐT `0905111008` → Mực, Tiêm phòng, khung sắp tới gần nhất. Kênh `COUNTER`.
- [ ] Check-in → gán `bui_thi_hang` (VET CG thứ hai) → VET này gọi lượt và tiêm **7 bệnh mũi 1** (`VC-DHPPI`).
  - Order **300 000**. Ngày tái chủng **D+21**. DHP2611 29→**28**.
- [ ] Hoàn tất.
- [ ] Lễ tân `vu_ngoc_anh` (chưa mở ca) thử thu Order của Mực → bị từ chối BR-TG-01.
- [ ] Lễ tân `pham_thi_mai` thu **300 000 tiền mặt** → Order `PAID`. Phiếu thu nằm trong `{CA_1}`.
  - [ ] Vaccine không bị trừ lần hai: `SELECT movement_type, quantity_delta FROM stock_movements ORDER BY id DESC LIMIT 3;` không có dòng `SALE` nào cho VC-DHPPI.

---

## P5. Khám, kê đơn, hẹn tái khám: Lu (walk-in, CG)

- [ ] **P5.1** Lễ tân tiếp nhận walk-in **Lu**, dịch vụ **Khám tổng quát**, gán `dang_minh_khoi`. Order `OPEN` **150 000**.
- [ ] **P5.2** VET gọi lượt. Bấm **Hoàn tất** khi chưa có chẩn đoán → bị từ chối BR-KB-02.
- [ ] **P5.3** Ghi bệnh án:
  - Khám: `Nôn 2 lần, bụng chướng nhẹ`; chẩn đoán: `Viêm dạ dày ruột cấp`; hướng điều trị: `Kháng sinh 5 ngày`.
  - **Ngày tái khám = D+7**.
- [ ] **P5.4** Kê **Amoxicillin 250mg × 10** → Order thêm dòng 50 000 → tổng **200 000**.
  - Kho **chưa** bị trừ: H3 vẫn là AMX2612 200.
- [ ] **P5.5** Kê **Cefalexin 250mg × 200**. Tồn CG chỉ có 120.
  - Không chọn cách xử lý → bị từ chối BR-KB-03, báo tồn khả dụng 120.
  - Chọn **mua ngoài** → dòng đơn có `is_external_purchase = true`, Order **không** thêm dòng.
- [ ] **P5.6** Hoàn tất → Order `PENDING`, bệnh án khóa, có `follow_up_date = D+7`.
- [ ] **P5.7** **Thu gộp Lu + Mochi** (cùng khách, cùng chi nhánh, BR-TG-03).
  - Tổng **470 000**, phương thức **chuyển khoản**.
  - **Ghi `{PT_MINHANH}`** (mã phiếu thu).
  - [ ] H3: AMX2612 200→**190**. CEPH2712 vẫn 120.
- [ ] **P5.8** `nguyen_minh_anh` → `/review` → gửi góp ý: chủ đề *Dịch vụ tại chi nhánh*, chi nhánh CG, 5 sao, nội dung ≥ 10 ký tự.
  - [ ] Quản lý CG thấy góp ý ở **Góp ý của khách** (`/admin/feedbacks`); quản lý HBT `hoang_duc_minh` **không** thấy (BR-DG-03).

---

## P6. Grooming Na, rồi thu gộp Rex + Na

- [ ] **P6.1** Lễ tân tiếp nhận walk-in **Na**, dịch vụ **Tắm vệ sinh**.
  - Gán cho VET → bị từ chối BR-TN-05 (sai chức vụ). Gán **CARETAKER** `ngo_van_tai` → được.
- [ ] **P6.2** `ngo_van_tai` → **Thẩm mỹ** (`/staff/grooming`) → kéo thẻ qua các cột tới hoàn tất.
  - Kéo ngược về cột trước → bị từ chối.
  - CARETAKER mở `/staff/doctor` → 403.
- [ ] **P6.3** Hoàn tất không cần chẩn đoán → Order `PENDING`. **Ghi `{T_NA}`** = tổng Order (dự kiến 150 000).
- [ ] **P6.4** Lễ tân thu gộp **Rex ({LH_REX}) + Na**: tổng = 420 000 + `{T_NA}` (dự kiến **570 000**), **tiền mặt**.
  - **Ghi `{PT_VIET}`**.
  - [ ] H1 (Rex): lượt `COMPLETED`, lịch `COMPLETED`, Order `PAID`.

---

## P7. Khách bỏ về: Tom (đầu vào: Bích đã liên kết ở P1.6)

- [ ] **P7.1** `vo_thi_bich` đặt ở `/booking`: Tom, CG, Khám tổng quát, khung sắp tới gần nhất, kênh `ONLINE`.
  - Đặt được, chứng tỏ tài khoản vừa liên kết dùng được.
- [ ] **P7.2** Lễ tân check-in Tom → `WAITING`, Order `OPEN` 150 000.
- [ ] **P7.3** Hủy lượt **trước khi** VET gọi (lý do `Khách bỏ về`):
  - lượt `CANCELLED`, lịch `CANCELLED` với `late_cancel = false`, Order `CANCELLED`;
  - Bích **không** bị hạn chế, dù ngưỡng vi phạm đang là 1.
- [ ] **P7.4** Thử hủy lượt Na hoặc Rex (đã `COMPLETED`) → bị từ chối.

---

## P8. NO_SHOW → hạn chế → gỡ hạn chế → khám Bin bằng bác sĩ mới

Đầu vào: `{KH_MOI}`, `{BIN}`, `{S_NS}` (P3.4); `{VET_MOI}` đang đăng nhập (P2).

- [ ] **P8.1** Chờ tới `{S_NS}` + 20 phút, cộng tối đa 5 phút để ST05 chạy. H2 (Bin): `NO_SHOW`.
  - [ ] Lễ tân thử check-in lịch này → bị từ chối.
- [ ] **P8.2** `{KH_MOI}` có hạn chế đặt online, do ST05 tạo cùng transaction với NO_SHOW:
  `SELECT starts_at, ends_at FROM booking_restrictions br JOIN customers c ON c.id = br.customer_id JOIN accounts a ON a.id = c.account_id WHERE a.email = '{KH_MOI}';`
  - [ ] `{KH_MOI}` thử đặt lịch → bị từ chối BR-LH-09, kèm giờ và ngày hết hạn chế (D+30).
- [ ] **P8.3** Lễ tân `pham_thi_mai` → **Lịch hẹn** → bảng hạn chế của khách (`CustomerRestrictionPanel`) → **Gỡ hạn chế**, lý do `Khách gọi điện xin lỗi`.
  - [ ] Audit `BOOKING_RESTRICTION_LIFTED`, có lý do.
- [ ] **P8.4** `{KH_MOI}` đặt lại Bin, Khám tổng quát, khung sắp tới gần nhất → được.
- [ ] **P8.5** Lễ tân check-in Bin.
  - Danh sách nhân viên để gán có **BS E2E** (`{VET_MOI}`). Gán người này.
- [ ] **P8.6** `{VET_MOI}` gọi lượt → khai **dị ứng: CHICKEN** cho Bin ở phần dị ứng của bệnh án (`MedicalRecordEditor`).
  - Ghi khám và chẩn đoán, kê **Amoxicillin × 4** → hoàn tất.
  - Order **170 000** (150 000 + 4 × 5 000).
  - SQL: `SELECT allergen, removed_at FROM pet_allergies WHERE pet_id = {BIN};` → `CHICKEN | null`.
- [ ] **P8.7** Lễ tân thu **170 000 tiền mặt**. H3: AMX2612 190→**186**.

---

## P9. Bán lẻ tại quầy và FEFO qua 2 lô (CG)

- [ ] **P9.1** Lễ tân → tab **Bán hàng** → khách **Hồ Văn Nam** (`0905111006`) → **Tạo Order bán lẻ**.
- [ ] **P9.2** Thêm dòng:
  - **Men vi sinh cho chó mèo (30 gói)** (`FS-LACTO-30`) × **8**;
  - **Royal Canin Mini Adult 2kg** × 1;
  - **Ổ nằm hình hang cho mèo** (`OM-HANG-MEO`) × 1 → có **cảnh báo** thiếu tồn (cả chuỗi không có hàng này), không bị chặn. Xóa dòng này;
  - **Amoxicillin** → không thêm được (thuốc kê đơn, BR-SP-01).
- [ ] **P9.3** Chốt → `PENDING`, tổng **1 580 000** (8 × 145 000 + 420 000) → thu **tiền mặt**.
  - [ ] H3 FS-LACTO-30 ở CG: lô **FS2701** (hết hạn 15/01/2027) 6→**0**, lô **FS2710** 20→**18**. Lô hết hạn trước được xuất trước.
  - [ ] TA-RC-MINI-2KG CG 20→**19**.
- [ ] **P9.4** Tạo Order bán lẻ thứ hai cho **Đào Thị Cúc** (`0905111007`): **Vòng cổ size S** × 1 (65 000) → chốt → **để đó**.
- [ ] **P9.5** Quản lý CG `le_van_hung` hủy Order vừa rồi:
  - không có lý do → bị từ chối;
  - có lý do `Khách không lấy` → `CANCELLED`, `cancel_type = UNPAID`, audit `ORDER_CANCELLED_UNPAID`;
  - H3: VONG-CO-S vẫn 30.

---

## P10. Lưu trú Rex, kèm nội trú đường (b)

Đầu vào: Rex có mũi 7 bệnh và Dại ghi ở P4 (bắt buộc khi lưu trú, BR-LT-05); P0.3a đã tạo dịch vụ nội trú.

- [ ] **P10.1** `pham_quoc_viet` → `/boarding-bookings/new`: Rex, CG, **Chuồng chó lớn**, nhận **D**, trả **D+1**.
  - Đặt được ngay vì `boarding.min_lead_days = 0`. Giá đêm 250 000 được chốt.
  - **Ghi `{LT_REX}`**.
  - [ ] Đặt Rex vào **Chuồng mèo** → bị từ chối (sai loài).
- [ ] **P10.2** Lễ tân → **Lưu trú** (`/admin/boarding`) → nhận thú `{LT_REX}`: cân nặng **30 kg**, chọn một chuồng `L0x` đang `AVAILABLE`.
  - Kết quả: `CHECKED_IN`, chuồng `OCCUPIED`.
  - Nhận thú được, chứng tỏ hai mũi tiêm ở P4 đã được tính.
- [ ] **P10.3** CARETAKER `ngo_van_tai` ghi **nhật ký chăm sóc**, đánh dấu **bất thường** (`Bỏ ăn, lừ đừ`).
  - [ ] Mailpit có email gửi cho `pham_quoc_viet`. Lễ tân CG có thông báo in-app (BR-LT-12).
- [ ] **P10.4** **Nội trú đường (b):** VET `dang_minh_khoi` → **Nội trú** (`/admin/inpatient`) → nhập viện từ đặt chỗ `{LT_REX}`, dịch vụ Nội trú theo ngày, **không chọn chuồng**.
  - [ ] Có lượt điều trị `IN_PROGRESS` mới, Order `VISIT` `OPEN` **không có dòng tự sinh**. Rex vẫn ở chuồng cũ.
  - [ ] Lễ tân bắt đầu trả thú `{LT_REX}` → **409** (BR-LT-17: còn ca `ADMITTED`).
- [ ] **P10.5** VET ra y lệnh `MONITORING`. CARETAKER thực hiện → `DONE`.
  - Xuất viện, kết cục `HOME`, kèm tóm tắt điều trị → ca `DISCHARGED`.
  - Order điều trị có **1 dòng** nội trú, số lượng **1** (nhập và xuất cùng ngày), **300 000**.
- [ ] **P10.6** VET hoàn tất lượt điều trị (không bắt buộc chẩn đoán) → Order `PENDING`.
- [ ] **P10.7** Lễ tân **bắt đầu trả thú** `{LT_REX}` → Order `BOARDING` `PENDING` **250 000** (1 đêm tối thiểu).
  - Giao thú trước khi thu tiền → bị từ chối (BR-LT-09).
- [ ] **P10.8** Thu gộp **Order điều trị + Order lưu trú** của Việt: **550 000 tiền mặt**.
  - Giao thú → đặt chỗ `CHECKED_OUT`, `end_reason = RETURNED`, chuồng `AVAILABLE`.

---

## P11. Nội trú đường (a): Vàng (khách Đào Thị Cúc, không email)

- [ ] **P11.1** Lễ tân thử tiếp nhận walk-in Vàng với dịch vụ **Nội trú theo ngày** → bị từ chối BR-LT-18.
  - Tiếp nhận với **Khám tổng quát** → gán `dang_minh_khoi` → VET gọi lượt.
- [ ] **P11.2** VET ghi chẩn đoán, kê **Cefalexin × 4** (48 000).
- [ ] **P11.3** VET nhập viện Vàng: dịch vụ Nội trú theo ngày, chọn một chuồng `AVAILABLE` bất kỳ (ví dụ `S01`) → `ADMITTED`, chuồng `OCCUPIED`.
  - Nhập viện lần nữa → **409**.
- [ ] **P11.4** VET ra y lệnh `MEDICATION` gắn với dòng đơn Cefalexin.
  - CARETAKER thực hiện y lệnh thuốc → bị từ chối.
  - VET thực hiện → `DONE`.
- [ ] **P11.5** CARETAKER ghi chỉ số theo dõi, đánh dấu **bất thường** → VET có thông báo in-app. Khách không có email nên không có email.
- [ ] **P11.6** VET hoàn tất lượt khi ca còn `ADMITTED` → **409**.
  - Xuất viện `HOME` → hoàn tất lượt → Order **498 000** (150 000 + 48 000 + 300 000).
- [ ] **P11.7** Lễ tân thu **498 000 tiền mặt**.
  - [ ] H3: CEPH2712 120→**116**. Mọi chuồng CG đều `AVAILABLE`: `SELECT code, status FROM kennels k JOIN branches b ON b.id = k.branch_id WHERE b.name LIKE '%Cầu Giấy' ORDER BY code;`

---

## P12. Đơn online xử lý ở Hai Bà Trưng

Đầu vào: `{KH_MOI}` có địa chỉ (P1.4); phí ship 30 000, ngưỡng miễn phí 1 000 000 (P0.3b).

### P12.1–P12.5 Đơn trả trước `{DO_1}`

- [ ] **P12.1** `{KH_MOI}` → `/shop`:
  - [ ] Amoxicillin **không hiện** (thuốc kê đơn).
  - Thêm **Royal Canin Mini Adult 2kg × 2** vào giỏ → `/checkout`: chi nhánh xử lý **Hai Bà Trưng**, địa chỉ của P1.4, thanh toán **online**.
  - [ ] Phí ship **30 000**, vì 840 000 dưới ngưỡng miễn phí.
- [ ] **P12.2** Đặt đơn → `PENDING_PAYMENT`. **Ghi `{DO_1}`**. Giỏ trống.
  - [ ] H4: `{DO_1}` giữ `TA-RC-MINI-2KG × 2`, trạng thái `HELD`. Lô ở HBT **chưa đổi** (vẫn 15).
- [ ] **P12.3** Bấm thanh toán → trang cổng giả lập `/payment/mock-gateway?code=…&amount=…`.
  - **Ghi `{GD_1}`** = `code`. `amount` = **870 000**.
- [ ] **P12.4** Gửi callback thành công bằng **script ở `e2e-huong-dan-test-tay.md` §7.1** (điền `CODE = {GD_1}`, `AMOUNT = 870000`).
  - **Không** bấm nút trên trang giả lập: trang đó gửi `POST` JSON, nhưng BE chỉ nhận `GET` có tham số `vnp_*`. Đây là lỗi đã biết, đã xác nhận lại trong code ngày 20/12.
  - [ ] Phản hồi `RspCode = 00`. `{DO_1}` → `PAID`.
  - [ ] H4 → `CONSUMED`. H3: HBT TA-RC-MINI-2KG 15→**13**.
  - [ ] Audit `ONLINE_ORDER_PAID`.
- [ ] **P12.5** Lễ tân HBT `nguyen_thi_huong` → **Đơn online** (`/admin/orders`):
  - bắt đầu xử lý → `PROCESSING`;
  - bàn giao vận chuyển thiếu mã vận đơn → bị từ chối; nhập đủ → `SHIPPED`;
  - đã giao → `DELIVERED`;
  - `{KH_MOI}` bấm **đã nhận hàng** ở `/orders` → `COMPLETED`.
  - [ ] Lễ tân CG `pham_thi_mai` **không** thấy `{DO_1}` (phạm vi chi nhánh).

### P12.6 Đơn hủy trước khi trả `{DO_3}`

- [ ] `{KH_MOI}` đặt đơn thứ hai, **FS-LACTO-30 × 1**, HBT, thanh toán online. **Ghi `{DO_3}`**. Hủy trước khi thanh toán:
  - `{DO_3}` → `CANCELLED`;
  - H4: `RELEASED`;
  - H3: HBT FS2710 vẫn **20**.

### P12.7–P12.8 Đơn COD `{DO_2}` (ADR-0174)

- [ ] **P12.7** `nguyen_minh_anh` đặt **Sữa tắm thú cưng 500ml × 1** (150 000), HBT, **COD**.
  - Đơn vào thẳng `PROCESSING`, không qua `PENDING_PAYMENT`. **Ghi `{DO_2}`**.
  - [ ] H4: `HELD`.
- [ ] **P12.8** Lễ tân HBT:
  - giao vận chuyển → `SHIPPED`: kho trừ lúc này, H3 HBT VS-SUATAM-500 10→**9**;
  - báo giao thất bại có lý do → `DELIVERY_FAILED` → giao lại → `SHIPPED`, kho **không** bị trừ lần hai;
  - đã giao → `DELIVERED`: đơn COD được ghi là đã thu tiền lúc này, `paid_at = delivered_at`, audit `ONLINE_ORDER_COD_PAID`;
  - khách xác nhận → `COMPLETED`.

---

## P13. Job nhắc: nhắc tiêm, nhắc tái khám, Care Task, nhắc lịch

Làm sau mốc phút :10 / :40 kế tiếp kể từ P4–P5 (ST04 chạy mỗi giờ, 07–20h).

- [ ] **P13.1** **Nhắc tiêm Mochi** (ngày tái chủng D+21 nằm trong cửa sổ 30 ngày): H5 (Minh Anh) có `VACCINE_REMINDER` (`EMAIL`) và `VACCINE_REMINDER_APP` (`IN_APP`). Mailpit có thư "Nhắc tiêm…".
  - SQL: `SELECT due_reminded_at FROM vaccinations v JOIN pets p ON p.id = v.pet_id WHERE p.name = 'Mochi';` → có giá trị.
- [ ] **P13.2** **Rex không bị nhắc**: ngày tái chủng D+365 nằm ngoài cửa sổ 30 ngày.
- [ ] **P13.3** **Mực sinh Care Task** (khách không có email):
  `SELECT task_type, status, due_date FROM care_tasks t JOIN pets p ON p.id = t.pet_id WHERE p.name = 'Mực';` → `VACCINE_DUE | OPEN`.
  - Lễ tân → **Việc gọi điện** (`/admin/care-tasks`) → ghi kết quả **đã liên lạc được** → `DONE`, `result = REACHED`.
- [ ] **P13.4** **Nhắc tái khám Lu** (ngày tái khám D+7, cửa sổ 14 ngày): H5 có `FOLLOW_UP_REMINDER` (email) và `FOLLOW_UP_REMINDER_APP` (in-app).
  - `/notifications` của Minh Anh có thông báo kèm link `/booking?petId=…`.
- [ ] **P13.5** Minh Anh bấm link → form đặt lịch đã điền sẵn Lu và CG → chọn **Tái khám**, ngày **D+1**, khung 09:00 → `BOOKED`.
- [ ] **P13.6** **ST03 nhắc lịch:** lịch vừa đặt còn dưới 24 giờ, nên trong ≤ 5 phút H2 (Lu) có `da_nhac = true`. Mailpit có thư nhắc lịch hẹn.

---

## P14. Hệ quả chéo: ngày nghỉ, chuyển chủ, thú mất

### P14.1 Ngày nghỉ hủy lịch hàng loạt (đầu vào: lịch của Bông ở P3.5)

- [ ] Quản lý CG → **Chi nhánh** → tab **Ngày nghỉ** → thêm ngày **D+3**.
  - Không chọn hủy hàng loạt → bị từ chối, kèm danh sách lịch còn `BOOKED` (có Bông).
  - Chọn **hủy hàng loạt** → lịch của Bông `CANCELLED`, `cancel_source = CLINIC`, `late_cancel = false`; Mailpit có thư gửi `tran_gia_huy`.
  - [ ] Huy vẫn đặt lịch online được (không bị tính vi phạm).

### P14.2 Chuyển chủ Na sang `{KH_MOI}` (đầu vào: Na có lượt grooming ở P6)

- [ ] `pham_quoc_viet` đặt cho Na: **Khám tổng quát**, CG, ngày **D+1** → `BOOKED`.
- [ ] Lễ tân → **Tra cứu khách & thú** (`/admin/customers`) → Na → **Chuyển chủ** sang khách `{KH_MOI}` (tìm theo SĐT `0909000111`).
  - [ ] Lịch D+1 của Na → `CANCELLED`, `late_cancel = false` (BR-KH-08). Audit `PET_OWNER_TRANSFERRED`.
  - [ ] `/pets` của `{KH_MOI}` có Na, kèm lịch sử lượt grooming.
  - [ ] Order grooming đã `PAID` **vẫn thuộc Phạm Quốc Việt**: `SELECT c.full_name FROM orders o JOIN customers c ON c.id = o.customer_id JOIN visits v ON v.id = o.visit_id JOIN pets p ON p.id = v.pet_id WHERE p.name = 'Na';`

### P14.3 Thú mất: Mochi (đầu vào: Mochi có mũi tiêm ở P4.6 và đã được nhắc ở P13.1)

- [ ] `nguyen_minh_anh` → `/boarding-bookings/new`: Mochi, CG, **Chuồng mèo**, nhận **D+5**, trả **D+6**.
  - Có **cảnh báo** thiếu mũi bắt buộc khi lưu trú (Mochi mới tiêm 4 bệnh mũi 1, chưa có mũi 2 và chưa có Dại), nhưng vẫn `BOOKED`.
- [ ] Minh Anh đánh dấu Mochi **đã mất**, ngày mất D, xác nhận 2 bước:
  - [ ] đặt chỗ lưu trú → `CANCELLED`, `late_cancel = false`;
  - [ ] đặt lịch hoặc đặt lưu trú mới cho Mochi → bị từ chối BR-KH-05;
  - [ ] lễ tân tiếp nhận walk-in Mochi → bị từ chối;
  - [ ] đánh dấu đã mất không hoàn tác được.

---

## P15. AI: gợi ý tôn trọng dị ứng, chat, rate limit

Đầu vào: Bin có dị ứng CHICKEN (P8.6); đã chạy seed `03-ai-reco-enrichment.sql`.

- [ ] **P15.1** `{KH_MOI}` → `/recommend` → chọn **Bin** → nhận gợi ý.
  - [ ] Không có sản phẩm nào chứa gà. Đối chiếu với danh sách SKU có gà:
    `SELECT p.sku, p.name FROM ai_item_profiles a JOIN products p ON p.id = a.product_id WHERE 'CHICKEN' = ANY(a.ingredient_tags);`
  - [ ] Chọn **Na** (vừa chuyển cho `{KH_MOI}` ở P14.2) → gợi ý **được có** các sản phẩm đó, vì Na không khai dị ứng.
- [ ] **P15.2** Chat AI (khung chat của khách): hỏi `Giá khám tổng quát ở Cầu Giấy?` → trả lời 150 000.
- [ ] **P15.3** Gửi 11 câu trong một phút → câu thứ 11 nhận **429**, kèm `Retry-After` (BR-AI-09).
- [ ] **P15.4** SUPER_MANAGER → **Trí tuệ nhân tạo** (`/admin/ai`) → dịch vụ "Nội trú theo ngày" (P0.3a) đã vào chỉ mục tri thức (ST22 chạy mỗi 5 phút).

---

## P16. Ca làm việc của bác sĩ mới (CG)

Đầu vào: `{VET_MOI}` (P2).

- [ ] **P16.1** Quản lý CG → **Nhân sự** (`/admin/workforce`) → tạo định nghĩa ca `Sáng E2E` 08:00–12:00 (audit `SHIFT_DEFINITION_CREATED`).
  - Phân ca cho **BS E2E** ngày **D+7** (audit `SHIFT_ASSIGNMENT_CREATED`).
  - [ ] Quản lý HBT **không** phân được ca cho BS E2E.
- [ ] **P16.2** `{VET_MOI}` → **Lịch làm việc** (`/admin/my-schedule`) → thấy ca D+7 → gửi **yêu cầu nghỉ**, lý do `Việc gia đình`.
- [ ] **P16.3** Quản lý duyệt → phân ca chuyển sang nghỉ (audit `SHIFT_REQUEST_APPROVED`, `SHIFT_ASSIGNMENT_ON_LEAVE`).
  - Thêm nhánh từ chối: gửi yêu cầu thứ hai cho một ca khác → quản lý từ chối có lý do (`SHIFT_REQUEST_REJECTED`).

---

## P17. Cuối ngày: chốt ca, đối soát, báo cáo, audit, khóa tài khoản

### P17.1–P17.3 Chốt ca và đối soát `{CA_1}`

Các phiếu thu trong `{CA_1}`:

| Phiếu | Bước | Phương thức | Số tiền |
|---|---|---|---|
| Mực | P4.7 | Tiền mặt | 300 000 |
| Lu + Mochi `{PT_MINHANH}` | P5.7 | Chuyển khoản | 470 000 |
| Rex + Na `{PT_VIET}` | P6.4 | Tiền mặt | 420 000 + `{T_NA}` |
| Bin | P8.7 | Tiền mặt | 170 000 |
| Bán lẻ Hồ Văn Nam | P9.3 | Tiền mặt | 1 580 000 |
| Rex điều trị + lưu trú | P10.8 | Tiền mặt | 550 000 |
| Vàng | P11.7 | Tiền mặt | 498 000 |

Với `{T_NA}` = 150 000: **tiền mặt 3 668 000**, chuyển khoản 470 000.

- [ ] **P17.1** Lễ tân `pham_thi_mai` chốt ca, nhập tiền mặt thực đếm = tổng tiền mặt **− 10 000** (cố ý thiếu).
  - [ ] `SELECT status, expected_cash, expected_transfer, counted_cash, difference FROM cashier_shifts WHERE id = {CA_1};`
    → `CLOSED | 3668000 | 470000 | 3658000 | null` (chênh lệch chỉ tính khi đối soát).
  - [ ] Thử thu thêm một Order sau khi đã chốt → bị từ chối BR-TG-01.
- [ ] **P17.2** Lễ tân `vu_ngoc_anh` thử chốt `{CA_1}` → **403** (không phải chủ ca).
- [ ] **P17.3** Quản lý CG → **Ca thu ngân** (`/admin/payments`) → đối soát `{CA_1}`, ghi chú `Thiếu 10k, đã nhắc`.
  - Kết quả: `RECONCILED`, `difference = -10000`, audit `CASHIER_SHIFT_RECONCILED`.

### P17.4 Báo cáo doanh thu (SUPER_MANAGER, `/admin/reports`, kỳ = ngày D)

| Chi nhánh | Nguồn | Mong đợi (`{T_NA}` = 150 000) | Thành phần |
|---|---|---|---|
| CG | Visit | **2 308 000** | Rex 420 + Na 150 + Mực 300 + Lu 200 + Mochi 270 + Bin 170 + Rex điều trị 300 + Vàng 498 (nghìn) |
| CG | Bán lẻ | **1 580 000** | P9.3 |
| CG | Lưu trú | **250 000** | P10.7 |
| CG | Thất thu (BR-BH-05) | **65 000** | Order của Cúc bị hủy ở P9.5, **không** tính vào doanh thu |
| HBT | Online | **990 000** | `{DO_1}` 840 000 + `{DO_2}` 150 000. **Không** gồm 60 000 phí ship (ADR-0164); `{DO_3}` đã hủy |

- [ ] Tổng CG = 4 138 000 = tiền mặt + chuyển khoản của `{CA_1}`, khớp P17.1.
- [ ] Báo cáo tồn kho có `RC-PERSIAN-2KG` dưới mức tối thiểu ở CG (2 < 5) và lô `RAB2612` sắp hết hạn ở HBT (05/01/2027). Đây là dữ liệu seed cố ý.
- [ ] Tỷ lệ NO_SHOW / hủy muộn của CG trong ngày D có tính lịch NO_SHOW của Bin (P8.1) và lịch hủy muộn của Miu (P3.3d).

### P17.5 Tồn kho cuối ngày (H3)

| Chi nhánh | SKU / lô | Đầu ngày | Cuối ngày | Do |
|---|---|---|---|---|
| CG | VC-DHPPI / DHP2611 | 30 | **28** | Rex, Mực |
| CG | VC-RAB-DOG / VC2709 | 30 | **29** | Rex |
| CG | VAC-FEL4 / VAC2709 | 15 | **14** | Mochi |
| CG | TH-AMOX-250 / AMX2612 | 200 | **186** | Lu 10, Bin 4 |
| CG | CEPH-250 / CEPH2712 | 120 | **116** | Vàng 4; 200 viên của Lu là mua ngoài |
| CG | FS-LACTO-30 / FS2701, FS2710 | 6, 20 | **0, 18** | Bán lẻ, FEFO |
| CG | TA-RC-MINI-2KG | 20 | **19** | Bán lẻ |
| HBT | TA-RC-MINI-2KG | 15 | **13** | `{DO_1}` |
| HBT | VS-SUATAM-500 | 10 | **9** | `{DO_2}` |
| HBT | FS-LACTO-30 / FS2710 | 20 | **20** | `{DO_3}` đã nhả hàng giữ |

- [ ] Mỗi thay đổi có đúng một dòng `stock_movements`:
  `SELECT movement_type, count(*), sum(quantity_delta) FROM stock_movements WHERE created_at >= TIMESTAMPTZ '{D} {T0}+07' GROUP BY 1;`
  Mong đợi: `VACCINATION` 4 dòng, tổng −4; `SALE` gồm các dòng bán lẻ, thuốc và đơn online.

### P17.6–P17.7 Audit và khóa tài khoản

- [ ] **P17.6** ADMIN → **Kiểm toán** (`/admin/audit`), hoặc H6: có đủ các action sau, mỗi action đúng người làm:
  `SYSTEM_CONFIG_UPDATED`, `SHIPPING_FEE_CONFIG_UPDATED`, `CUSTOMER_PROFILE_LINKED`, `ACCOUNT_TEMPORARILY_LOCKED`, `STAFF_CREATED`, `MEDICAL_RECORD_ADDENDUM_ADDED`, `BOOKING_RESTRICTION_LIFTED`, `ORDER_PAID` (một dòng cho mỗi Order, tổng 10: Mực, Lu, Mochi, Rex, Na, Bin, bán lẻ, Rex điều trị, Rex lưu trú, Vàng), `ORDER_CANCELLED_UNPAID`, `ONLINE_ORDER_PAID`, `ONLINE_ORDER_COD_PAID`, `PET_OWNER_TRANSFERRED`, `SHIFT_*`, `CASHIER_SHIFT_RECONCILED`.
  - [ ] Không snapshot nào chứa khóa có chữ `password`, `otp`, `token`.
- [ ] **P17.7** ADMIN → **Khóa tài khoản** (`/admin/accounts`) → khóa `{VET_MOI}`, có lý do.
  - [ ] Cửa sổ của `{VET_MOI}` (mở từ P2.3): thao tác tiếp theo nhận 401 và bị đưa về trang đăng nhập; đăng nhập lại bị từ chối.
  - [ ] Mở khóa → đăng nhập lại được (audit `ACCOUNT_LOCKED`, `ACCOUNT_UNLOCKED`).

---

## P18. Dọn dẹp

- [ ] ADMIN trả 6 tham số ở P0.2 về giá trị mặc định (24, 1, 30, 3, 7, 3).
- [ ] Lễ tân gỡ hạn chế đặt online của Lê Thị Hoa (P3.3d).
- [ ] Muốn chạy lại từ đầu thì dựng lại DB (P0.1). Seed từ chối chạy trên DB đã có dữ liệu.

---

## Ngoài phạm vi một ngày (dựa vào IT)

| Hành vi | Lý do không chạy trong ngày | IT chứng minh |
|---|---|---|
| ST18: quá hạn tái chủng, sinh Care Task `VACCINE_OVERDUE` | Cần ngày tái chủng đã qua 7 ngày | `VaccineOverdueJob` IT |
| ST15: lưu trú quá hạn `OVERDUE`, giữ chỗ thêm 2 đêm | Cần quá 12:00 của ngày trả | `BoardingStayFlowIT`, `BoardingBookingFsmIT` |
| ST13: tự chốt ca, báo Order còn `PENDING` lúc 23:50 | Theo giờ đóng cửa | `CashierShiftFsmIT` |
| ST10: đơn online quá hạn trả thì hủy và nhả hàng; ST11: giao dịch hết hạn | Hạn 24 giờ | `OnlineOrderPaymentExpiryIT`, `PaymentTransactionExpiryIT` |
| ST12: tự xác nhận đã nhận hàng sau 7 ngày | Cần 7 ngày | `OnlineOrderAutoConfirmIT` |
| VietQR (SePay webhook), Stripe | Cần tài khoản sandbox của bên ngoài | `docs/payment-gateway-setup.md` |
| Gán lại lượt đã gọi khi người phụ trách bị khóa (BR-TN-08) | Có thể thêm vào P17.7: khóa `{VET_MOI}` khi đang có lượt `IN_PROGRESS`, rồi quản lý gán lại | IT của visit (`VISIT_REASSIGNED`) |

---

## Bảng ghi lỗi

| Mã bước | Mô tả lỗi | Mong đợi | Thực tế | Ảnh chụp / log | Bước sau bị chặn |
|---|---|---|---|---|---|
| | | | | | |
