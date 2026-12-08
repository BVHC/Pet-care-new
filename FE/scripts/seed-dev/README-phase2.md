# Seed dev, giai đoạn 2

Dựng lại **dữ liệu demo vận hành** bằng MỘT lệnh, sau khi seed nền (giai đoạn 1, `README.md`) đã chạy: khách và thú thêm, lịch hẹn tương lai, tiếp nhận → khám → tiêm
→ kê đơn → hoàn tất, thu tiền, lưu trú và nhật ký chăm sóc, Care Task, bài viết và nội dung 4 trang tĩnh. Giống giai đoạn 1, script đi **qua chính HTTP API của BE**
(BE tự áp mọi business rule, không ghi SQL, không backdate), và **từ chối chạy lần hai**.

## Cách chạy

Điều kiện: Docker đang chạy `petcare-seed-pg`, `petcare-redis` (BE cần Redis), `petcare-mailpit`; BE đã chạy trên DB đã seed nền (chạy `cli.ts` xong, ADMIN đã tạo); **đang trong giờ mở cửa của chi nhánh**.

```
cd FE
npx vite-node scripts/seed-dev/cli-phase2.ts --check      # chỉ kiểm điều kiện, không ghi gì (khuyên chạy trước)
npx vite-node scripts/seed-dev/cli-phase2.ts              # chạy thật, khoảng 6 giây
```

Trong Git Bash/PowerShell đặt `SEED_API_URL` theo cổng BE, ví dụ BE ở 8082: `SEED_API_URL=http://localhost:8082 npx vite-node scripts/seed-dev/cli-phase2.ts`.

| Biến / cờ | Mặc định | Ghi chú |
|---|---|---|
| `SEED_API_URL` | `http://localhost:8081` | như `cli.ts` (BE chạy bằng Docker thì `http://localhost:8080`) |
| `SEED_PASSWORD` | `Petcare@2026` | mật khẩu chung của nhân viên giai đoạn 1 |
| `SEED_MAILPIT_URL` | `http://localhost:8025` | chỉ với `--with-feedback`, để đọc OTP đăng ký |
| `--check` | tắt | chỉ chạy các bước kiểm (đăng nhập, chưa có dữ liệu, giờ mở cửa, danh mục), không ghi gì |
| `--with-feedback` | tắt | thêm 2 khách đăng ký tài khoản (OTP qua Mailpit), mỗi khách một feedback (feedback không có trạng thái, ADR-0122) |
| `--close-shift` | tắt | thêm: thu ngân chốt ca (đếm khớp tiền mặt) rồi BRANCH_MANAGER đối soát. Mặc định ca **còn mở** để demo thu tiền |
| `--counted-cash=<đồng>` | | với `--close-shift` chạy riêng (`--only=close-shift`): tiền mặt thực đếm |
| `--no-checkout-cycle` | tắt | bỏ chu trình trả thú của Tom |
| `--only=a,b,c` | | chỉ chạy các giai đoạn con liệt kê, xem "Phục hồi sau lỗi giữa chừng" |

Mã thoát: `0` xong · `1` lỗi (in bước, HTTP status, `errorCode` và câu lỗi tiếng Việt của BE, rồi những gì đã tạo; **không tự dọn**) · `2` bị từ chối vì điều kiện trước (đã có dữ liệu giai đoạn 2, hoặc ngoài giờ mở cửa); cả hai trường hợp từ chối không ghi gì.

## Thứ tự chạy

Mọi điều kiện kiểm **trước** khi ghi bất cứ thứ gì: (1) đăng nhập 8 nhân viên giai đoạn 1 · (2) từ chối nếu đã có dữ liệu giai đoạn 2 · (3) kiểm giờ mở cửa · (4) tra dịch vụ, sản phẩm, loại vaccine, thú cần dùng. Rồi mới chạy các giai đoạn con theo thứ tự:

