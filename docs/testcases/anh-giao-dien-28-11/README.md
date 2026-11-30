# Ảnh giao diện chụp ngày 28/11/2026 (mục 5.2 của báo cáo)

Chụp bằng Playwright (Chrome) trên bản chạy thật: backend 8081 (Docker, DB demo 5433), frontend 5173, màn 1280x800, độ nét x2, giao diện sáng. Script: `D:/Do-an/.c2-tmp/t86/shots/chup.mjs`, `chup2.mjs`, `chup3.mjs`, `chat.mjs`.
Script chặn mọi request ghi, trừ đăng nhập, làm mới token và các lần ghi được duyệt riêng (nhật ký bên dưới).

## Danh sách ảnh (theo thứ tự Hình 5.n trong báo cáo)

| Hình | Tệp | Tài khoản | Ghi chú |
|---|---|---|---|
| 5.1 | `hinh-5-01-dang-nhap.png` | không đăng nhập |  |
| 5.2 | `hinh-5-02-dang-ky.png` | không đăng nhập |  |
| 5.3 | `hinh-5-03-trang-chu.png` | không đăng nhập |  |
| 5.4 | `hinh-5-23-dich-vu-khach.png` | không đăng nhập |  |
| 5.5 | `hinh-5-24-chi-nhanh.png` | không đăng nhập |  |
| 5.6 | `hinh-5-06-cua-hang.png` | không đăng nhập |  |
| 5.7 | `hinh-5-25-chi-tiet-san-pham.png` | không đăng nhập |  |
| 5.8 | `hinh-5-04-dat-lich.png` | minh.anh@khach.petcare.local | đã cuộn tới khối Thông tin đặt lịch |
| 5.9 | `hinh-5-27-lich-hen-cua-toi.png` | minh.anh@khach.petcare.local |  |
| 5.10 | `hinh-5-05-ho-so-thu-cung.png` | minh.anh@khach.petcare.local | thú đã đổi tên từ "Bông [TEST P6]" và "dd" (xem nhật ký ghi DB) |
| 5.11 | `hinh-5-07-luu-tru.png` | minh.anh@khach.petcare.local |  |
| 5.12 | `hinh-5-28-luu-tru-cua-toi.png` | minh.anh@khach.petcare.local |  |
| 5.13 | `hinh-5-29-don-hang-cua-toi.png` | minh.anh@khach.petcare.local |  |
| 5.14 | `hinh-5-08-chatbot-tra-loi.png` | minh.anh@khach.petcare.local | gọi thật /api/me/ai/chat, kết quả ANSWERED |
| 5.15 | `hinh-5-09-chatbot-tu-choi.png` | minh.anh@khach.petcare.local | gọi thật /api/me/ai/chat, kết quả MEDICAL_REFUSAL |
| 5.16 | `hinh-5-10-goi-y.png` | minh.anh@khach.petcare.local | ảnh dịch vụ là biểu tượng thay thế vì chưa có ảnh |
| 5.17 | `hinh-5-11b-hang-cho-le-tan.png` | mai.le@petcare.local | lượt TN-2610-00007 đang chờ từ 30/10 |
| 5.18 | `hinh-5-11-tiep-nhan-cho-thu.png` | mai.le@petcare.local | chưa mở ca thu ngân (ngoài giờ mở cửa) |
| 5.19 | `hinh-5-12-thu-tien.png` | mai.le@petcare.local |  |
| 5.20 | `hinh-5-13-luu-tru-quay.png` | mai.le@petcare.local |  |
| 5.21 | `hinh-5-14b-phong-kham-hang-cho.png` | hang.dang@petcare.local | chưa gọi lượt vào khám vì không được phép ghi DB lần này |
| 5.22 | `hinh-5-31-suc-khoe-thu-nhan-vien.png` | hang.dang@petcare.local | khách Lê Thị Hoa, SĐT 0905111222 là dữ liệu mẫu |
| 5.23 | `hinh-5-17-tham-my.png` | tai.bui@petcare.local | bảng đang trống vì chưa có lượt thẩm mỹ; thay ảnh khi có dữ liệu |
| 5.24 | `hinh-5-18-nhap-kho.png` | hung.tran@petcare.local |  |
| 5.25 | `hinh-5-19-dich-vu.png` | ha.nguyen@petcare.local |  |
| 5.26 | `hinh-5-20-bao-cao.png` | ha.nguyen@petcare.local |  |
| 5.27 | `hinh-5-21-tri-thuc-chatbot.png` | ha.nguyen@petcare.local |  |
| 5.28 | `hinh-5-22-cau-hinh.png` | admin@petcare.local |  |

