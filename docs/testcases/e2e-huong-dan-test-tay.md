# Hướng dẫn test tay các luồng E2E (FE ↔ BE thật, stack Docker)

Tài liệu này để **tự đọc rồi tự chạy**. Mỗi luồng gồm 3 phần: mục đích, các bước theo màn hình kèm kết quả mong đợi (dạng checklist `- [ ]`), và câu SQL để kiểm tra lại trong DB. Gặp lỗi thì ghi vào **Bảng ghi lỗi** ở cuối file.

Nguồn đối chiếu:
- `docs/03-state-machines.md` §3–8 và `docs/08-tang3-be2-spec.md` #14 (đơn online), `docs/09-tang3-be1-spec.md` §C (nội trú)
- `docs/testcases/T41-be.md` (luồng chính, bản IT)
- `BE/scripts/seed/README.md` (dữ liệu seed)

Test tự động đã có cho từng luồng (để so sánh khi kết quả lạ): `MainFlowE2EIT`, `MainFlowExamIT`, `NoShowFlowIT`, `RetailSaleFlowIT`, `BoardingStayFlowIT`, cùng các IT của `shop/`, `inpatient/`, `workforce/` và `ai/`.

---

## 0. Chuẩn bị (làm một lần)

### 0.1 Dựng stack và seed

Chạy trong **Git Bash** từ thư mục gốc repo. Các bước này **xóa sạch DB cũ**.

```bash
cp -n .env.example .env          # nếu chưa có .env
# Kiểm tra .env: MAIL_HOST=mailpit (email seed là giả), PAYMENT_GATEWAY=FAKE

docker compose stop backend
docker compose rm -sf postgres
docker volume rm pet-care-new_postgres_data
docker compose up -d --build postgres redis mailpit backend frontend   # chờ petcare-api healthy

docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction < BE/scripts/seed/01-base.sql
docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction < BE/scripts/seed/02-catalog-stock.sql
```

| Địa chỉ | Dùng cho |
|---|---|
| http://localhost:5173 | Giao diện. Trang khách ở `/`; nhân viên đăng nhập ở trang đăng nhập nhân viên rồi vào `/staff` |
| http://localhost:8025 | Mailpit: đọc email OTP, nhắc lịch, mật khẩu tạm |
| `docker exec -it petcare-postgres psql -U postgres -d petcare` | Chạy các câu SQL kiểm tra trong tài liệu này |

Nếu build `frontend` lỗi TS ở `FE/src/test/seed-dev.dry-run.test.ts`, đây là lỗi đã biết (CLAUDE.md). Có hai cách: chạy FE bằng `npm run dev` (trong `FE/`, đặt `VITE_API_MOCK=false`, `VITE_API_URL=http://localhost:8080`), hoặc báo FE-1.

### 0.2 Tài khoản (mật khẩu chung `Petcare123`)

| Vai trò | Cầu Giấy (CG) | Hai Bà Trưng (HBT) |
|---|---|---|
| ADMIN | `nguyen_quoc_bao@gmail.com` | |
| SUPER_MANAGER | `tran_thi_thu_ha@gmail.com` | |
| BRANCH_MANAGER | `le_van_hung@gmail.com` | `hoang_duc_minh@gmail.com` |
| RECEPTIONIST | `pham_thi_mai@gmail.com` | `nguyen_thi_huong@gmail.com` |
| VET | `dang_minh_khoi@gmail.com` | `phan_quang_huy@gmail.com` |
| CARETAKER | `ngo_van_tai@gmail.com` | `dinh_van_long@gmail.com` |
| CUSTOMER | `nguyen_minh_anh@gmail.com` (Lu – chó, Mochi – mèo), `pham_quoc_viet@gmail.com` (Rex, Na – chó), `tran_gia_huy@gmail.com` (Bông – chó < 12 tuần), `le_thi_hoa@gmail.com` (Miu – mèo) | |

Khách tại quầy (không có tài khoản): Võ Thị Bích (Tom – mèo), Hồ Văn Nam (Kiki – chó < 12 tuần), Đào Thị Cúc (không email: Vàng, Mướp), Lương Văn Đức (không email: Mực, Sữa – thỏ).

**Mẹo:** mở mỗi vai trò trong một cửa sổ riêng (Chrome profile khác hoặc cửa sổ ẩn danh), vì phiên đăng nhập lưu trong trình duyệt.

### 0.3 Dữ liệu seed cần nhớ