| # | Giai đoạn con | Ai | Làm gì |
|---|---|---|---|
| 1 | `protocols` | SUPER_MANAGER | bổ sung phác đồ tiêm cho **mèo** (giai đoạn 1 chỉ có phác đồ chó): 4 bệnh mũi 1 và 2, Dại mũi 1; không đặt cờ "bắt buộc khi lưu trú" |
| 2 | `customers` | lễ tân | thêm 3 khách và 5 thú: Phạm Quốc Khánh (Nâu), Võ Ngọc Diệp (Mướp, Susu; không email), Đỗ Anh Tuấn (Tom, Kem; không email) |
| 3 | `kennels` | BRANCH_MANAGER | 6 chuồng (3 mèo CM-01..03, 2 chó nhỏ CN-01..02, 1 chó lớn CL-01), đưa CN-02 sang bảo trì |
| 4 | `content` | SUPER_MANAGER | nội dung 4 trang (HOME_BANNER, ABOUT, POLICY, FAQ), 3 chuyên mục, 6 bài (5 đã xuất bản, 1 nháp) |
| 5 | `appointments` | lễ tân | 6 lịch hẹn BOOKED cho 5 ngày tới: 2 khám, 2 tiêm, 2 thẩm mỹ, chọn khung trống thật từ API (gặp ngày nghỉ thì lùi) |
| 6 | `bookings` | lễ tân | 2 đặt chỗ lưu trú BOOKED: Bim ngày mai (chuồng chó nhỏ), Kem sau 4 ngày (chuồng chó lớn, hiện cảnh báo thiếu mũi 5 bệnh) |
| 7 | `today` | lễ tân, bác sĩ, chăm sóc, thu ngân | tiếp nhận 7 lượt → gán → xử lý → bán lẻ → mở ca và thu tiền (xem dưới) |
| 8 | `stay` | lễ tân, chăm sóc | nhận Mochi (đang lưu trú, 3 mục nhật ký, 1 bất thường, 1 bản bổ sung); chu trình Tom: nhận → bắt đầu trả → thu Order lưu trú → giao |
| 9 | `feedback` | khách | chỉ với `--with-feedback` |
| 10 | `close-shift` | thu ngân, BRANCH_MANAGER | chỉ với `--close-shift` |

### Luồng hôm nay (`today`)

| Lượt | Thú | Dịch vụ | Người xử lý | Kết quả |
|---|---|---|---|---|
| TN-…-00001 | Bim (chó) | Tiêm phòng | BS. Võ Minh Khôi | tiêm 5 bệnh mũi 1 (trừ kho FEFO), hoàn tất, **đã thu** tiền mặt |
| TN-…-00002 | Mướp (mèo) | Tiêm phòng | BS. Đặng Thu Hằng | tiêm 4 bệnh mũi 1, hoàn tất, **đã thu gộp** cùng Susu và Order bán lẻ của chị Diệp |
| TN-…-00003 | Miu (mèo, khách không email) | Khám tổng quát | BS. Đặng Thu Hằng | bệnh án, đơn Amoxicillin, **hẹn tái khám sau 2 ngày**, hoàn tất, **đã thu** chuyển khoản |
| TN-…-00004 | Lu (chó) | Khám tổng quát | BS. Võ Minh Khôi | bệnh án, đơn Amoxicillin, hẹn tái khám sau 3 ngày, hoàn tất, **CHỜ THU** |
| TN-…-00005 | Susu (chó) | Tắm & sấy | Bùi Văn Tài | hoàn tất, đã thu gộp |
| TN-…-00006 | Nâu (chó) | Khám tổng quát | BS. Võ Minh Khôi | **đang khám** (bác sĩ đã gọi, đã cân) |
| TN-…-00007 | Kem (chó) | Khám tổng quát | (chưa gán) | **đang chờ**, để lễ tân demo gán bác sĩ |

Hai Order bán lẻ: của chị Diệp (thu gộp) và của chị Trang (Royal Canin + pate, **CHỜ THU**). Ca thu ngân của Phạm Ngọc Anh mở từ đầu và **còn mở** ở cuối: 3 phiếu thu của luồng khám + 1 phiếu thu Order lưu trú của Tom.

