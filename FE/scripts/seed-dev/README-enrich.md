# Seed làm giàu dữ liệu demo (24/11/2026)

Sáu script chạy SAU seed nền (`cli.ts`) và seed giai đoạn 2 (`cli-phase2.ts`), đều qua HTTP API của BE, **chạy lại được** (lần hai ghi 0), tự kiểm số đếm cuối. Chúng bổ sung cho `README.md` và `README-phase2.md`, không thay thế.

```
cd FE
export SEED_API_URL=http://localhost:8083     # BE chạy cổng nào thì đặt cổng đó
npx vite-node scripts/seed-dev/cli-catalog.ts       # 126 sản phẩm, 5 danh mục, 7 nhà cung cấp, 11 phiếu nhập, tồn tối thiểu, 3 phiếu điều chỉnh
npx vite-node scripts/seed-dev/cli-customers.ts     # 30 khách, 55 thú (lễ tân tạo)
npx vite-node scripts/seed-dev/cli-content.ts       # 14 bài viết (10 xuất bản, 2 nháp, 2 ẩn), 10 dịch vụ, bật cho chi nhánh 1
npx vite-node scripts/seed-dev/cli-workforce.ts     # ca, đăng ký tuần, phân ca, yêu cầu nghỉ / đổi ca, vắng, hủy (cần V60, V61)
npx vite-node scripts/seed-dev/cli-appointments.ts  # ~70 lịch hẹn 1–10 ngày tới (cần khách + dịch vụ), 7 đã hủy
npx vite-node scripts/seed-dev/cli-boarding.ts      # 7 chuồng, ~40 đặt chỗ lưu trú (cần khách + dịch vụ chuồng mới)
npx vite-node scripts/seed-dev/cli-images.ts        # ảnh thật cho sản phẩm (Open Pet Food Facts cho đồ ăn, Wikimedia Commons cho đồ dùng), cần mạng, ~10 phút
```

`cli-images.ts` lưu ảnh ở `FE/public/products/` (nằm TRONG git) kèm `SOURCES.md` ghi nguồn và giấy phép từng ảnh, rồi PATCH `imageUrl` qua API. Ảnh khớp LOẠI hàng chứ không đúng mẫu; sản phẩm không tìm được ảnh phù hợp giữ ảnh danh mục.

Thứ tự trên là thứ tự phụ thuộc: `cli-appointments` và `cli-boarding` cần thú của `cli-customers` và dịch vụ của `cli-content`.

- Dữ liệu sản phẩm nằm ở `data-catalog.ts`. Thêm sản phẩm rồi chạy lại: tạo sản phẩm mới nhưng KHÔNG nhập kho cho nó (phiếu nhập khóa theo thẻ `[seed-catalog:…]`); muốn có tồn thì thêm phiếu mới với thẻ mới.
- Tắt cron trước khi seed (BE tạm): `SPRING_APPLICATION_JSON='{"app":{"jobs":{"<job>":{"cron":"-"}}}}'` cho mọi job trong `application.yml` (xem `.c2-tmp/t66b-nocron.json`), để seed không bị job hủy đơn, gửi mail… chen vào.
- Cả thư mục `FE/scripts/` bị `.gitignore`: các script này chỉ nằm trên máy này. Người khác nhận DB qua `BE/scripts/demo-db/petcare_demo.dump`.
- Mã thoát: 0 xong và khớp kỳ vọng; 1 lỗi giữa chừng (chạy lại để làm tiếp); 2 từ chối (cli-customers: SĐT thuộc hồ sơ khác); 3 xong nhưng số đếm khác kỳ vọng (dữ liệu bị sửa tay).