| Thứ | Giá trị |
|---|---|
| Dịch vụ | Khám tổng quát 150 000 · Tái khám 100 000 · Tiêm phòng 50 000 · Tắm vệ sinh từ 150 000 · Cắt tỉa lông từ 250 000 · Chuồng chó nhỏ 150 000/đêm (≤ 10 kg) · Chuồng chó lớn 250 000/đêm (≤ 40 kg) · Chuồng mèo 120 000/đêm (≤ 8 kg) |
| Tồn kho CG | Royal Canin 2kg ×20 · Amoxicillin 250mg ×200 (lô AMX2612, kê đơn) · **Vaccine 7 bệnh chó ×30** (DHP2611) |
| Tồn kho HBT | Royal Canin 2kg ×15 · **Vaccine Dại chó ×25** (RAB2612, hết hạn 20/12/2026) |
| Không có tồn ở chi nhánh nào | Vòng cổ da, Sữa tắm, NexGard → thêm dòng các sản phẩm này để thử cảnh báo / từ chối do thiếu hàng |
| Phác đồ chó | 7 bệnh mũi 1 (≥ 6 tuần) → 21 ngày → mũi 2 (≥ 9 tuần, **bắt buộc khi lưu trú**) · Dại mũi 1 (≥ 12 tuần, **bắt buộc khi lưu trú**) |
| Mèo | Có phác đồ nhưng **không có sản phẩm vaccine mèo** → không tiêm được và không nhận lưu trú được |
| Chưa có trong seed | Dịch vụ nội trú (`INPATIENT`), dữ liệu ca làm việc, lịch sử tiêm |

### 0.4 Các quy tắc thời gian ảnh hưởng tới việc test

| Quy tắc | Giá trị mặc định | Hệ quả khi test |
|---|---|---|
| Khách tự đặt lịch | trước ≥ 24 giờ, xa nhất 30 ngày | Lịch khách đặt **không check-in được trong ngày**. Để test trọn luồng trong một buổi, lễ tân đặt lịch thay khách |
| Check-in sớm nhất | 30 phút trước giờ hẹn | Chọn khung giờ gần với giờ hiện tại |
| NO_SHOW | 30 phút sau giờ hẹn, job ST05 chạy mỗi 5 phút | Phải chờ khoảng 35–40 phút |
| Khách tự đặt lưu trú | trước ≥ 1 ngày | Lễ tân đặt thay để nhận ngay trong ngày |
| Giờ mở cửa | T2–T7 hai ca, CN chỉ buổi sáng | Ngoài giờ thì không tiếp nhận được (trừ cấp cứu ở CG) |
| Nhắc tái chủng / tái khám (ST04) | 7 ngày trước hạn | **Không test tay được trong ngày.** Dựa vào IT (§11) |

---

## 1. Luồng chính: đặt lịch → tiếp nhận → tiêm → thu tiền (CG)

**Mục đích:** check-in tạo lượt khám và Order; ghi mũi tiêm thì trừ kho ngay; hoàn tất thì khóa bệnh án; thu tiền thì trừ kho hàng, và vaccine không bị trừ lần hai.

**Người tham gia:** lễ tân CG `pham_thi_mai@gmail.com` (cửa sổ 1), VET CG `dang_minh_khoi@gmail.com` (cửa sổ 2). Khách **Phạm Quốc Việt** (SĐT `0905111004`), thú **Rex**. Mật khẩu đều là `Petcare123`.

**Trước khi bắt đầu:** ghi lại giờ hiện tại. Lễ tân chỉ đặt được khung giờ **chưa bắt đầu**, còn nút tiếp nhận chỉ hiện **từ 30 phút trước giờ hẹn**. Ví dụ bây giờ là 09:10 thì chọn khung 09:30.

### 1A. Lễ tân đặt lịch hộ khách (cửa sổ 1)

1. Mở http://localhost:5173, vào trang đăng nhập nhân viên, đăng nhập `pham_thi_mai@gmail.com`. Hệ thống đưa vào **Quầy lễ tân** (`/staff/reception`).
2. Ở menu trái chọn **Lịch hẹn**. Trang **Quản lý lịch hẹn** (`/admin/appointments`) mở ra.
3. Bấm nút **+ Đặt lịch hộ** ở góc phải. Hộp thoại **Đặt lịch hộ khách** mở ra.
4. Ô **SĐT 10 số hoặc họ tên**: gõ `0905111004`. Danh sách kết quả hiện **Phạm Quốc Việt**, dòng phụ ghi "Thú cưng: Rex, Na".
5. Bấm **Chọn** ở dòng Phạm Quốc Việt.
6. Ở nhóm **Thú cưng**, bấm nút **Rex**.
7. Ô **Dịch vụ**: chọn **Tiêm phòng**.
8. **Ngày hẹn**: để hôm nay. Ở **Giờ hẹn**, bấm khung giờ chưa bắt đầu gần nhất. Không chọn khung có nhãn "Hết chỗ".
9. **Ghi chú**: để trống. Bấm **Đặt lịch**.

- [ ] Góc màn hình hiện thông báo "Đã đặt lịch LH-… — Rex, <giờ>".
- [ ] Bảng lịch hẹn của hôm nay có dòng Rex: trạng thái **Đã đặt** (`BOOKED`), kênh **Tại quầy**.
- [ ] Bấm **Chi tiết** ở dòng đó: "Số lần đổi giờ" là `0/3`.

Kiểm thêm (không bắt buộc):
- [ ] Đăng nhập khách `pham_quoc_viet@gmail.com` ở cửa sổ 3, vào `/appointments`: thấy lịch này.
- [ ] Vẫn tài khoản khách, vào `/booking`, chọn Rex, dịch vụ Tiêm phòng, ngày **hôm nay** → không có khung nào chọn được, hoặc bị báo lỗi: khách phải đặt trước ít nhất 24 giờ.

