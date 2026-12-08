# Seed dev, giai đoạn 1

Đổ dữ liệu demo tiếng Việt vào **DB trống** của BE thật, **qua chính HTTP API của BE** (BE tự áp mọi business rule, nên script
vừa là công cụ seed vừa là bài thử hợp đồng API). Chỉ chạy được trên DB trống: bước đầu kiểm dấu vết seed, thấy là dừng ngay,
không upsert, không chạy lại từng phần.

Giai đoạn 1 gồm: tài khoản nhân viên, danh mục, chi nhánh, kho, khách tại quầy và thú cưng. **Không** có lịch hẹn, đơn hàng,
lượt khám, ca làm, bài viết, lưu trú. Những thứ đó do **giai đoạn 2** dựng sau khi giai đoạn 1 xong: xem `README-phase2.md`
(`cli-phase2.ts`, cũng một lệnh, cũng đi qua API của BE và từ chối chạy lần hai).

## Cách chạy

Làm lần lượt, từ thư mục gốc repo trừ khi ghi khác. Thời điểm thực hiện: tháng 10/2026.

1. **Hạ tầng** (Docker Desktop đang chạy). Cần file `.env` ở thư mục gốc, vì `docker-compose.yml` bắt buộc có `JWT_SECRET`:

   ```
   copy .env.example .env            # Windows (cmd) — Git Bash / macOS / Linux: cp .env.example .env
   docker compose up -d postgres redis mailpit
   ```

2. **Chạy BE** (cổng 8081; Spring **không** đọc `.env`, nên truyền biến trực tiếp). **Dùng DB riêng, đừng dùng DB `petcare` đang có dữ liệu.**
   Seed từ chối chạy trên DB đã có dữ liệu, và `docker compose down -v` xóa sạch dữ liệu của bạn. Cách an toàn (đã chạy thật 24/10):

   ```
   docker run -d --name petcare-seed-pg -p 5433:5432 -e POSTGRES_PASSWORD=123456 -e POSTGRES_DB=petcare_seed postgres:17
   cd BE
   DB_PORT=5433 DB_NAME=petcare_seed DB_PASSWORD=123456 SERVER_PORT=8081 MAIL_HOST=localhost MAIL_PORT=1025 \
     mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-Duser.timezone=Asia/Ho_Chi_Minh"
   ```

   (PowerShell: đặt từng biến bằng `$env:DB_PORT=5433` ... rồi chạy `mvn`.) Ba bẫy trên máy Windows:
   - **Cổng 5432 có thể có hai Postgres** (container Docker và dịch vụ Postgres cài sẵn trên Windows); BE nối `localhost:5432` sẽ vào nhầm
     cái Windows. Kiểm: `netstat -ano | findstr :5432`. Vì vậy README dùng cổng 5433 cho DB tạm.
   - **Múi giờ JVM `Asia/Saigon`** bị Postgres 17 từ chối (`invalid value for parameter "TimeZone"`) nên phải có `-Duser.timezone=Asia/Ho_Chi_Minh`.
   - **`MAIL_HOST=localhost`**, không phải `mailpit` như trong `.env` (BE chạy ngoài Docker).

   Nếu nhánh có dấu xung đột merge trong file test của BE thì thêm `-Dmaven.test.skip=true` (`spring-boot:run` rẽ sang
   `test-compile`; `-DskipTests` không đủ). Đợi tới khi log báo ứng dụng đã khởi động: Flyway đã tạo bảng và nạp 52 tham số
   [CFG] cùng các mẫu thông báo (trong đó có `STAFF_TEMP_PASSWORD`). Nếu volume DB còn schema của bản trước reset thì BE không lên:
   `docker compose down -v` rồi làm lại từ bước 1.

