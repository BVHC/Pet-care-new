# boarding — 12 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo đặt chỗ theo đêm và luồng nhận / trả thú, nơi hệ thống khóa chi nhánh và chuồng.

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Status | Vì sao chọn |
|---|---|---|---|---|---|
| LT-01 | `GET /api/branches/{branchId}/boarding-availability` | Khách, lễ tân | read | 200 | Xem còn chỗ trước khi đặt |
| LT-02 | `POST /api/boarding-bookings` | Khách, lễ tân | write | 201 | Đặt chỗ |
| LT-03 | `GET /api/boarding-bookings` | Khách, nhân viên | read | 200 | Danh sách của khách và của quầy |
| LT-04 | `GET /api/boarding-bookings/{bookingId}` | Khách, nhân viên | read | 200 | Chi tiết |
| LT-05 | `POST /api/boarding-bookings/{bookingId}/cancel` | Khách | write | 200 | Hủy chỗ |
| LT-06 | `GET /api/boarding-bookings/{bookingId}/check-in-readiness` | Lễ tân, chăm sóc | read | 200 | Kiểm mũi tiêm, chuồng trống |
| LT-07 | `POST /api/boarding-bookings/{bookingId}/check-in` | Lễ tân | write | 200 | Nhận thú, chiếm chuồng |
| LT-08 | `POST /api/boarding-bookings/{bookingId}/start-checkout` | Lễ tân | write | 200 | Tính tiền lưu trú |
| LT-09 | `POST /api/boarding-bookings/{bookingId}/hand-over` | Lễ tân | write | 200 | Giao thú, nhả chuồng |
| LT-10 | `GET /api/boarding-bookings/{bookingId}/care-logs` | Khách, nhân viên | read | 200 | Khách theo dõi thú |
| LT-11 | `POST /api/boarding-bookings/{bookingId}/care-logs` | Chăm sóc | write | 201 | Ghi nhật ký |
| LT-12 | `GET /api/kennels` | Nhân viên | read | 200 | Sơ đồ chuồng |

## 2. Luồng

**Luồng A — khách đặt online, 200 VU** (`kh0001`–`kh0200`, thú thứ nhất):

1. LT-01 × 2, ngày nhận từ hôm nay + 3 đến + 50, ở 1–4 đêm.
2. LT-02 với `{petId, branchId, kennelTypeId, checkInDate, checkOutDate}`.
3. LT-04, LT-03.
4. LT-05, luôn hủy.

**Luồng B — quầy nhận và trả, 200 VU** (thú của `kh0201`–`kh0400`):

| Bước | Gọi | Nội dung |
|---|---|---|
| 1 | LT-02 | Lễ tân đặt, nhận hôm nay, trả ngày mai |
| 2 | LT-06 | Mong đợi đủ điều kiện nhận |
| 3 | LT-07 | `{kennelId, weightKg, healthCondition, emergencyPhone}`; chuồng riêng của VU |
| 4 | LT-11 × 2, LT-10 | `photoUrls: []`, `isAbnormal: false` |
| 5 | LT-08 | Trả về mã Order và số tiền |
| 6 | `POST /api/payments` (**support**) | Thu đúng số tiền; ca được mở sẵn ở bước chuẩn bị |
| 7 | LT-09 | Chuồng về trống cho lượt sau |

**Luồng C — chỉ xem, 100 VU:** LT-12 40 %, LT-03 40 % (`inStay=true` hoặc theo ngày), LT-04 20 %.

## 3. Dữ liệu và va chạm

- **Chuồng riêng cho từng VU:** VU thứ `j` của chi nhánh dùng chuồng chó `j` hoặc chuồng mèo `j`, tùy loài của thú. Nếu mọi VU lấy chuồng đầu tiên do LT-06 trả về, phần lớn sẽ nhận 400 `BR-LT-08`.
- Loại chuồng phải đúng loài và đủ cân nặng tối đa (BR-LT-02). `weightKg` giữ dưới mức tối đa của loại chuồng.
- Mỗi đêm có 100 chỗ / loại / chi nhánh, nhiều hơn số VU cùng đặt ở đó, nên không gặp lỗi hết chỗ (BR-LT-03).
- Thú chó cần mũi bắt buộc còn hạn, thiếu thì LT-07 trả 400 `BR-LT-05`. Seed phải tạo mũi này.
- Luồng A đặt cách hôm nay ít nhất 3 ngày: hủy dưới 24 giờ trước ngày nhận là hủy muộn (BR-LT-06).
- Không thu tiền thì không giao được thú (BR-LT-09), nên bước 6 bắt buộc.
- Luồng B hỏng giữa chừng sẽ giữ chuồng. Lượt sau của VU đó phải làm tiếp từ bước dở, không đặt mới.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| LT-02 và LT-07 khóa dòng chi nhánh nên xếp hàng theo chi nhánh | p95 của hai API này cao hơn LT-05, LT-09; có phiên chờ khóa |
| Tính số chỗ trống theo từng đêm | LT-01 và LT-02 chậm hơn khi ở nhiều đêm |
| LT-12 và LT-06 trả danh sách chuồng (đến 200 và 100 dòng) | Kích thước phản hồi, thời gian map dữ liệu |

Báo thêm **số lượt nhận–trả hoàn tất / phút**.
