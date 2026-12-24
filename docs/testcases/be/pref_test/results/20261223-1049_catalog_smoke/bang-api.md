# catalog — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 223; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 12 | 28 | 47 | 1000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SP-01 | `GET /api/public/services` | read | 13 | 13 | 56 | 103 | 115 | 0.00 % | đúng status |
| SP-02 | `GET /api/public/product-categories` | read | 30 | 5 | 8 | 33 | 43 | 0.00 % | đúng status |
| SP-03.cache | `GET /api/public/products` | read | 63 | 7 | 28 | 71 | 109 | 0.00 % | đúng status |
| SP-03.q | `GET /api/public/products` | read | 27 | 19 | 28 | 31 | 32 | 0.00 % | đúng status |
| SP-04 | `GET /api/public/products/{productId}` | read | 60 | 12 | 16 | 24 | 28 | 0.00 % | đúng status |
| SP-05 | `GET /api/products` | read | 13 | 14 | 33 | 39 | 40 | 0.00 % | đúng status |
| SP-06 | `GET /api/products/{productId}` | read | 14 | 9 | 12 | 14 | 14 | 0.00 % | đúng status |
| SP-07 | `GET /api/product-categories` | read | 3 | 10 | 13 | 14 | 14 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| xem-hang | 30 | – | 0 | 0.00 % |
| nhan-vien | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