3. **Tạo ADMIN** (một lần, sau khi BE đã chạy lần đầu). ADMIN không có endpoint tạo và không được seed sẵn:

   ```
   docker cp FE/scripts/seed-dev/create-admin.sql petcare-seed-pg:/tmp/create-admin.sql
   docker exec petcare-seed-pg psql -U postgres -d petcare_seed -v ON_ERROR_STOP=1 -f /tmp/create-admin.sql
   ```

   Trong Git Bash đặt `export MSYS_NO_PATHCONV=1` trước hai lệnh này, nếu không `/tmp/...` bị đổi thành đường dẫn Windows.
   Nếu đổi `DB_USERNAME` / `DB_NAME` thì đổi theo trong lệnh. `create-admin.sql` ghi rõ lý do từng dòng; chạy lại không lỗi.

4. **Chạy seed**:

   ```
   cd FE
   npx vite-node scripts/seed-dev/cli.ts
   ```

   Biến môi trường (đều có mặc định cho cách chạy ở trên):

   | Biến | Mặc định | Ghi chú |
   |---|---|---|
   | `SEED_API_URL` | `http://localhost:8081` | BE chạy bằng Docker (`docker compose up backend`) thì là `http://localhost:8080` |
   | `SEED_ADMIN_EMAIL` | `admin@petcare.local` | tài khoản do `create-admin.sql` tạo |
   | `SEED_ADMIN_PASSWORD` | `Petcare@2026` | |
   | `SEED_MAILPIT_URL` | `http://localhost:8025` | seed đọc mật khẩu tạm của nhân viên từ đây |

   Mỗi bước in ra một dòng `[n] ...`. Lỗi thì in bước, HTTP status, `errorCode` và message của BE rồi thoát mã khác 0 (không in
   stack trace). Cuối cùng in bảng tài khoản đã tạo. Thời gian chạy ước vài chục giây, phần lớn là chờ worker gửi thư.

## Seed làm gì, theo thứ tự

Thứ tự bị ràng buộc bởi BR-QT-01 (ai tạo ai) và branch-v1 mục D: **giờ mở cửa, bật dịch vụ, quota chỉ BRANCH_MANAGER của chi
nhánh được ghi, còn kích hoạt chi nhánh (BR-CN-01) đòi đã có BRANCH_MANAGER và giờ mở cửa**. Vì vậy SUPER_MANAGER không tự làm
chi nhánh đủ điều kiện kích hoạt được; chi nhánh phải có BRANCH_MANAGER (gán vào chi nhánh `DRAFT` được, BR-QT-03) trước.

| # | Ai | Việc | API |
|---|---|---|---|
| 1 | ADMIN | đăng nhập, kiểm không còn `mustChangePassword` | `POST /api/auth/login` |
| 2 | ADMIN | kiểm DB trống: không có SUPER_MANAGER seed, không có chi nhánh seed | `GET /api/staff?q=`, `GET /api/branches` |
| 3 | ADMIN | tạo SUPER_MANAGER | `POST /api/staff` |
| 4 | SUPER_MANAGER | lấy mật khẩu tạm từ Mailpit, đăng nhập (phải còn `mustChangePassword`), thử một API khác phải bị BR-TK-17 chặn, đổi mật khẩu, đăng nhập lại | `POST /api/auth/login`, `GET /api/product-categories`, `POST /api/me/password` |
| 5 | SUPER_MANAGER | 4 danh mục sản phẩm, 5 loại vaccine | `POST /api/product-categories`, `POST /api/vaccine-types` |
| 6 | SUPER_MANAGER | 8 sản phẩm: 3 hàng hóa, 2 thuốc (1 kê đơn), 3 vaccine gắn loại vaccine | `POST /api/products` |
| 7 | SUPER_MANAGER | 7 dịch vụ (khám, tiêm, 2 thẩm mỹ, 3 loại chuồng), 1 dòng phác đồ | `POST /api/services`, `POST /api/vaccination-protocols` |
| 8 | SUPER_MANAGER | chi nhánh `PetCare Tây Hồ` (DRAFT, nhận cấp cứu ngoài giờ) | `POST /api/branches` |
| 9 | SUPER_MANAGER | tạo BRANCH_MANAGER cho chi nhánh | `POST /api/staff` |
| 10 | BRANCH_MANAGER | lấy mật khẩu tạm, đăng nhập lần đầu, đổi mật khẩu | như bước 4 |
| 11 | BRANCH_MANAGER | giờ mở cửa từ hôm nay (T2–T7: 08:00–12:00 và 13:30–19:00; Chủ nhật: 08:00–12:00), bật cả 7 dịch vụ, quota mặc định MEDICAL 3 / GROOMING 2 | `PUT /api/branches/{id}/opening-hours`, `PUT .../services/{serviceId}`, `PUT .../quota-defaults/{group}` |
| 12 | SUPER_MANAGER | kích hoạt chi nhánh | `POST /api/branches/{id}/activate` |
| 13 | SUPER_MANAGER | tạo 2 lễ tân, 2 bác sĩ, 2 chăm sóc (tạo hết rồi mới lấy mật khẩu, để thư tới trong cùng một nhịp worker) | `POST /api/staff` |
| 14 | 6 nhân viên | lấy mật khẩu tạm, đăng nhập lần đầu, đổi mật khẩu | như bước 4 |
| 15 | BRANCH_MANAGER | 2 nhà cung cấp; 1 phiếu nhập (nháp) rồi xác nhận | `POST /api/suppliers`, `POST /api/stock-receipts`, `POST .../{id}/confirm` |
| 16 | lễ tân | 3 khách tại quầy, 4 thú cưng | `POST /api/customers`, `POST /api/customers/{id}/pets` |

