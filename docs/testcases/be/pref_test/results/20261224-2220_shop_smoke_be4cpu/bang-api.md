# shop — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 363; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 16 | 35 | 79 | 1000 |
| write | 22 | 58 | 79 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 38 | 13 | 26 | 45 | 55 | 0.00 % | đúng status |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 61 | 22 | 38 | 57 | 76 | 0.00 % | đúng status |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 30 | 23 | 39 | 43 | 44 | 0.00 % | đúng status |
| SH-04 | `GET /api/me/online-orders/quote` | read | 30 | 16 | 27 | 269 | 366 | 0.00 % | đúng status |
| SH-05 | `POST /api/me/online-orders` | write | 30 | 40 | 68 | 108 | 123 | 0.00 % | đúng status |
| SH-06 | `GET /api/me/online-orders` | read | 36 | 18 | 30 | 78 | 103 | 0.00 % | đúng status |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 7 | 30 | 65 | 77 | 80 | 0.00 % | đúng status |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 23 | 17 | 27 | 35 | 37 | 0.00 % | đúng status |
| SH-09 | `GET /api/online-orders` | read | 16 | 14 | 33 | 36 | 37 | 0.00 % | đúng status |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 23 | 40 | 72 | 122 | 135 | 0.00 % | đúng status |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 23 | 17 | 24 | 34 | 36 | 0.00 % | đúng status |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 23 | 22 | 33 | 50 | 55 | 0.00 % | đúng status |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 23 | 16 | 25 | 29 | 30 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 30 | – | 0 | 0.00 % |
| xem | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
