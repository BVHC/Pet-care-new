# Seed dữ liệu nền bằng SQL (DB Docker)

Dựng dữ liệu nền cho DB `petcare` của `docker compose`. Seed gồm: nhân viên, chi nhánh, dịch vụ, chuồng, khách, thú cưng, danh mục, vaccine, sản phẩm, tồn kho ban đầu, bài viết.

**Seed không tạo dữ liệu vận hành:** lịch hẹn, lượt khám, đơn hàng, ca thu ngân, lịch sử tiêm. Các dữ liệu đó tạo qua giao diện để chuỗi trạng thái và các bản ghi đi kèm đúng nghiệp vụ.

| File | Nội dung |
|---|---|
| `input.md` | Phiếu bạn điền: danh mục, loại vaccine, phác đồ, sản phẩm, tồn kho, nhà cung cấp (bảng A–F) |
| `01-base.sql` | 16 nhân viên (đủ 7 vai trò), 2 chi nhánh ACTIVE, giờ mở cửa, quota, 8 dịch vụ, 3 loại chuồng, 18 chuồng, 8 khách (4 có tài khoản), 4 địa chỉ, 12 thú |
| `02-catalog-stock.sql` | **Sinh từ `input.md`**: 9 danh mục, 4 loại vaccine, 6 dòng phác đồ, 100 sản phẩm (77 hàng hóa, 16 thuốc trong đó 9 kê đơn, 7 vaccine; lấy từ danh mục DB demo và **giữ id gốc** của DB đó), 2 nhà cung cấp, mỗi chi nhánh 1 phiếu nhập đã xác nhận, kèm 196 lô và sổ kho |
| `03-ai-reco-enrichment.sql` | Hồ sơ gợi ý AI (`ai_item_profiles`) cho hàng hóa và 20 đơn `PAID` mẫu cho tín hiệu mua kèm. Tham chiếu sản phẩm, khách, chi nhánh theo **id**, nên chỉ đúng sau `01` + `02` trên DB vừa dựng. Chạy lại không sao (bỏ qua bản ghi đã có) |
| `03-articles.sql` | 6 chuyên mục, 14 bài viết (9 `PUBLISHED`, 1 `HIDDEN`, 2 `DRAFT`, 1 `PENDING_REVIEW`, 1 `REJECTED`; 9 bài của 4 bác sĩ, 5 bài của ban biên tập), 8 bình luận của khách (1 bị ẩn). Chỉ cần `01-base.sql` |

Đây **không phải migration Flyway**: đừng chép vào `db/migration`, vì như vậy script sẽ chạy cả trong DB của các test `*IT`.

## Chạy (DB vừa dựng)

Chạy từ thư mục gốc repo. Cả hai script đều từ chối chạy nếu DB đã có dữ liệu, nên muốn làm lại thì phải dựng lại volume.

```bash
# 1. Dựng lại DB trống (MẤT HẾT dữ liệu cũ). Flyway V1…V68 chạy khi backend khởi động.
docker compose stop ngrok backend
docker compose rm -sf postgres
docker volume rm pet-care-new_postgres_data
docker compose up -d postgres backend ngrok        # chờ petcare-api healthy

# 2. Seed (mỗi file một transaction, lỗi ở đâu thì không ghi gì)
docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction < BE/scripts/seed/01-base.sql
docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction < BE/scripts/seed/02-catalog-stock.sql
docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction < BE/scripts/seed/03-articles.sql
docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 < BE/scripts/seed/03-ai-reco-enrichment.sql   # tự BEGIN / COMMIT
```

`03-articles.sql` cũng chạy được trên DB đã dùng một thời gian. Script chỉ từ chối khi đã có chuyên mục hoặc bài viết trùng tên / slug của chính nó.

Muốn chạy thử mà không ghi:

```bash
{ echo "BEGIN;"; cat BE/scripts/seed/01-base.sql BE/scripts/seed/02-catalog-stock.sql BE/scripts/seed/03-articles.sql; echo "ROLLBACK;"; } \
  | docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1
```

Dùng Git Bash. Trong PowerShell 5, toán tử `<` không chuyển tiếp được dữ liệu vào lệnh.

## Tài khoản (mật khẩu chung `Petcare123`)

| Vai trò | Cầu Giấy | Hai Bà Trưng |
|---|---|---|
| ADMIN | `nguyen_quoc_bao@gmail.com` (toàn chuỗi) | |
| SUPER_MANAGER | `tran_thi_thu_ha@gmail.com` (toàn chuỗi) | |
| BRANCH_MANAGER | `le_van_hung@gmail.com` | `hoang_duc_minh@gmail.com` |
| RECEPTIONIST | `pham_thi_mai@gmail.com`, `vu_ngoc_anh@gmail.com` | `nguyen_thi_huong@gmail.com`, `trinh_thu_trang@gmail.com` |
| VET | `dang_minh_khoi@gmail.com`, `bui_thi_hang@gmail.com` | `phan_quang_huy@gmail.com`, `ly_thi_ngoc@gmail.com` |
| CARETAKER | `ngo_van_tai@gmail.com`, `do_thi_lan@gmail.com` | `dinh_van_long@gmail.com`, `mai_thi_thao@gmail.com` |
| CUSTOMER | `nguyen_minh_anh@gmail.com`, `tran_gia_huy@gmail.com`, `le_thi_hoa@gmail.com`, `pham_quoc_viet@gmail.com` | |

