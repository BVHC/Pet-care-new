# shop — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 365; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 12 | 19 | 25 | 1000 |
| write | 17 | 36 | 42 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 34 | 10 | 12 | 13 | 13 | 0.00 % | đúng status |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 71 | 16 | 22 | 40 | 42 | 0.00 % | đúng status |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 30 | 16 | 22 | 26 | 28 | 0.00 % | đúng status |
| SH-04 | `GET /api/me/online-orders/quote` | read | 30 | 12 | 18 | 22 | 22 | 0.00 % | đúng status |
| SH-05 | `POST /api/me/online-orders` | write | 30 | 31 | 41 | 90 | 109 | 0.00 % | đúng status |
| SH-06 | `GET /api/me/online-orders` | read | 36 | 13 | 16 | 28 | 34 | 0.00 % | đúng status |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 9 | 19 | 28 | 31 | 31 | 0.00 % | đúng status |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 21 | 15 | 17 | 23 | 24 | 0.00 % | đúng status |
| SH-09 | `GET /api/online-orders` | read | 20 | 11 | 15 | 18 | 18 | 0.00 % | đúng status |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 21 | 31 | 39 | 71 | 79 | 0.00 % | đúng status |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 21 | 14 | 17 | 18 | 18 | 0.00 % | đúng status |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 21 | 18 | 22 | 24 | 25 | 0.00 % | đúng status |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 21 | 14 | 17 | 18 | 19 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 30 | – | 0 | 0.00 % |
| xem | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
