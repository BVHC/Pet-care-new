# identity — 7 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo chi phí đăng nhập (BCrypt) và tra phiên khi 500 người vào hệ thống liên tục.

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Status | Vì sao chọn |
|---|---|---|---|---|---|
| ID-01 | `POST /api/auth/login` | Khách | auth | 200 | Cửa vào của mọi người dùng, tốn CPU nhất |
| ID-02 | `POST /api/auth/refresh` | Khách | auth | 200 | FE gọi định kỳ khi token sắp hết hạn |
| ID-03 | `POST /api/auth/logout` | Khách | auth | 204 | Đóng phiên, làm mới cache phiên |
| ID-04 | `GET /api/me` | Khách, nhân viên | read | 200 | Gọi khi mở ứng dụng |
| ID-05 | `GET /api/public/vets` | Không đăng nhập | read | 200 | Trang giới thiệu bác sĩ |
| ID-06 | `GET /api/staff` | Quản lý chi nhánh | read | 200 | Màn quản lý nhân viên |
| ID-07 | `GET /api/staff/assignable` | Lễ tân | read | 200 | Gọi mỗi lần phân công lượt khám |

## 2. Luồng

**Luồng A — khách, 400 VU.** Mỗi VU một tài khoản `kh0001`–`kh0400`.

| Bước | Gọi | Ghi chú |
|---|---|---|
| 1 | ID-01 | `{email, password}` |
| 2 | ID-04 × 5, ID-05 × 3 | Xen kẽ, `branchId` ngẫu nhiên cho ID-05 |
| 3 | ID-02 | Dùng refresh token của bước 1, thay cả hai token |
| 4 | ID-04 × 3 | Bằng token mới |
| 5 | ID-03 | Kết thúc phiên, quay lại bước 1 |

**Luồng B — nhân viên, 100 VU.** Dùng token tạo trước, chọn ngẫu nhiên: ID-07 40 % (`role=VET`), ID-06 35 % (`page` 0–1, `size=20`, một phần có `q`), ID-04 25 %. ID-06 dùng token quản lý, ID-07 dùng token lễ tân.

Mỗi lượt luồng A có 14 request nên đăng nhập chiếm khoảng 7 %. Không tăng tỉ lệ này: đăng nhập liên tục sẽ biến bài đo thành bài đo BCrypt.

## 3. Dữ liệu và va chạm

- Mỗi VU một tài khoản, nên không hai VU nào dùng chung refresh token (ADR-0091).
- Mật khẩu luôn đúng. Nhập sai nhiều lần sẽ khóa tạm tài khoản và làm hỏng lần đo.
- Rate limit phải tắt, nếu không login bị 429 từ lượt thứ 31 trong một phút.

## 4. Tiêu chí và điểm nghẽn dự đoán

Đọc theo ngưỡng đọc; ID-01, ID-02, ID-03 theo ngưỡng ghi.

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| BCrypt chiếm CPU ở ID-01 | CPU backend gần trần, mọi API chậm theo. Lần đo 13/12 login có p95 khoảng 8 giây |
| Ghi phiên và audit khi đăng nhập | Hikari pending tăng cùng lúc với login |
| Làm mới cache phiên sau refresh / logout | Tỉ lệ cache trượt, thời gian lệnh Redis |

ID-01 có khả năng trượt ngưỡng 2 000 ms. Báo riêng p95 của ID-01 để không che các API còn lại.