### 1B. Lễ tân tiếp nhận và gán bác sĩ (cửa sổ 1)

1. Ở menu trái, bấm lại vào **Quầy lễ tân**.
2. Panel **Đón tiếp và hàng chờ** có 3 tab: **Đón tiếp**, **Hàng chờ**, **Chờ thu**. Chọn tab **Đón tiếp**.
   - Nếu tab ghi "Chưa có lịch hẹn sắp đến" thì chưa tới 30 phút trước giờ hẹn. Chờ rồi tải lại trang.
3. Ở dòng **Rex** (giờ hẹn, tên Phạm Quốc Việt, dịch vụ Tiêm phòng), bấm **Tiếp nhận**.
4. Hộp thoại **Tiếp nhận lịch hẹn** hiện giờ hẹn, thú, chủ, dịch vụ và giờ đến. Để trống ô **Cấp cứu**, bấm **Tiếp nhận**.
   - [ ] Có thông báo "Đã tiếp nhận Rex, mã TN-…".
5. Chọn tab **Hàng chờ**.
   - [ ] Có dòng Rex với trạng thái chờ và nhãn **Chưa gán**.
6. Ở dòng Rex, mở menu thao tác và chọn **Gán người**. Hộp thoại **Gán người phụ trách** mở ra.
7. Ô **Chọn nhân viên**: chọn **Đặng Minh Khôi**. Bấm **Gán**.
   - [ ] Có thông báo "Đã gán … cho Đặng Minh Khôi". Nếu thông báo ghi "đang ngoại tuyến" thì là do VET chưa đăng nhập. Đây chỉ là cảnh báo, không phải lỗi.
8. Mở lại trang **Lịch hẹn**.
   - [ ] Lịch của Rex đã chuyển sang **Đã tiếp nhận** (`CHECKED_IN`).

### 1C. Bác sĩ gọi lượt và tiêm (cửa sổ 2)

1. Đăng nhập `dang_minh_khoi@gmail.com`. Hệ thống đưa vào **Phòng khám** (`/staff/doctor`).
2. Panel **Hàng chờ khám** có dòng Rex. Bấm **Gọi lượt**.
   - [ ] Trạng thái của dòng đổi thành **Đang khám**. Panel **Lượt đang chọn** mở thông tin của Rex.
3. Ở mục **Tiêm chủng**:
   1. Ô **Loại vaccine**: chọn **7 bệnh (chó)**.
      - [ ] Không có dòng "Mũi gần nhất tại hệ thống", vì Rex chưa từng tiêm tại hệ thống.
   2. Ô **Mũi theo phác đồ**: chọn **Mũi 1 (cách 21 ngày, từ 6 tuần tuổi), gợi ý**.
   3. Ô **Sản phẩm vaccine**: chọn **Vaccine 7 bệnh chó**, ghi kèm tồn khả dụng 30.
   4. Bấm **Ghi mũi tiêm**.
   - [ ] Có thông báo "Đã ghi mũi 1 7 bệnh (chó) cho Rex".
   - [ ] Danh sách mũi trong lượt có dòng "Mũi 1 · 7 bệnh (chó), lô DHP2611 … Tiêm <hôm nay>, tái chủng <hôm nay + 21 ngày>".
   - [ ] Mục **Chỉ định trong lượt** có 2 dòng: **Lúc tiếp nhận**, Tiêm phòng 50 000; **Mũi tiêm**, Vaccine 7 bệnh chó 250 000.
4. (Phụ, thử xóa mũi) Ghi thêm một mũi giống bước 3, rồi bấm **Xóa** ở mũi vừa ghi.
   - [ ] Mũi đó biến mất, mục Chỉ định chỉ còn 2 dòng như trên. Tồn lô DHP2611 quay về 29 (kiểm bằng SQL ở cuối mục).
5. Ở phần bệnh án, ô **Khám lâm sàng**: gõ `Thân nhiệt 38,5°C, khỏe, đủ điều kiện tiêm`. Bấm **Lưu** (hoặc Ctrl S).
   - [ ] Trạng thái bệnh án ghi "Đã lưu lúc …".

### 1D. Bác sĩ hoàn tất lượt (cửa sổ 2)

1. Bấm **Hoàn tất, chuyển thu ngân**.
   - [ ] Có thông báo "Đã chuyển Rex sang quầy thu ngân".
   - [ ] Rex chuyển xuống danh sách **Đã khám hôm nay**.
2. Bấm vào Rex trong **Đã khám hôm nay**.
   - [ ] Bệnh án ghi "Đã hoàn tất lúc … Bệnh án đã khóa, chỉ thêm được bản bổ sung". Các ô không sửa được.
3. Ở cửa sổ 1, mở trang **Lịch hẹn**.
   - [ ] Lịch của Rex là **Hoàn tất** (`COMPLETED`).

### 1E. Lễ tân bán thêm hàng và thu tiền (cửa sổ 1)