Phiếu nhập (nhà cung cấp Hanvet, ngày nhập = hôm nay trừ 30 ngày) có 10 dòng, gồm lô hạn xa, **một lô sắp hết hạn** (Amoxicillin,
còn 20 ngày, trong ngưỡng cảnh báo 30 ngày) và **một lô đã hết hạn** (Vitamin, 2 hộp) để thử FEFO và tồn khả dụng. Ngày hạn tính
theo hôm nay giờ VN lúc chạy. Sản phẩm không quản lý hạn dùng (thức ăn, phụ kiện) không có số lô / hạn.

## Tài khoản và mật khẩu

Mật khẩu chung của **mọi** tài khoản (kể cả ADMIN): `Petcare@2026`. Email dùng miền riêng `@petcare.local`.

| Email | Vai trò | Họ tên | Chi nhánh |
|---|---|---|---|
| `admin@petcare.local` | ADMIN | Quản trị hệ thống | (không) |
| `ha.nguyen@petcare.local` | SUPER_MANAGER | Nguyễn Thanh Hà | (toàn chuỗi) |
| `hung.tran@petcare.local` | BRANCH_MANAGER | Trần Quốc Hùng | PetCare Tây Hồ |
| `mai.le@petcare.local` | RECEPTIONIST | Lê Thị Mai | PetCare Tây Hồ |
| `anh.pham@petcare.local` | RECEPTIONIST | Phạm Ngọc Anh | PetCare Tây Hồ |
| `khoi.vo@petcare.local` | VET | BS. Võ Minh Khôi | PetCare Tây Hồ |
| `hang.dang@petcare.local` | VET | BS. Đặng Thu Hằng | PetCare Tây Hồ |
| `tai.bui@petcare.local` | CARETAKER | Bùi Văn Tài | PetCare Tây Hồ |
| `lan.ngo@petcare.local` | CARETAKER | Ngô Thị Lan | PetCare Tây Hồ |

Khách tại quầy (không có tài khoản đăng nhập): Nguyễn Thu Trang (Mochi, Bim), Lê Hoàng Long (Lu), Lê Thị Hoa (Miu). Anh Long và
chị Hoa dùng chung SĐT `0905111222` để thử cảnh báo nghi trùng BR-KH-10. Thú cưng chưa có cân nặng (xem "Chưa seed được").

Dữ liệu nằm ở `data.ts`; muốn đổi tên, giá, giờ mở cửa thì sửa ở đó.

## Trước khi commit

Hai file cấu hình ở thư mục gốc đang cản (script này không tự sửa vì ngoài phạm vi):