## Ràng buộc giờ mở cửa (kiểm theo giờ VN, không theo múi giờ máy)

Tiếp nhận không cấp cứu chỉ trong giờ mở cửa (BR-CN-05, **kể cả giờ nghỉ trưa 12:00–13:30 và Chủ nhật sau 12:00**), nhận / trả thú lưu trú cũng vậy (BR-LT-04), ca thu ngân thường cũng vậy (BR-TG-05). Vì vậy `today` và `stay` cần chi nhánh đang mở:

- Script đọc giờ mở cửa hiệu lực và ngày nghỉ từ BE (`GET /branches/{id}/opening-hours`, `/holidays`), so với **giờ VN lúc chạy**, và từ chối nếu: hôm nay là ngày nghỉ, ngoài mọi khoảng giờ mở cửa (nghỉ trưa, Chủ nhật chiều, trước 08:00, sau 19:00), hoặc còn **ít hơn 10 phút** tới giờ đóng của khoảng đang mở (luồng chạy vài giây nhưng không nên sát giờ đóng).
- Khi từ chối: in lý do và giờ mở cửa, **chưa ghi gì**, mã thoát 2. Chạy lại trong giờ mở cửa. Việc kiểm này nằm **sau** bước kiểm "đã có dữ liệu" (nên lần chạy thứ hai luôn thấy lý do "đã có dữ liệu") và **trước** mọi thao tác ghi.
- Muốn dựng riêng phần không phụ thuộc giờ khi chi nhánh đóng cửa (ví dụ trưa nay), chạy `--only=protocols,customers,kennels,content,appointments,bookings`; lúc khác chạy tiếp phần còn lại bằng `--only=today,stay` (xem bên dưới).
- Lịch hẹn tương lai và đặt chỗ tương lai dùng khung trống thật mà API trả (`available-slots`), nên tự tránh ngày nghỉ lễ đã khai báo.

## Từ chối chạy lần hai

Dấu hiệu "đã có dữ liệu giai đoạn 2" (theo từng giai đoạn con đã chọn): có khách trùng SĐT + họ tên với khách giai đoạn 2, có chuồng, có chuyên mục hoặc bài viết, có lịch hẹn, có đặt chỗ lưu trú, có lượt lưu trú CHECKED_IN / OVERDUE / CHECKED_OUT, có Order hoặc ca thu ngân, có feedback. Thấy một dấu hiệu là dừng ngay, in toàn bộ dấu hiệu tìm thấy, mã thoát 2. Phác đồ mèo thì **tự bỏ qua** dòng đã có (không từ chối).

## Care Task

Care Task do job **ST04** (`FollowUpReminderJob`) sinh, script không ép được. Job chạy phút 40 (giây 30) mỗi giờ 07–20h; với lượt khám có `followUpDate` trong `reminder.follow_up_days_before` (3 ngày) của khách **không email**, job sinh Care Task `FOLLOW_UP_DUE` gọi điện cho lễ tân chi nhánh. Ở dữ liệu này là **bé Miu** (chị Lê Thị Hoa, không email); bé Lu (anh Lê Hoàng Long, có email) nhận **email** nhắc tái khám (Mailpit). Muốn thấy ngay, khởi động BE với `FOLLOW_UP_REMINDER_CRON="30 * * * * *"` (chạy mỗi phút). Kiểm: đăng nhập `mai.le@petcare.local`, màn Care Task, hoặc `GET /api/care-tasks`.

Đừng đặt thêm lịch hẹn Khám / Tiêm cho Miu hay Lu, và đừng tiếp nhận họ với dịch vụ khám lần nữa trước khi job chạy: việc đó hủy nhắc tái khám (BR-TB-06). Vì thế `data-phase2.ts` không đặt lịch Khám / Tiêm cho hai bé này.

## Dữ liệu phân rã theo thời gian: dựng lại sát ngày demo

