# ADR-0180: `GET /visits` có phân trang tùy chọn

- **Trạng thái:** Proposed (23/12/2026)
- **Liên quan:** ADR-0060 (hàng đợi), BR-TN-04.
- **Triển khai:** `VisitQueueService.listQueuePage`, `QueueOrder.sorted`, `VisitController.listQueue`, `CorsConfig`.
- **Test:** `VisitQueueIT`, `VisitQueueCountIT`, `VisitQueueServiceTest`.

## Bối cảnh

Đo 500 VU ngày 23/12/2026: `GET /visits?date=` đọc trung bình khoảng 1.130 lượt mỗi lần gọi (`docs/testcases/be/pref_test/results/kiem-gia-thuyet-visit-shop.md`).

## Quyết định

`GET /visits` thêm `page` / `size` tùy chọn. Có gửi: `data` là một trang, tổng ở header `X-Total-Count`, DB sắp theo BR-TN-04. Không gửi: trả hết như cũ, vì quầy lễ tân và `CheckInDialog` cần đủ hàng đợi. Đây là ngoại lệ của quy ước `PageResponse`, để không làm hỏng FE hiện tại.

## Phương án đã thử và gỡ bỏ

Lấy mã lượt khám, đơn, đơn online, giao dịch online từ sequence thay cho `document_counters`. Đã cài và đo cùng lô: hết chờ khóa nhưng hai module vẫn trượt ngưỡng (`docs/testcases/be/pref_test/results/do-lai-sau-sua-visit-shop.md`). Đã gỡ ngày 23/12/2026; mã vẫn liên tục theo tháng như ADR-0043, 0058.

## Hệ quả

- **FE-1:** danh sách theo ngày chỉ nhẹ đi khi màn hình gửi `page` / `size`. Dashboard chỉ cần đếm thì gọi `size=1` rồi đọc `X-Total-Count`.