- `.gitignore` dòng 220 `FE/scripts/` loại cả thư mục này khỏi git, trong khi `FE/src/test/seed-dev.dry-run.test.ts` (được git theo dõi) import
  các file ở đây nên checkout khác sẽ không resolve được import và `vitest run` đỏ. Git không cho bỏ loại trừ file con của thư mục đã bị
  loại, nên đổi dòng đó thành hai dòng `FE/scripts/*` và `!FE/scripts/seed-dev/`.
- `FE/.eslintrc.cjs` có `ignorePatterns: [..., 'scripts']`, nên `npx eslint scripts ...` báo "No files matching the pattern 'scripts'"
  (mã thoát 2). Bỏ `'scripts'` khỏi `ignorePatterns`, hoặc lint thủ công: `npx eslint scripts src/test/seed-dev.dry-run.test.ts --no-ignore --ext ts,tsx --max-warnings 0`.
- `tsc --noEmit` của dự án chỉ thấy `data.ts`, `mailbox.ts`, `seed.ts` (qua import của test), không thấy `cli.ts`; kiểm `cli.ts` riêng bằng
  `npx tsc --noEmit --target ES2020 --module ESNext --moduleResolution bundler --strict --skipLibCheck --lib ES2020,DOM,DOM.Iterable scripts/seed-dev/cli.ts`.

## Reset

```
docker rm -f -v petcare-seed-pg
```

Xóa DB tạm (cờ `-v` cần thiết vì image Postgres tạo volume ẩn danh), rồi tạo lại container ở bước 2, chạy lại BE (Flyway tạo lại bảng) và
mục Mailpit nếu muốn xóa thư cũ. **Phải tạo lại ADMIN** (bước 3). **Đừng dùng `docker compose down -v`** khi DB `petcare` có dữ liệu. Chạy
seed lần hai trên DB đã seed thì dừng ngay với thông báo `DỪNG: DB đã có dữ liệu seed...`. Seed lỗi giữa chừng cũng reset kiểu này.

## Các file

| File | Việc |
|---|---|
| `data.ts` | dữ liệu thuần, không import FE; chép tên, giá, giờ, khách, thú cưng từ `FE/src/shared/api/mock/*.mock.ts` |
| `mailbox.ts` | `TempPasswordSource`; bản Mailpit (poll tới 60 giây) và bản stub cho dry run; `parseTempPassword` |
| `seed.ts` | `runSeed({ client, mailbox, log, now, adminEmail, adminPassword })`; nhận `AxiosInstance` từ ngoài, không đụng `import.meta.env`, store phiên, `localStorage` hay mock |
| `cli.ts` | tạo axios từ biến môi trường, chạy seed, in bảng tài khoản |
| `create-admin.sql` | tạo ADMIN đầu tiên (`accounts` + `staff_profiles`, băm BCrypt bằng pgcrypto) |

Dry run (không cần BE, chỉ chứng minh thứ tự gọi theo luật của **mock**, xem mục dưới): từ `FE/`, `npx vitest run src/test/seed-dev.dry-run.test.ts`.

## Đã kiểm với BE thật (24/10/2026)

Chạy thật trên BE 3.5.15 + Postgres 17 + Mailpit: seed hoàn thành cả 16 bước ngay lần đầu và kết quả khớp trong DB (9 tài khoản đủ vai trò, chi nhánh ACTIVE có cờ cấp cứu, 8 sản phẩm, 7 dịch vụ, 5 loại vaccine, 2 nhà cung cấp, phiếu nhập CONFIRMED, 3 khách, 4 thú, 8 thư). Đã xác nhận:
`pgcrypto` có sẵn trong `postgres:17` và băm `$2a$` được `BCryptPasswordEncoder` chấp nhận (đăng nhập ADMIN thành công, `mustChangePassword=false`);
định dạng thư và độ trễ của mật khẩu tạm qua Mailpit (parser lấy được cả 8 mật khẩu); tên field id trong response; kích hoạt chi nhánh;
đặt giờ mở cửa và gán nhân viên vào chi nhánh DRAFT; phiếu nhập có lô hết hạn vẫn được xác nhận; đổi mật khẩu lần đầu và BR-TK-17.
Phần dưới là danh sách giả định **ban đầu**; những mục đã nêu ở trên không còn là giả định.

