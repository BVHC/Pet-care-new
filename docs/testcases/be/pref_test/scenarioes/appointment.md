# appointment — 6 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo đặt / đổi / hủy lịch khi 100 người cùng thao tác ở một chi nhánh, nơi hệ thống khóa theo chi nhánh.

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Status | Vì sao chọn |
|---|---|---|---|---|---|
| LH-01 | `GET /api/branches/{branchId}/available-slots` | Khách, lễ tân | read | 200 | Gọi nhiều lần trong một lần đặt |
| LH-02 | `POST /api/appointments` | Khách, lễ tân | write | 201 | Đầu vào của luồng khám |
| LH-03 | `GET /api/appointments` | Khách, lễ tân, quản lý | read | 200 | Lịch của tôi, lịch hôm nay của quầy |
| LH-04 | `GET /api/appointments/{appointmentId}` | Khách, nhân viên | read | 200 | Mở chi tiết |
| LH-05 | `POST /api/appointments/{appointmentId}/reschedule` | Khách | write | 200 | Đổi giờ |
| LH-06 | `POST /api/appointments/{appointmentId}/cancel` | Khách | write | 200 | Hủy lịch |

## 2. Luồng

**Luồng A — khách, 350 VU** (`kh0001`–`kh0350`):

| Bước | Gọi | Nội dung |
|---|---|---|
| 1 | LH-01 × 2 | Dịch vụ khám, hai ngày khác nhau trong khoảng hôm nay + 2 đến + 29 |
| 2 | LH-02 | `{petId, branchId, serviceId, slotDate, slotStart}`, khung lấy từ bước 1 |
| 3 | LH-04 | Lịch vừa đặt |
| 4 | LH-03 | `page=0, size=20` |
| 5 | LH-05 | 50 % số lượt: chuyển sang khung khác, vẫn ≥ hôm nay + 2 |
| 6 | LH-06 | Luôn hủy, trả chỗ cho lượt sau |

**Luồng B — quầy, 150 VU** (lễ tân 80 %, quản lý 20 %): LH-03 theo `date` hôm nay hoặc ngày mai 55 %, LH-04 25 %, LH-01 20 % (chỉ lễ tân).

## 3. Dữ liệu và va chạm

- Mỗi VU chỉ đặt cho thú của mình, luân phiên 3 con. Một thú tối đa 2 lịch đang chờ và không có 2 lịch cùng nhóm trong một ngày (BR-LH-05); bước 6 luôn hủy nên không chạm trần.
- Ngày hẹn từ hôm nay + 2: đổi lịch cần trước giờ hẹn 12 giờ (BR-LH-06), hủy sát giờ bị tính vi phạm và 3 lần vi phạm thì bị hạn chế đặt online (BR-LH-09).
- Quota 1 000 / khung nên không hết chỗ. Bài này đo khóa, không đo tình huống hết chỗ.
- Nếu bước 5 hoặc 6 lỗi, ghi luồng hỏng và lượt sau dùng thú khác.
- Lễ tân không đặt hộ trong bài này. LH-02 của lễ tân đi cùng đường khóa nên không cho thêm thông tin.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| LH-02 và LH-05 khóa dòng chi nhánh, nên ở mỗi chi nhánh các lượt đặt xếp hàng | p95 ghi tăng, số phiên Postgres chờ khóa tăng trong khi CPU chưa đầy |
| Dịch vụ khám còn đụng `medical_records` và `care_tasks` khi đặt | LH-02 chậm hơn LH-05 |
| Dòng lịch đã hủy tích lũy | LH-03 của khách tăng dần theo thời gian; so 5 phút đầu với 5 phút cuối |