- Mật khẩu là hash BCrypt chép từ tài khoản cũ `nguyenmanhlc10@gmail.com` (`Petcare123`). Tài khoản đó đã mất cùng volume cũ; muốn dùng lại thì đăng ký lại.
- Có 4 khách **tạo tại quầy, không có tài khoản**: Võ Thị Bích, Hồ Văn Nam, Đào Thị Cúc, Lương Văn Đức. Hai người cuối **không có email**, nên các job nhắc tiêm và tái khám (ST04, ST18) sinh Care Task để lễ tân gọi điện thay cho email.
- Có 2 thú dưới 12 tuần tuổi là **Bông** và **Kiki**, dùng để thử điều kiện tuổi tối thiểu của phác đồ. Ngoài ra có 1 thú cưng loài `OTHER`.

## Lưu ý quan trọng

1. **Email là giả nhưng đuôi `@gmail.com`**, nên có thể trùng hộp thư người thật. Vì vậy `.env` phải gửi mail qua **Mailpit** (`MAIL_HOST=mailpit`, xem thư ở http://localhost:8025). Ngày 01/12/2026 các dòng cấu hình Gmail đã được chuyển thành comment trong `.env`. Chỉ bật lại Gmail sau khi đổi email seed sang địa chỉ thật của nhóm.
2. **Seed SQL bỏ qua tầng nghiệp vụ:**
   - không ghi `audit_logs`;
   - không chạy rule của service.
   
   Ràng buộc CHECK và FK của DB vẫn áp dụng. Phần tồn kho được ghi theo đúng `StockReceiptService.confirmReceipt`: phiếu `CONFIRMED`, rồi lô (hàng không quản lý hạn dùng thì dùng lô mặc định), rồi mỗi lô một dòng `stock_movements` loại `RECEIPT`. Bộ đếm `document_counters` (`stock_receipts`) cũng được cập nhật, nên phiếu nhập tạo qua giao diện sẽ không trùng mã `PN-…`.
3. **Ràng buộc DB cần nhớ khi sửa `input.md`:**
   - chỉ `DRUG` được đánh dấu kê đơn;
   - thuốc kê đơn và vaccine bắt buộc quản lý hạn dùng;
   - `VACCINE` bắt buộc có loại vaccine;
   - hạn dùng của lô phải sau ngày nhập, và ngày nhập là ngày chạy script.
4. **Sản phẩm không có tồn thì không bán được.** Hết hàng cả chuỗi: `OM-HANG-MEO`. Chỉ thiếu ở một chi nhánh: `LONG-VC-L`, `TOY-CAT-TUNNEL`, `CEPH-250` (không có ở Hai Bà Trưng), `BALO-PHI-HANH`, `VAC-PUREVAX-FEL4` (không có ở Cầu Giấy). Tồn dưới mức tối thiểu (demo ST08): `RC-PERSIAN-2KG`, `WK-PATE-85` (Cầu Giấy), `FS-JOINT-60`, `LITTER-TOFU-6L` (Hai Bà Trưng). Có nhiều lô để thử FEFO: `VC-DHPPI` (Hai Bà Trưng), `VAC-RABIES-CAT`, `FS-LACTO-30` (Cầu Giấy). Nhập thêm qua màn nhập kho, hoặc thêm dòng vào bảng E rồi seed lại từ đầu.
   - **Id sản phẩm ghi cứng** (khớp DB demo, có chỗ trống như 11, 14…); script đặt lại sequence `products.id` = id lớn nhất (134) để sản phẩm tạo qua giao diện không trùng.
5. **Hạn dùng tính theo ngày thật:** lô `RAB2612` hết hạn ngày 20/12/2026, cố ý để demo cảnh báo sắp hết hạn. Seed lại sau ngày đó thì phải sửa hạn trong `input.md`.
6. **AI:** khi BE đã có `GEMINI_API_KEY`, job ST22 tự đưa dịch vụ và sản phẩm mới vào chỉ mục tri thức, và mỗi lần như vậy tốn lượt gọi embedding. Không cần AI thì đặt `AI_INDEXING_ENABLED=false`.
7. **Bài viết:**
   - Ảnh bìa là đường dẫn tương đối `/imgs/...` trong `FE/public`, giống tin mặc định của trang chủ. API chỉ nhận ảnh bìa `https` khi người dùng gửi ảnh mới; màn sửa bài chỉ gửi ảnh bìa khi có thay đổi.
   - Bài viết không đi qua tầng nghiệp vụ, nên không có `audit_logs` cho việc duyệt bài và không có thông báo gửi cho bác sĩ.
   - Nội dung bài tiêm phòng và lưu trú khớp phác đồ ở bảng C của `input.md` và các loại chuồng trong `01-base.sql`. Sửa phác đồ hoặc loại chuồng thì phải sửa cả nội dung bài.
   - Job ST22 tự đưa các bài `PUBLISHED` vào kho tri thức AI ở lượt chạy kế tiếp.
   - Nếu bật cache Redis (ADR-0173), trang công khai có thể hiện dữ liệu cũ tối đa 3 phút.
8. **Chưa có dữ liệu ca làm việc** (workforce). Đặt lịch, tiếp nhận và lưu trú không cần dữ liệu này; chỉ các màn quản lý ca sẽ trống.
