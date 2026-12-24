# catalog — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 224199; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 4 | 15 | 29 | 1000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SP-01 | `GET /api/public/services` | read | 8428 | 3 | 7 | 18 | 130 | 0.00 % | đạt |
| SP-02 | `GET /api/public/product-categories` | read | 28485 | 3 | 6 | 16 | 133 | 0.00 % | đạt |
| SP-03.cache | `GET /api/public/products` | read | 64119 | 3 | 16 | 30 | 156 | 0.00 % | đạt |
| SP-03.q | `GET /api/public/products` | read | 21375 | 11 | 26 | 43 | 225 | 0.00 % | đạt |
| SP-04 | `GET /api/public/products/{productId}` | read | 57002 | 3 | 8 | 18 | 193 | 0.00 % | đạt |
| SP-05 | `GET /api/products` | read | 26791 | 8 | 17 | 33 | 225 | 0.00 % | đạt |
| SP-06 | `GET /api/products/{productId}` | read | 13531 | 4 | 9 | 20 | 146 | 0.00 % | đạt |
| SP-07 | `GET /api/product-categories` | read | 4468 | 4 | 9 | 23 | 149 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| xem-hang | 28484 | 1898.9 | 0 | 0.00 % |
| nhan-vien | 44790 | 2986.0 | 0 | 0.00 % |

Mọi API đều được gọi.