Giao diện **không** cho thêm hàng vào Order của lượt khám. Hàng mua thêm được bán bằng một Order bán lẻ riêng, sau đó thu gộp với Order của lượt trong một phiếu thu.

1. **Mở ca:** ở đầu Quầy lễ tân, nếu thấy "Chưa mở ca thu ngân" thì bấm **Mở ca thường**.
   - [ ] Có thông báo "Đã mở ca thu ngân". Đầu trang hiện "Ca mở lúc … · 0 phiếu thu".
2. **Tạo Order bán lẻ:** chọn tab **Bán hàng** ở đầu Quầy lễ tân (trên máy tính, nằm cạnh **Hàng chờ**).
   1. Ở ô **SĐT, họ tên hoặc email của khách**, gõ `0905111004`, rồi bấm vào **Phạm Quốc Việt**.
   2. Bấm **Tạo Order bán lẻ**.
   3. Ở ô **Tìm sản phẩm, Enter để thêm**, gõ `Royal`. Đặt **Số lượng thêm** là `2`, rồi bấm sản phẩm **Royal Canin Mini Adult 2kg** hoặc nhấn Enter.
   4. (Phụ) Thêm **Vòng cổ da size M** × 1.
      - [ ] Dòng đó có cảnh báo "Tồn khả dụng còn … chỉ cảnh báo, quầy thu sẽ kiểm lại". Xóa dòng này trước khi chốt.
   5. Bấm **Chốt Order**.
   - [ ] Có thông báo "Đã chốt Order … Order chờ thu tiền tại quầy thu ngân".
3. **Thu tiền:** chọn tab **Hàng chờ**, rồi tab **Chờ thu**.
   - [ ] Có 2 đơn của Phạm Quốc Việt: Order của lượt (300 000) và Order bán lẻ (840 000).
4. Bấm **Thu tiền** ở đơn thứ nhất, rồi **Thu gộp** ở đơn thứ hai. Cả hai sẽ nằm trong **Phiếu thu**.
   - [ ] **Tổng thu** = **1 140 000**.
5. Ở **Phương thức thanh toán**, chọn tiền mặt. Ô **Khách đưa**: gõ `1200000`.
   - [ ] Màn hình hiện "Thối 60 000".
6. Bấm **Thu 1 140 000 ₫**.
   - [ ] Hộp thoại phiếu thu hiện **Mã phiếu thu**, **Thu ngân**, 2 Order đã thu, **Tổng thu**, **Khách đưa**, **Tiền thối**.
   - [ ] Tab **Chờ thu** không còn 2 đơn này. Đầu trang ghi "1 phiếu thu".

Kiểm thêm (không bắt buộc):
- [ ] Đăng nhập lễ tân CG thứ hai `vu_ngoc_anh@gmail.com` (chưa mở ca), rồi thử thu một đơn → bị từ chối vì chưa mở ca.

### 1F. Kiểm tra trong DB

```sql
-- Lịch, lượt, Order của Rex
SELECT a.code, a.status AS lich, v.code, v.status AS luot, o.code, o.status AS order_status, o.total_amount
FROM appointments a JOIN visits v ON v.appointment_id = a.id JOIN orders o ON o.visit_id = v.id
JOIN pets p ON p.id = a.pet_id WHERE p.name = 'Rex' ORDER BY a.id DESC LIMIT 1;
-- Mong đợi: COMPLETED · COMPLETED · PAID · 300000

-- Tồn kho theo lô
SELECT br.name, p.sku, l.lot_number, l.expiry_date, l.quantity
FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
JOIN products p ON p.id = i.product_id JOIN branches br ON br.id = i.branch_id
WHERE p.sku IN ('VC-DHPPI','TA-RC-MINI-2KG') ORDER BY 1, 2;
-- Mong đợi ở Cầu Giấy: VC-DHPPI 29, TA-RC-MINI-2KG 18

-- Sổ kho mới nhất
SELECT movement_type, quantity_delta, balance_after, source_type, created_at
FROM stock_movements ORDER BY id DESC LIMIT 5;
-- Mong đợi: 1 dòng SALE -2 (Royal Canin) và 1 dòng VACCINATION -1. Nếu đã thử xóa mũi thì có thêm cặp trừ / hoàn.
-- Không có dòng SALE nào cho vaccine.
```
Câu SQL tồn kho dùng lại được cho mọi luồng có trừ kho: chỉ cần đổi danh sách SKU.

---

## 2. Khám → kê đơn → hoàn tất → thu tiền (CG)

**Đầu vào:** thú **Lu** (khách Nguyễn Minh Anh), dịch vụ **Khám tổng quát**, walk-in (lễ tân tiếp nhận không cần lịch hẹn).

