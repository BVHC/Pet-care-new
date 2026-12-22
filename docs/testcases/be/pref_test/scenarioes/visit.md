# visit — 14 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo trọn luồng khám / tiêm từ tiếp nhận đến hoàn tất. Đây là luồng ghi dài nhất và quan trọng nhất của phòng khám.

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Status | Vì sao chọn |
|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | Lễ tân | write | 201 | Tiếp nhận, mở Order |
| KB-02 | `GET /api/visits` | Nhân viên | read | 200 | Bảng hàng đợi, làm mới liên tục |
| KB-03 | `GET /api/visits/{visitId}` | Nhân viên | read | 200 | Mở lượt khám |
| KB-04 | `POST /api/visits/{visitId}/assign` | Lễ tân | write | 200 | Phân công bác sĩ |
| KB-05 | `POST /api/visits/{visitId}/call` | Bác sĩ | write | 200 | Gọi vào khám |
| KB-06 | `GET /api/me/queue` | Bác sĩ | read | 200 | Hàng đợi của bác sĩ |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | Bác sĩ | read | 200 | Mở bệnh án |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | Bác sĩ | write | 200 | Lưu bệnh án |
| KB-09 | `POST /api/visits/{visitId}/weight` | Bác sĩ | write | 201 | Cân khi khám |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | Bác sĩ | write | 201 | Kê đơn |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | Bác sĩ | read | 200 | Gợi ý mũi tiêm |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | Bác sĩ | write | 201 | Ghi mũi tiêm, trừ kho ngay |
| KB-13 | `POST /api/visits/{visitId}/complete` | Bác sĩ | write | 200 | Hoàn tất, Order chờ thu |
| KB-14 | `GET /api/pets/{petId}/health-record` | Bác sĩ, khách | read | 200 | Xem lịch sử bệnh |

## 2. Luồng

**Luồng A — khám trọn vẹn, 350 VU.** Mỗi VU đóng vai cả khách, lễ tân và bác sĩ của một lượt.

| Bước | Gọi | Nội dung |
|---|---|---|
| 0 | `POST /api/me/pets` (**support**) | Mỗi lượt một thú chó mới, 2 tuổi |
| 1 | KB-01 | Khách không hẹn: `{petId, serviceId}`; dịch vụ tiêm 40 %, khám 60 % |
| 2 | KB-04 | `{assigneeId}` là bác sĩ cùng chi nhánh |
| 3 | KB-06, KB-05 | Bác sĩ xem hàng đợi rồi gọi |
| 4 | KB-03, KB-07 | Mở lượt và bệnh án |
| 5 | KB-09 | `{weightKg}` 3–20 |
| 6a (khám) | KB-08, KB-10 | Có `diagnosis`; kê một thuốc, số lượng 2 |
| 6b (tiêm) | KB-11, KB-12, KB-08 | Dùng phác đồ và sản phẩm do KB-11 gợi ý |
| 7 | KB-13 | Hoàn tất |

**Luồng B — chỉ xem, 150 VU:** KB-02 45 %, KB-06 20 %, KB-14 25 % (thú có lịch sử), KB-03 10 %. KB-02 dùng lễ tân và quản lý, gồm 70 % không tham số (chỉ lượt chưa xong) và 30 % `date` hôm nay.

## 3. Dữ liệu và va chạm

- Dùng đường khách không hẹn để kịch bản không phụ thuộc cửa sổ check-in 30 phút. Đặt lịch đã đo ở module appointment.
- Thú mới mỗi lượt để KB-11 luôn gợi ý mũi 1 và mọi lượt đi cùng một đường xử lý (BR-KB-04).
- Bác sĩ phải online mới gán được không cảnh báo (BR-TN-06). Token 720 phút giữ họ online suốt lần đo.
- Mỗi bác sĩ gánh khoảng 12 lượt cùng lúc, nhiều hơn thực tế. KB-06 vì thế trả danh sách dài hơn bình thường.
- Lượt đã hoàn tất để lại Order chờ thu, không thu trong bài này. ST13 chỉ báo cáo các Order này lúc 23:50.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| Mã lượt khám và mã Order lấy từ một bộ đếm chung toàn chuỗi (`document_counters`) | KB-01 chậm dần, chờ khóa trên bảng này |
| KB-12 trừ kho theo lô: 10 vaccine, 5 loại, nên 28 VU / chi nhánh dồn vào ít lô | KB-12 chậm hơn KB-10 |
| `GET /api/visits?date=` trả cả lượt đã xong và **không phân trang** | Kích thước phản hồi và p95 tăng liên tục trong 15 phút. Gắn tên riêng cho biến thể này |
| Nhiều câu SQL trong một transaction dài (KB-01, KB-13) | Hikari pending > 0 khi CPU chưa đầy |

Báo thêm **số lượt khám hoàn tất / phút** và tỉ lệ luồng hỏng.
