# catalog — 7 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo trang sản phẩm công khai với 1 000 sản phẩm, tách rõ phần có cache và phần không cache.

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Cache | Status | Vì sao chọn |
|---|---|---|---|---|---|---|
| SP-01 | `GET /api/public/services` | Không đăng nhập | read | Có | 200 | Trang dịch vụ, bước đầu của đặt lịch |
| SP-02 | `GET /api/public/product-categories` | Không đăng nhập | read | Có | 200 | Thanh lọc của cửa hàng |
| SP-03 | `GET /api/public/products` | Không đăng nhập | read | Có, trừ khi có `q` | 200 | Trang được xem nhiều nhất của shop |
| SP-04 | `GET /api/public/products/{productId}` | Không đăng nhập | read | Có | 200 | Trang chi tiết |
| SP-05 | `GET /api/products` | Nhân viên | read | Không | 200 | Chọn hàng khi bán tại quầy |
| SP-06 | `GET /api/products/{productId}` | Nhân viên | read | Không | 200 | Xem giá, đơn vị |
| SP-07 | `GET /api/product-categories` | Nhân viên | read | Không | 200 | Bộ lọc màn sản phẩm |

## 2. Luồng

**Luồng A — khách xem hàng, 400 VU, không token:**

1. SP-02, rồi SP-01 (30 % số lượt, một nửa kèm `branchId`).
2. SP-03 × 3, `size=20`:
   - 55 %: theo trang, `page` 0–9 nhưng dồn vào trang 0–2.
   - 20 %: kèm `categoryId`.
   - 25 %: có `q` ("Pate", "Hạt", "Sữa tắm", "Vòng cổ").
3. SP-04 × 2: 80 % vào 50 sản phẩm bán chạy, 20 % vào phần còn lại.

**Luồng B — nhân viên, 100 VU:** SP-05 60 % (`page` 0–9, một nửa kèm `q`, `retailOnly=true`), SP-06 30 %, SP-07 10 %.

## 3. Dữ liệu và va chạm

- Chỉ đọc nên VU không va nhau.
- SP-04 chỉ dùng hàng thường. Thuốc kê đơn hoặc sản phẩm ngừng bán trả 404.
- Gắn tên riêng cho `SP-03 (cache)` và `SP-03 (q)`: gộp lại thì p95 không nói lên điều gì.
- Phút khởi động làm nóng cache. Bản cache hết hạn sau 3 phút nên trong 15 phút vẫn có khoảng 5 lần nạp lại.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| Tìm `q` không qua cache | p95 của `SP-03 (q)` cao hơn hẳn `SP-03 (cache)` |
| Nhiều request cùng nạp lại khi cache hết hạn | Đỉnh độ trễ lặp lại mỗi 3 phút |
| Redis chậm hoặc breaker mở (ADR-0179) | Tỉ lệ cache trúng giảm, số câu SQL tăng |

Đây là module có khả năng đạt ngưỡng cao nhất. Nếu trượt, xem CPU và tỉ lệ cache trúng trước khi xem câu SQL.