- [ ] Lễ tân tiếp nhận walk-in Lu, dịch vụ Khám tổng quát → `WAITING`, Order `OPEN` có dòng 150 000.
- [ ] Gán VET → VET gọi lượt → `IN_PROGRESS`.
- [ ] VET hoàn tất khi **chưa có chẩn đoán** → bị từ chối (BR-KB-02).
- [ ] VET ghi bệnh án đủ phần khám, **chẩn đoán**, hướng điều trị, **ngày tái khám** = hôm nay + 14.
- [ ] Kê **Amoxicillin 250mg × 10** → Order thêm dòng thuốc 10 × 5 000. Kho chưa bị trừ.
- [ ] Kê **NexGard × 1** (không có tồn) mà không chọn cách xử lý → bị từ chối (BR-KB-03).
- [ ] Kê lại NexGard và chọn **mua ngoài** → dòng đơn ghi là mua ngoài, Order **không** thêm dòng.
- [ ] Hoàn tất → `COMPLETED`, Order `PENDING`, bệnh án khóa.
- [ ] Lễ tân thu tiền **200 000** → `PAID`; Amoxicillin lô AMX2612 còn **190**.
- [ ] Thử bán lẻ Amoxicillin (thuốc kê đơn) ở **Order tại quầy** → không cho thêm (BR-SP-01).

---

## 3. Thẩm mỹ (grooming) (CG)

**Đầu vào:** CARETAKER `ngo_van_tai`, thú **Na**, dịch vụ **Tắm vệ sinh**.

- [ ] Lễ tân tiếp nhận walk-in Na, dịch vụ Tắm vệ sinh, gán cho `ngo_van_tai`.
- [ ] Gán cho **VET** thay vì CARETAKER → bị từ chối (sai chức vụ, BR-TN-05).
- [ ] CARETAKER → **Thẩm mỹ** (`/staff/grooming`) → kéo thẻ sang cột tiếp theo đến khi hoàn tất. Kéo **ngược lại** cột trước → bị từ chối.
- [ ] Hoàn tất không cần chẩn đoán → Order `PENDING` → lễ tân thu tiền.
- [ ] CARETAKER mở `/staff/doctor` → nhận 403, trang có đường quay về Thẩm mỹ.

---

## 4. Hủy lượt, hủy lịch, NO_SHOW

### 4A. Hủy lượt khách bỏ về (Visit#6)
- [ ] Lễ tân đặt lịch cho **Tom** rồi check-in → `WAITING`.
- [ ] Hủy lượt **trước khi** VET gọi → lượt `CANCELLED`, lịch hẹn `CANCELLED` (không tính hủy muộn), Order `CANCELLED`.
- [ ] Hủy một lượt đã `IN_PROGRESS` → bị từ chối.

### 4B. Khách hủy lịch / đổi khung giờ
- [ ] Khách `nguyen_minh_anh` đặt lịch cho **Mochi** ngày kia ở `/booking` → `BOOKED`.
- [ ] Đổi khung giờ 3 lần → được. Lần thứ 4 → bị từ chối (tối đa 3 lần [CFG]).
- [ ] Khách hủy → `CANCELLED`. Lịch còn ≥ 12 giờ nên không tính hủy muộn.

### 4C. NO_SHOW (ST05)
- [ ] Lễ tân đặt lịch cho **Mực** ở khung giờ gần nhất, **không** check-in.
- [ ] Chờ quá giờ hẹn 30 phút, cộng tối đa 5 phút để job chạy → lịch thành `NO_SHOW`.
- [ ] Check-in lịch đó sau khi đã `NO_SHOW` → bị từ chối.

### 4D. Ngày nghỉ hủy lịch hàng loạt
- [ ] Khách đặt một lịch ngày kia ở CG.
- [ ] Quản lý CG `le_van_hung` → **Chi nhánh** → thêm ngày nghỉ trùng ngày đó → lịch thành `CANCELLED` (không tính hủy muộn); khách nhận email trong Mailpit.

---

## 5. Bán lẻ tại quầy (CG)

- [ ] Lễ tân → **Order tại quầy** (`/admin/pos`) → tạo đơn cho khách Võ Thị Bích → `OPEN`.
- [ ] Thêm Royal Canin × 3, rồi thêm Sữa tắm (không có tồn) → có cảnh báo.
- [ ] Xóa dòng Sữa tắm → chốt đơn → `PENDING`.
- [ ] Mở ca (nếu chưa mở) → thu 1 260 000 → `PAID`; kho trừ đúng 3.
- [ ] Tạo đơn thứ hai, chốt rồi để đó. Quản lý CG hủy đơn có **lý do** → `CANCELLED`. Hủy khi không có lý do → bị từ chối.
- [ ] Đóng ca: quản lý xem ca ở **Ca thu ngân** (`/admin/payments`); tổng thu trong ca khớp các phiếu đã thu.

---

## 6. Lưu trú (HBT)

**Điều kiện nhận lưu trú (BR-LT-05):** chó phải có mũi **7 bệnh** và mũi **Dại** ghi **tại hệ thống**, chưa quá hạn tái chủng. Seed không có lịch sử tiêm, nên phải tiêm trước. Vaccine 7 bệnh chỉ có ở CG, vaccine Dại chỉ có ở HBT; thú dùng chung cho cả chuỗi nên tiêm ở hai nơi vẫn được tính.

**Đầu vào:** thú **Rex** (Golden, nên dùng **Chuồng chó lớn**). Nếu đã làm luồng 1 thì Rex đã có mũi 7 bệnh.