## Chưa kiểm với BE thật (danh sách ban đầu, đa số đã được kiểm ở trên)

Môi trường viết script này không chạy được BE (Docker tắt, BE không biên dịch test trên `dev`). Dry run chạy `runSeed` trên
`installMockApi` nên **chỉ chứng minh thứ tự gọi và dữ liệu gửi đi đúng theo mock**. Mọi điều dưới đây suy ra từ contract
`docs/api/*-v1.md`, `docs/02-business-rules.md` và đọc code BE, chưa chạy:

**Thư mật khẩu tạm (Mailpit)**
- Định dạng: thư văn bản thuần, dòng `Email đăng nhập: <email>` và `Mật khẩu tạm: <mật khẩu>` (mẫu V11 và
  `StaffAccountService.sendTemporaryPassword`). Parser đòi cả hai dòng, mật khẩu `[A-Za-z0-9]{8,}`. Chưa thấy thư thật nên chưa
  biết `Text` của Mailpit sau khi giải mã quoted-printable / base64 có đúng như vậy không; parser đã thử với CRLF và Unicode tổ hợp.
- Độ trễ: luồng HIGH của worker ST20 chạy mỗi 5 giây (`app.jobs.notification-outbox.priority-cron`), ước vài giây tới ~10 giây
  mỗi lô thư. Seed chờ tối đa 60 giây cho mỗi tài khoản rồi báo lỗi. Cron bị tắt (`-`) hoặc BE gửi thư sai máy chủ thì hết hạn chờ.
- API Mailpit dựng theo `swagger.json` của Mailpit trên GitHub (`GET /api/v1/search?query=to:<email>`, `GET /api/v1/message/{ID}`,
  trường `messages[].ID`, `Created`, `Text`); luồng poll đã thử với một Mailpit giả viết tay, chưa thử với Mailpit thật.
- Chỉ nhận thư có `Created` sau lúc bắt đầu chạy (trừ 5 giây), để thư cũ của lần chạy trước không bị lấy nhầm. Đồng hồ Mailpit (trong
  Docker) có thể lệch đồng hồ máy, nên mốc được hiệu chỉnh theo header `Date` của Mailpit (kỳ vọng Mailpit luôn trả header này như mọi
  server Go `net/http`; đã thử với Mailpit giả chậm 10 phút, chưa thử Mailpit thật). Hết hạn chờ mà có thư bị bỏ vì cũ thì thông báo lỗi nói rõ.

**Tài khoản và mật khẩu**
- `create-admin.sql` chưa chạy trên Postgres (không có DB). Đã kiểm cú pháp bằng một bộ phân tích cú pháp SQL. Chưa kiểm: `pgcrypto`
  có sẵn trong image `postgres:17` (kỳ vọng có: image đóng gói contrib, V1 đã dùng `btree_gist` cùng nhóm); băm `$2a$` được
  `BCryptPasswordEncoder` chấp nhận (kỳ vọng có).
- ADMIN cần `must_change_password = false`, nếu không BR-TK-17 chặn `POST /api/staff`; seed tự kiểm và dừng nếu gặp.
- Email `@petcare.local` qua `@Email` của Bean Validation (kỳ vọng chỉ kiểm cú pháp, không kiểm đuôi miền).
- Probe BR-TK-17 dùng `GET /api/product-categories` và đòi 400 với message kết thúc `(BR-TK-17)` (theo `MustChangePasswordInterceptor`).

**Chi nhánh**
- Đặt giờ mở cửa cho chi nhánh `DRAFT` với `effectiveFrom` = hôm nay giờ VN (branch-v1 A2; `OpeningHoursService.checkEffectiveFrom`).
  Seed tính ngày theo `Asia/Ho_Chi_Minh`, đúng với bean `Clock` của BE.