## Chú thích dùng trong báo cáo

- Hình 5.1. Giao diện đăng nhập (khách vãng lai và khách hàng, UC03)
- Hình 5.2. Giao diện đăng ký tài khoản (khách vãng lai, UC01)
- Hình 5.3. Giao diện trang chủ (khách vãng lai)
- Hình 5.4. Giao diện danh sách dịch vụ và giá niêm yết (khách vãng lai, UC15)
- Hình 5.5. Giao diện thông tin chi nhánh, giờ làm việc và bác sĩ (khách vãng lai, UC15)
- Hình 5.6. Giao diện cửa hàng, lọc theo danh mục Phụ kiện (khách vãng lai, UC62)
- Hình 5.7. Giao diện chi tiết sản phẩm (khách vãng lai, UC62)
- Hình 5.8. Giao diện đặt lịch hẹn: chọn thú cưng, chi nhánh và dịch vụ (khách hàng, UC39)
- Hình 5.9. Giao diện danh sách lịch hẹn của khách, có đổi giờ và hủy lịch (khách hàng, UC39)
- Hình 5.10. Giao diện hồ sơ thú cưng (khách hàng, UC24)
- Hình 5.11. Giao diện đặt chỗ lưu trú theo loại chuồng (khách hàng, UC58)
- Hình 5.12. Giao diện danh sách lưu trú của khách (khách hàng, UC58)
- Hình 5.13. Giao diện danh sách đơn hàng online của khách (khách hàng, UC62)
- Hình 5.14. Giao diện chatbot trả lời câu hỏi "Mèo con nên cho ăn mấy bữa một ngày?" kèm tài liệu liên quan (khách hàng, UC90)
- Hình 5.15. Giao diện chatbot từ chối câu hỏi về liều thuốc và gợi ý đặt lịch khám (khách hàng, UC90)
- Hình 5.16. Giao diện gợi ý dịch vụ thẩm mỹ theo từng thú cưng (khách hàng, UC92)
- Hình 5.17. Giao diện quầy lễ tân, tab Hàng chờ (lễ tân, UC44)
- Hình 5.18. Giao diện quầy lễ tân, tab Chờ thu (lễ tân, UC70)
- Hình 5.19. Giao diện danh sách Order tại quầy (lễ tân, UC66)
- Hình 5.20. Giao diện quản lý lưu trú tại chi nhánh (lễ tân, UC59)
- Hình 5.21. Giao diện phòng khám, hàng chờ của bác sĩ (bác sĩ thú y, UC46, UC48)
- Hình 5.22. Giao diện hồ sơ sức khỏe của thú cưng: bệnh án đã chốt và đơn thuốc (bác sĩ thú y, UC53)
- Hình 5.23. Giao diện khu grooming, chưa có lượt thẩm mỹ trong ngày chụp (nhân viên chăm sóc, UC52)
- Hình 5.24. Giao diện kho hàng, danh sách phiếu nhập (quản lý chi nhánh, UC74)
- Hình 5.25. Giao diện quản lý dịch vụ và loại chuồng (quản lý chuỗi, UC30)
- Hình 5.26. Giao diện báo cáo doanh thu theo chi nhánh (quản lý chuỗi, UC89)
- Hình 5.27. Giao diện quản lý tri thức của chatbot (quản lý chuỗi, UC93)
- Hình 5.28. Giao diện tham số hệ thống (quản trị hệ thống, UC10)

## Các lần ghi lên DB demo trong phiên chụp (đã được Hiến duyệt)

- Đổi tên thú của khách minh.anh@khach.petcare.local qua giao diện, mỗi lần một PATCH chỉ có trường `name`: thú #10 "Bông [TEST P6]" thành "Bông"; thú #17 "dd" thành "Cốm".
- Chatbot, `POST /api/me/ai/chat` bốn lượt: câu "mèo con ăn mấy bữa một ngày" ba lần (hai lần đầu chụp chưa đẹp nên chụp lại), câu hỏi liều thuốc một lần: ghi vào `ai_chat_logs`, dùng hạn mức khóa Gemini gói miễn phí.
- Mọi lần đăng nhập thêm dòng vào `sessions` và `audit_logs`.
- KHÔNG làm: gọi lượt khám TN-2610-00007 (bị chặn khi chạy, chờ Hiến quyết), tiếp nhận khách, mở ca thu ngân.

Nhật ký chi tiết: `D:/Do-an/.c2-tmp/t86/shots/nhat-ky-ghi-db.log`.