### 6A. Từ chối khi thiếu tiêm
- [ ] Lễ tân HBT `nguyen_thi_huong` → **Lưu trú** (`/admin/boarding`) → đặt chỗ cho **Na** (chưa tiêm), Chuồng chó nhỏ, nhận hôm nay, trả ngày mai → `BOOKED`, có **cảnh báo** thiếu tiêm nhưng không bị chặn.
- [ ] Nhận thú Na → **bị từ chối** vì thiếu mũi bắt buộc. Hủy đặt chỗ này.

### 6B. Luồng đầy đủ
- [ ] Chưa làm luồng 1 thì tiêm 7 bệnh cho Rex ở CG theo §1B–1D.
- [ ] Ở HBT: tiếp nhận walk-in Rex, dịch vụ Tiêm phòng → VET HBT `phan_quang_huy` tiêm **Dại** (lô RAB2612) → hoàn tất.
- [ ] Đặt chỗ Rex, **Chuồng chó lớn**, nhận hôm nay, trả ngày mai → `BOOKED`; giá đêm 250 000 được chốt vào đặt chỗ.
- [ ] Đặt chỗ Rex vào **Chuồng mèo** → bị từ chối (sai loài).
- [ ] Nhận thú: nhập cân nặng, chọn chuồng `AVAILABLE` đúng loại → đặt chỗ `CHECKED_IN`, chuồng `OCCUPIED`.
- [ ] CARETAKER HBT ghi **nhật ký chăm sóc**, có một mục đánh dấu **bất thường** → khách nhận email (Mailpit), lễ tân nhận thông báo.
- [ ] Gia hạn ngày trả thêm 1 đêm → được, nếu còn chỗ.
- [ ] Bắt đầu trả thú → Order `BOARDING` `PENDING`, số đêm tối thiểu là 1.
- [ ] Giao thú **trước khi** thu tiền → bị từ chối (BR-LT-09).
- [ ] Thu tiền → `PAID` → giao thú → đặt chỗ `CHECKED_OUT`, chuồng `AVAILABLE`.

### 6C. Phụ
- [ ] Đặt chỗ rồi hủy khi còn < 24 giờ tới ngày nhận → `CANCELLED` có cờ hủy muộn.
- [ ] Đặt chỗ, không nhận thú trong ngày → sau giờ đóng cửa job đổi thành `NO_SHOW` (kiểm vào sáng hôm sau).
- [ ] Mèo (Mochi, Miu, Tom) → nhận lưu trú luôn bị từ chối vì seed không có vaccine mèo. Đây là đúng nghiệp vụ, không phải lỗi.

---

## 7. Mua hàng online + thanh toán (tầng 3)

**Cổng thanh toán:** `.env` đặt `PAYMENT_GATEWAY=FAKE` thì BE không gọi VNPay, mà trả về địa chỉ trang giả lập `/payment/mock-gateway?code=…&amount=…`.

**Có thể lỗi:** khi đọc mã (chưa chạy thử), tôi thấy trang giả lập của FE (`PaymentGatewayMockPage.tsx`) gửi `POST` JSON tới `/api/public/payment-gateway/callback`, còn BE chỉ nhận `GET` với tham số `vnp_*` (`PaymentGatewayCallbackController`). Nếu bấm "thanh toán thành công" trên trang giả lập mà báo lỗi, hãy ghi vào Bảng ghi lỗi (việc của FE-1) rồi gửi callback bằng tay theo §7.1.

### 7A. Đặt hàng và thanh toán
- [ ] Khách `nguyen_minh_anh` → `/shop` → Amoxicillin (thuốc kê đơn) **không hiện** trong cửa hàng.
- [ ] Thêm Royal Canin × 2 vào giỏ → `/cart` → `/checkout`: chọn địa chỉ, xem phí ship → đặt hàng.
- [ ] Đơn ở trạng thái `PENDING_PAYMENT`, có hạn thanh toán; giỏ đã trống.
- [ ] Kho của chi nhánh xử lý: Royal Canin có 2 đơn vị **đang giữ** (khả dụng giảm 2, số lượng lô chưa đổi).
- [ ] Bấm thanh toán → chuyển sang trang giả lập. **Ghi lại `code` và `amount` trên thanh địa chỉ.**
- [ ] Hoàn tất thanh toán (bằng trang giả lập, hoặc §7.1) → đơn `PAID`; kho trừ thật 2 đơn vị (FEFO).
- [ ] `/orders` của khách hiện đơn `PAID`.

### 7B. Xử lý giao hàng (lễ tân của chi nhánh xử lý → **Đơn online**, `/admin/orders`)
- [ ] Bắt đầu xử lý → `PROCESSING`.
- [ ] Bàn giao vận chuyển, **thiếu** mã vận đơn → bị từ chối. Nhập đủ đơn vị vận chuyển và mã → `SHIPPED`, khách nhận thông báo.
- [ ] Báo giao thất bại có lý do → `DELIVERY_FAILED` → giao lại → `SHIPPED`.
- [ ] Đã giao → `DELIVERED`.
- [ ] Khách bấm **đã nhận hàng** → `COMPLETED`.