- Gán BRANCH_MANAGER và nhân viên vào chi nhánh `DRAFT` (BR-QT-03, `StaffAccountService.effectiveBranch` không kiểm trạng thái).
- Kích hoạt chỉ cần BRANCH_MANAGER (không đòi đang `ACTIVE` hay đã đổi mật khẩu) và `existsByBranchIdAndOpen1IsNotNull`.
- Quota chỉ đặt cho MEDICAL và GROOMING (BOARDING trả BR-LH-03).

**Danh mục và kho**
- Phiếu nhập ngày quá khứ được xác nhận, kể cả dòng có hạn dùng đã qua hôm nay: đã đọc `StockReceiptService.validateForConfirm` (chỉ đòi
  hạn > ngày nhập, ngày nhập không ở tương lai), `StockLotDao.ensureLot`, `StockLedger` và DDL `stock_lots` — đường nhập kho không có chỗ nào
  chặn hạn đã qua (chỉ các truy vấn xuất kho lọc `expiry_date >= hôm nay`). Chưa chạy; nếu BE chặn thì cả phiếu xác nhận thất bại,
  khi đó bỏ dòng `RB2309` trong `data.ts`.
- `priceIsFrom` luôn gửi tường minh (BE coi vắng là `true`, mock coi vắng là `false`).
- `vaccineTypeId` chỉ gửi cho sản phẩm VACCINE; số lô / hạn chỉ cho sản phẩm có `tracksExpiry`.

**Khách**
- SĐT khách 10 số (BE nhận 10–11, mock chỉ 10). Hồ sơ thứ hai cùng SĐT chỉ cảnh báo, không chặn (BR-KH-10).

**Chưa seed được**
- Cân nặng thú cưng: `POST /api/pets/{id}/weights` chỉ role CUSTOMER; VET ghi khi khám, người nhận lưu trú ghi khi nhận thú.
  Giai đoạn 1 không có đường API nào cho lễ tân, nên thú chưa có `currentWeightKg`.
- Chuyên môn / mô tả bác sĩ (`PATCH /api/me/staff-profile`) chưa seed, nên trang `GET /api/public/vets` chưa có chuyên môn.

## Lệch giữa mock và BE đã gặp khi viết dry run

Test dry run không sửa file mock nào và không nới luật của mock, nhưng phải bù hai chỗ (ghi ở đầu file test):

1. `identity.mock.ts` không cho nhân viên tạo lúc chạy (`POST /api/staff`) đăng nhập, không cấp token, không tính vào phạm vi chi
   nhánh và `countBranchManagers` (chỉ đọc `MOCK_ACCOUNTS` + khách tự đăng ký). Test bọc adapter: sau khi mock tự trả 201 cho
   `POST /api/staff` thì thêm tài khoản đó vào `MOCK_ACCOUNTS`; đăng nhập và đổi mật khẩu vẫn do handler thật của mock xử lý.
   Hệ quả liên quan: `GET /api/staff/{id}` của mock báo `mustChangePassword` cũ sau khi đã đổi mật khẩu, nên test kiểm qua đăng nhập.
2. Mock có sẵn dữ liệu mẫu trùng tên với `data.ts` (danh mục, SKU, dịch vụ, loại vaccine), nên test ghi trạng thái rỗng cho 5 kho
   dữ liệu mock (`petcare-mock-catalog / -branch / -inventory / -customer / -pets`) để giả lập DB trống.

Còn lại (mock lỏng hơn hoặc khác BE): `GET /api/staff` của ADMIN trả mọi nhân viên (BE chỉ SUPER_MANAGER); `POST /api/staff` không kiểm
chi nhánh có tồn tại (BE trả 400 BR-QT-03); `priceIsFrom` mặc định khác nhau; mock không từ chối số lô / hạn dùng trên sản phẩm không
quản lý hạn dùng và không từ chối ngày nhập ở tương lai (BE có); SĐT khách mock chỉ nhận đúng 10 số.