Mọi bản ghi mang **ngày hôm nay** (BE tạo thời điểm bằng `Clock` của chính nó, script không backdate được). Hệ quả:

- **Báo cáo (T44) cửa sổ nhiều tháng sẽ thưa**: chỉ có đúng một ngày dữ liệu, không có xu hướng theo thời gian. Không dựng "dữ liệu báo cáo" riêng; báo cáo tổng hợp từ dữ liệu thật.
- Lịch hẹn và đặt chỗ **không ai tiếp nhận tới giờ hẹn** sẽ bị ST05 chuyển `NO_SHOW` và tính vào vi phạm (BR-LH-09: 3 vi phạm → khách bị hạn chế đặt online 30 ngày).
- Ca thu ngân còn mở bị ST13 tự chốt khi hết giờ mở cửa (cần nhập tiền thực đếm rồi đối soát).
- Lượt lưu trú qua ngày trả mà chưa trả thú sẽ `OVERDUE` (ST15); Order chờ thu quá 1 ngày vào bản tổng hợp cuối ngày (ST13).
- Care Task cần job chạy; email nhắc cần worker ST20.
- Hai lượt còn dở (Nâu IN_PROGRESS, Kem WAITING) cùng 2 Order OPEN để qua đêm: hành vi của BE với chúng ở ngày làm việc kế tiếp **chưa kiểm** (không biết có tự đóng hay giữ nguyên).

Nên chạy sát buổi demo (cùng ngày hoặc ngày hôm trước).

## Phục hồi sau lỗi giữa chừng (`--only`)

Lỗi giữa chừng thì script dừng, in những gì đã tạo, **không dọn**. Hai cách: (1) reset DB rồi chạy lại từ đầu (sạch nhất, xem dưới); (2) sửa nguyên nhân rồi chạy tiếp phần còn lại bằng `--only=<các giai đoạn con>`. Mỗi giai đoạn con có dấu hiệu "đã có" riêng nên `--only` chỉ từ chối đúng giai đoạn đã làm xong. Ví dụ lỗi ở `today`: `--only=today,stay`. Đây là công cụ phục hồi, không phải đường chạy thường; giai đoạn con làm dở nửa chừng (ví dụ lượt khám đã tiếp nhận nhưng chưa hoàn tất) không tự tiếp tục được.

## Dựng lại hoàn toàn (3 bước)

1. **User** tự chạy `DROP DATABASE` rồi `CREATE DATABASE` cho DB seed (script và các agent không có quyền; xem `README.md` mục Reset).
2. Chạy BE trên DB trống (Flyway tạo bảng), bật `petcare-redis` và `petcare-mailpit`.
3. Tạo ADMIN bằng `create-admin.sql`, chạy seed nền (`cli.ts`), rồi seed giai đoạn 2 (`cli-phase2.ts`), lệnh ở "Cách chạy". Giai đoạn 2 mất vài giây; giai đoạn 1 mất lâu hơn vì chờ thư mật khẩu tạm.

## Tài khoản

Nhân viên: như `README.md` (`<tên>@petcare.local`, mật khẩu `Petcare@2026`). Khách có tài khoản (chỉ khi chạy `--with-feedback`): `minh.anh@khach.petcare.local` và `thanh.huyen@khach.petcare.local`, mật khẩu `Matkhau@2026`. Khách tại quầy không đăng nhập được.

## Các file

| File | Việc |
|---|---|
| `data-phase2.ts` | dữ liệu thuần: khách, thú, lịch hẹn, chuồng, lượt khám, thu tiền, nhật ký, bài viết, nội dung trang (không có nhãn `[TEST]`) |
| `seed-phase2.ts` | `runSeedPhase2({ client, log, now, ... })`: kiểm điều kiện, các giai đoạn con, `assessOpeningWindow` (kiểm giờ VN) |
| `otp.ts` | đọc OTP đăng ký từ Mailpit (chỉ cho `--with-feedback`) |
| `cli-phase2.ts` | đọc cờ và biến môi trường, chạy, in tóm tắt |