### 7C. Hủy và hết hạn
- [ ] Đặt đơn thứ hai, **chưa** thanh toán → khách hủy → `CANCELLED`; khả dụng của Royal Canin trở lại như trước.
- [ ] Đặt đơn thứ ba, để quá hạn thanh toán → job ST10 (mỗi 15 phút) chuyển `CANCELLED`, nhả giữ hàng.
- [ ] Khách tìm cách hủy đơn **đã `PAID`** → không có nút hoặc bị từ chối (ADR-0156).

### 7.1 Gửi callback thành công bằng tay (cổng FAKE)

Chạy với `code`, `amount` ghi ở 7A. `MERCHANT` và `SECRET` là giá trị `PAYMENT_MERCHANT_CODE` / `PAYMENT_SECRET` trong `.env`; để trống thì BE dùng `FAKEMERCHANT` / `fake-gateway-secret-local-only` (`FakeGatewayClient`).

```bash
python - <<'EOF'
import hmac, hashlib, urllib.parse, datetime
CODE, AMOUNT = "GD-...", 840000          # <-- sửa theo URL trang giả lập
MERCHANT, SECRET = "FAKEMERCHANT", "fake-gateway-secret-local-only"
p = {"vnp_TmnCode": MERCHANT, "vnp_Amount": str(AMOUNT * 100), "vnp_TxnRef": CODE,
     "vnp_TransactionNo": "TEST0001", "vnp_ResponseCode": "00", "vnp_TransactionStatus": "00",
     "vnp_PayDate": datetime.datetime.now().strftime("%Y%m%d%H%M%S")}
q = "&".join(f"{urllib.parse.quote_plus(k)}={urllib.parse.quote_plus(v)}" for k, v in sorted(p.items()))
sig = hmac.new(SECRET.encode(), q.encode(), hashlib.sha512).hexdigest()
print(f"http://localhost:5173/api/public/payment-gateway/callback?{q}&vnp_SecureHash={sig}")
EOF
# Mở URL in ra bằng trình duyệt, hoặc: curl "<URL>"
```
Phản hồi đúng là `RspCode` `00`. Ý nghĩa các mã khác: `97` sai chữ ký (kiểm lại MERCHANT / SECRET), `04` sai số tiền, `01` không tìm thấy giao dịch, `02` đã xử lý rồi.

---

## 8. Nội trú (tầng 3, CG)

**Chuẩn bị:** SUPER_MANAGER `tran_thi_thu_ha` → **Sản phẩm & dịch vụ** → tạo dịch vụ nhóm Khám/Tiêm, loại **INPATIENT** (ví dụ "Nội trú theo ngày", 300 000) và bật ở CG.

### 8A. Nhập viện từ lượt khám (đường a)
- [ ] Tiếp nhận walk-in **Vàng**, dịch vụ Khám tổng quát → VET gọi lượt.
- [ ] Lễ tân tiếp nhận walk-in với dịch vụ INPATIENT → bị từ chối (BR-LT-18). Đặt lịch với dịch vụ INPATIENT → bị từ chối.
- [ ] VET → **Nội trú** (`/admin/inpatient`) → nhập viện Vàng: chọn dịch vụ nội trú, chọn **chuồng `AVAILABLE` bất kỳ** → ca `ADMITTED`, chuồng `OCCUPIED`.
- [ ] Nhập viện Vàng lần nữa → 409.
- [ ] Ra y lệnh `MONITORING` và y lệnh `MEDICATION` gắn dòng đơn thuốc Amoxicillin (kê trước ở lượt khám).
- [ ] CARETAKER thực hiện y lệnh `MONITORING` kèm ghi chú → `DONE`. CARETAKER thực hiện y lệnh thuốc → bị từ chối.
- [ ] CARETAKER ghi chỉ số theo dõi có cờ **bất thường** → VET nhận IN_APP. Khách Đào Thị Cúc không có email, nên không có email.
- [ ] VET hoàn tất lượt khi ca còn `ADMITTED` → 409.
- [ ] VET xuất viện khi còn y lệnh `ORDERED` → bị từ chối (BR-LT-14). Hủy y lệnh còn lại (có lý do) → xuất viện kết cục `HOME` kèm tóm tắt → `DISCHARGED`; Order có **một** dòng nội trú với số lượng = số ngày tính cả hai đầu (nhập rồi xuất cùng ngày thì là 1); chuồng `AVAILABLE`.
- [ ] Hoàn tất lượt (cần chẩn đoán) → thu tiền.

### 8B. Nhập viện từ lưu trú (đường b)
- [ ] Rex đang lưu trú `CHECKED_IN` (§6B, ở HBT; nếu vậy thì tạo dịch vụ nội trú và bật cho HBT).
- [ ] Nhập viện từ đặt chỗ, **không** chọn chuồng → hệ thống tạo lượt điều trị `IN_PROGRESS`; Rex vẫn ở chuồng cũ.
- [ ] Lễ tân bắt đầu trả thú / giao thú khi còn ca `ADMITTED` → 409 (BR-LT-17).
- [ ] Xuất viện → hoàn tất lượt điều trị (không cần chẩn đoán) → thu tiền → rồi mới trả thú lưu trú.

