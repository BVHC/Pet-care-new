# customer — 11 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo tra cứu khách ở quầy trên khoảng 5 600 hồ sơ và thao tác hồ sơ / thú cưng của khách.

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Status | Vì sao chọn |
|---|---|---|---|---|---|
| KH-01 | `GET /api/customers` | Lễ tân, bác sĩ | read | 200 | Tra cứu mỗi khi khách đến |
| KH-02 | `POST /api/customers` | Lễ tân | write | 201 | Tạo hồ sơ khách mới tại quầy |
| KH-03 | `GET /api/customers/{customerId}` | Lễ tân, bác sĩ | read | 200 | Mở hồ sơ sau khi tra cứu |
| KH-04 | `GET /api/me/customer-profile` | Khách | read | 200 | Trang hồ sơ |
| KH-05 | `GET /api/me/addresses` | Khách | read | 200 | Trước khi đặt hàng |
| KH-06 | `POST /api/me/addresses` | Khách | write | 201 | Thêm địa chỉ giao |
| KH-07 | `GET /api/me/pets` | Khách | read | 200 | Gọi trước mọi lần đặt lịch |
| KH-08 | `POST /api/me/pets` | Khách | write | 201 | Thêm thú |
| KH-09 | `GET /api/pets/{petId}` | Khách, nhân viên | read | 200 | Chi tiết thú |
| KH-10 | `PATCH /api/pets/{petId}` | Khách | write | 200 | Sửa thông tin thú |
| KH-11 | `GET /api/pets/{petId}/weights` | Khách, bác sĩ | read | 200 | Biểu đồ cân nặng |

## 2. Luồng

**Luồng A — khách, 300 VU** (`kh0001`–`kh0300`), mỗi lần chọn một thao tác:

| Thao tác | Tỉ lệ |
|---|---|
| KH-07 | 28 % |
| KH-09 | 20 % |
| KH-04 | 15 % |
| KH-05 | 13 % |
| KH-11 | 12 % |
| KH-10 | 8 % |
| KH-08 | 2 % |
| KH-06 | 2 % |

**Luồng B — quầy, 200 VU** (token lễ tân; 1/4 số VU dùng token bác sĩ và bỏ bước 3):

1. KH-01 với đúng một điều kiện: `phone` 50 %, `name` 30 %, `petName` 20 %; `size=20`.
2. KH-03 với một khách trong kết quả, rồi KH-09 với một thú của khách đó.
3. 15 % số lượt: KH-02 với `{fullName, phone}`, SĐT sinh theo VU và số lượt.

## 3. Dữ liệu và va chạm

- KH-01 cần ít nhất một điều kiện tìm. Danh sách SĐT / tên / tên thú lấy từ `ids.json`.
- KH-02 trùng SĐT vẫn trả 201 kèm danh sách nghi trùng (BR-KH-10), không phải lỗi. Dùng SĐT mới để danh sách này không phình ra.
- KH-08 và KH-06 giữ ở 2 % vì hai danh sách tương ứng không phân trang: thêm nhiều sẽ làm KH-07, KH-05 chậm dần do dữ liệu chứ không do tải.
- KH-10 chỉ sửa thú của chính VU, đổi `color` hoặc `breed`. Không đổi loài.
- KH-11 của khách phần lớn trả danh sách rỗng. Với bác sĩ dùng thú có lịch sử khám.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| KH-01 theo `name` / `petName` là tìm chuỗi con | p95 của hai biến thể này cao hơn `phone`. Gắn tên riêng cho từng biến thể |
| KH-02 kiểm hồ sơ nghi trùng | p95 tăng dần theo số hồ sơ mới |
| Không có cache cho các API này | Mọi request vào DB, theo dõi Hikari pending |