Lưu ý "Trước khi commit" của `README.md` áp dụng cả cho các file này: `.gitignore` đang loại `FE/scripts/` trong khi `src/test/seed-dev-phase2.test.ts` import chúng.

Test: từ `FE/`, `npx vitest run src/test/seed-dev-phase2.test.ts --maxWorkers=2` (giờ mở cửa, tính hợp lệ của dữ liệu theo schema FE, chạy trọn bộ trên BE giả, từ chối lần hai, ngoài giờ, lỗi giữa chừng). Kiểm kiểu và lint như giai đoạn 1: `npx tsc --noEmit` (qua test), `npx tsc --noEmit --target ES2020 --module ESNext --moduleResolution bundler --strict --skipLibCheck --lib ES2020,DOM,DOM.Iterable scripts/seed-dev/cli-phase2.ts`, `npx eslint scripts/seed-dev --no-ignore --ext ts --max-warnings 0`.

## Đã kiểm với BE thật (30/10/2026)

Chạy trên `petcare_seed` ngay sau seed nền (BE 8082): lần đầu **xong trong 6 giây, mã thoát 0**, lần hai **mã thoát 2** với danh sách dấu hiệu. SQL chỉ đọc khớp: 8 khách (6 quầy + 2 có tài khoản khi `--with-feedback`), 9 thú, 6 lịch hẹn BOOKED, 7 lượt (5 COMPLETED, 1 IN_PROGRESS, 1 WAITING), 10 Order, 4 phiếu thu (tiền mặt 793.000đ), kho trừ đúng lô (vaccine lúc tiêm; Amoxicillin 7 viên lấy từ lô sắp hết hạn trước = FEFO; hàng bán lẻ lúc thu). `--with-feedback` chạy thật xong trong 11 giây (2 khách có tài khoản, feedback #1 đã xử lý, #2 mới). **Care Task đã kiểm thật**: lúc 16:40:30 job ST04 sinh Care Task #1 `FOLLOW_UP_DUE` cho Miu (chị Lê Thị Hoa, hạn 01/11/2026, gọi 0905111222), đồng thời gửi email "Nhắc tái khám của Lu ngày 02/11/2026" tới anh Long (Mailpit); lúc chạy cũng có email ST03 nhắc lịch tắm của Lu ngày mai và email CARE_LOG_ABNORMAL cho chị Trang. Chưa thử trên BE thật: `--close-shift` (chỉ trên BE giả của test).

## Chưa dựng được / giới hạn

- **Cân nặng của Mochi, Tom** ghi lúc nhận thú; của Bim, Mướp, Miu, Lu, Nâu ghi lúc khám. Susu (chỉ tắm) và Kem (đang chờ) chưa có cân nặng.
- **Hồ sơ sức khỏe thú** (`GET /pets/{id}/health-record`, visit-v1 #21) BE chưa có (T28b), nên màn hồ sơ sức khỏe không đọc được dữ liệu này.
- **Số lô vaccine** không hiện trong phiếu tiêm: BE chưa điền `lotNumber` / `expiryDate` (nợ D046), dù kho đã trừ đúng lô.
- **Chu trình trả thú của Tom** diễn ra trong vài giây nên đặt chỗ mang một đêm dù nhận và trả cùng ngày (số đêm tối thiểu 1, BR-LT-09; trả sau 12:00 có thể tính thêm một đêm): số tiền lấy đúng từ `start-checkout`, script không tự tính.
- Lượt khám theo **lịch hẹn** (check-in từ lịch) không dựng: lịch hẹn tương lai chỉ là BOOKED, mọi lượt hôm nay là vãng lai. Lễ tân thử check-in lịch hẹn ở các ngày tới.
- Không có Order hủy, ca thu ngân đã đối soát (trừ `--close-shift`), khách bị hạn chế đặt online, thú đã mất: những trạng thái không xóa / không hoàn tác được nên không dựng "thử rồi xóa".