---

## 9. Ca làm việc (tầng 3, CG)

Seed không có dữ liệu ca.

- [ ] Quản lý CG → **Nhân sự** (`/admin/workforce`) → tạo định nghĩa ca (ví dụ "Sáng" 08:00–12:00).
- [ ] Nhân viên (VET / CARETAKER / lễ tân) → **Lịch làm việc** (`/admin/my-schedule`) → đăng ký ca tuần tới.
- [ ] Quản lý phân ca → nhân viên thấy ca của mình.
- [ ] Nhân viên gửi yêu cầu nghỉ / đổi ca → quản lý duyệt → ca của nhân viên thay đổi tương ứng. Thử thêm nhánh từ chối có lý do.
- [ ] Quản lý hủy một phân ca có lý do.

---

## 10. Định danh, tài khoản và AI

### 10A. Đăng ký và liên kết hồ sơ
- [ ] `/auth/register` với email mới → mã OTP gửi tới Mailpit → xác thực → đăng nhập được.
- [ ] Đăng ký bằng email **`vo_thi_bich@gmail.com`** (khách tại quầy đã có hồ sơ) → khi đăng nhập được hỏi có liên kết hồ sơ không → đồng ý → `/pets` hiện **Tom**.
- [ ] Quên mật khẩu (`/auth/forgot`) → OTP trong Mailpit → đặt lại mật khẩu → đăng nhập bằng mật khẩu mới.
- [ ] Đăng nhập sai nhiều lần → bị khóa tạm theo ngưỡng [CFG].

### 10B. Quản trị
- [ ] ADMIN → **Người dùng**: tạo nhân viên mới → mật khẩu tạm gửi qua email → nhân viên đăng nhập bị **bắt đổi mật khẩu** trước khi làm việc.
- [ ] ADMIN → **Khóa tài khoản**: khóa một nhân viên → phiên của người đó bị đá ra. Mở khóa → đăng nhập lại được.
- [ ] ADMIN → **Kiểm toán**: thấy các thao tác đã làm (thu tiền `ORDER_PAID`, khóa tài khoản…).

### 10C. AI (cần `GEMINI_API_KEY` trong `.env`)
- [ ] SUPER_MANAGER → **Trí tuệ nhân tạo** (`/admin/ai`) → tài liệu tri thức được index (job ST22 chạy mỗi 5 phút).
- [ ] Khách → khung chat AI → hỏi về dịch vụ hoặc giá → câu trả lời khớp dữ liệu seed.
- [ ] Gửi hơn 10 câu trong một phút → nhận 429 (rate limit).
- [ ] `/recommend` → nhận gợi ý sản phẩm.
- [ ] Không có key → chat báo lỗi gọn gàng, BE không sập.

### 10D. Báo cáo
- [ ] Quản lý CG / SUPER_MANAGER → **Báo cáo** → doanh thu hôm nay khớp tổng các khoản đã thu ở §1, 2, 3, 5, 6. Doanh thu online không gồm phí ship (ADR-0164).

---

## 11. Phần không test tay được trong ngày → dựa vào IT

| Hành vi | Lý do | IT chứng minh |
|---|---|---|
| Nhắc tái chủng / tái khám (ST04) | Cửa sổ 7 ngày trước hạn | `MainFlowE2EIT` (bước 14–16), `MainFlowExamIT` (13–15), `VaccineReminderIT` |
| Quá hạn tái chủng, Care Task gọi điện (ST18) | Cần quá hạn thật | `VaccineOverdueJob` IT |
| Lưu trú quá hạn `OVERDUE` (ST15) | Quá 12:00 ngày trả | `BoardingStayFlowIT`, `BoardingBookingFsmIT` |
| Tự xác nhận đơn online (ST12) | Cần quá hạn tính bằng ngày | `OnlineOrderAutoConfirmIT` |
| Tự đóng ca thu ngân (ST13) | Theo giờ | `CashierShiftFsmIT` |

Muốn xem tận mắt thì có thể sửa ngày trực tiếp trong DB (ví dụ lùi `next_due_date` của mũi tiêm về hôm nay + 7) rồi chờ job chạy. Làm vậy là bỏ qua nghiệp vụ, nên chỉ dùng để quan sát.

---

## Bảng ghi lỗi

| # | Luồng / bước | Vai trò | Thao tác | Mong đợi | Thực tế (mã lỗi, ảnh, `traceId`) | Ai sửa (BE-1 / BE-2 / FE-1) |
|---|---|---|---|---|---|---|
| 1 | 7A | Khách | Thanh toán trên trang giả lập | Đơn `PAID` | *(điền nếu lỗi: có thể do FE POST, BE GET)* | FE-1 |
| | | | | | | |

`traceId` có trong mọi phản hồi lỗi của BE. Kèm theo khi báo lỗi để tìm trong log: `docker logs petcare-api | grep <traceId>`.
