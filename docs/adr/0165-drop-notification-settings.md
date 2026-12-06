# ADR-0165: Bỏ cài đặt nhận thông báo (UC88 phần cài đặt, care-v1 #9–10)

- **Trạng thái:** Accepted (BE-1, 2/12/2026)
- **Liên quan:** `docs/01-business-operations.md` UC88; `docs/02-business-rules.md` BR-TB-01…06, BR-LH-12; `docs/api/care-v1` (A1, A2, Q1); ADR-0056 (ST03 không đọc cài đặt), ADR-0082 (ST04); nợ D025 (đóng ở ADR này).
- **Triển khai:** chỉ sửa tài liệu. Hợp đồng `care-v1` bỏ hai endpoint `GET` / `PUT /api/me/notification-settings` cùng hai schema `NotificationSettings`, `ChannelToggle` (generator `m_care.py`, tổng hợp đồng còn 332 operation). BE chưa từng cài hai endpoint này nên không đổi code BE, parity giữ 248. Không có migration.

## Bối cảnh

UC88 ghi khách (A02) được "cài đặt nhận thông báo". Spec không nói cài đặt gồm những gì: `01`, `02`, `04` không mô tả, ERD chỉ có cột `accounts.notification_settings` (JSONB, `'{}'`). Hợp đồng `care-v1` tự đề xuất bật / tắt 3 loại nhắc (lịch hẹn, tái chủng, tái khám) × 2 kênh (A1), còn câu hỏi Q1 chờ PO từ 14/10. BE chưa cài, nợ D025 mở từ đó. Trong lúc ấy ST03 (nhắc lịch hẹn) và ST04 (nhắc tái chủng / tái khám) đã chạy mà không đọc cài đặt. FE đã có màn `SettingsPage` gọi hai endpoint này, nhưng màn đó lỗi khi chạy với BE thật.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| N1 | **Bỏ phần cài đặt của UC88.** UC88 chỉ còn "Xem thông báo" (care-v1 #5–8) | Nhắc lịch hẹn, tái chủng, tái khám là một phần dịch vụ của phòng khám, không phải thông báo tiếp thị cần cho khách tắt |
| N2 | Mọi nhắc gửi theo kênh của BR-TB-02 như hiện nay; email bảo mật (OTP, mật khẩu, đổi email, khóa tạm) luôn gửi | Đúng với hành vi đang chạy của ST03, ST04 và các mẫu bảo mật |
| N3 | Giữ cột `accounts.notification_settings` trong schema, không viết migration xóa; entity vẫn map nhưng không dùng | Xóa cột là đổi schema mà không mang lại gì; để ngỏ nếu sau này cần lại |
| N4 | Đóng D025 với trạng thái "Bỏ", không trả | Không còn tính năng để cài |
| N5 | FE-1 ẩn màn cài đặt và bỏ `getSettings` / `updateSettings`, mock `/me/notification-settings` (ghi ở "Nợ FE", `frontend-notes.md`) | Màn hiện gọi endpoint không tồn tại ở BE thật |

### Phương án đã cân nhắc

| Phương án | Được | Mất |
|---|---|---|
| Cài theo A1: 3 loại × 2 kênh, ST03 / ST04 lọc trước khi `enqueue`, endpoint đặt ở identity | Khớp màn FE đã làm | Thêm interface `identity.api`, sửa hai job và IT; vẫn phải chốt Q1 |
| Lọc tập trung trong `NotificationApi.enqueue` | Một chỗ, phủ cả thông báo của BE-2 | Care phải phân loại từng mẫu (bảo mật / nhắc); quên phân loại thì sai lặng lẽ |
| Một công tắc "nhận nhắc qua email" | Ít mã | Lệch màn FE đã làm |
| **Bỏ (chọn)** | Không đổi code BE; đóng nợ; spec gọn | Khách không tự dừng được nhắc; màn FE đã làm thành thừa |

## Hệ quả

- Khách có tài khoản luôn nhận nhắc qua email và trong ứng dụng. Muốn dừng thì tự xử lý ngoài hệ thống (ví dụ lọc thư); hồ sơ tại quầy dừng email bằng cách lễ tân xóa email trong hồ sơ.
- Không có Care Task thay thế cho việc "tắt nhắc" (A2 hết ý nghĩa).
- Số endpoint của `care-v1` giảm từ 10 xuống 8; các số #1–8 giữ nguyên.
