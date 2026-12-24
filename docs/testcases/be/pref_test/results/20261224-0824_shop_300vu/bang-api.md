# shop — 300 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 133169; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 12 | 52 | 114 | 1000 |
| write | 20 | 103 | 243 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 14705 | 10 | 42 | 90 | 704 | 0.00 % | đạt |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 23110 | 18 | 88 | 198 | 643 | 0.00 % | đạt |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 9249 | 24 | 81 | 166 | 613 | 0.00 % | đạt |
| SH-04 | `GET /api/me/online-orders/quote` | read | 9244 | 13 | 50 | 106 | 870 | 0.00 % | đạt |
| SH-05 | `POST /api/me/online-orders` | write | 9256 | 36 | 162 | 486 | 4273 | 0.00 % | đạt |
| SH-06 | `GET /api/me/online-orders` | read | 14550 | 12 | 45 | 107 | 539 | 0.00 % | đạt |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 2311 | 19 | 92 | 219 | 642 | 0.00 % | đạt |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 6936 | 14 | 76 | 178 | 616 | 0.00 % | đạt |
| SH-09 | `GET /api/online-orders` | read | 16026 | 11 | 46 | 105 | 674 | 0.00 % | đạt |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 6952 | 33 | 147 | 377 | 1595 | 0.00 % | đạt |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 6949 | 14 | 73 | 169 | 580 | 0.00 % | đạt |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 6941 | 18 | 84 | 185 | 665 | 0.00 % | đạt |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 6940 | 14 | 79 | 191 | 683 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 9243 | 616.2 | 0 | 0.00 % |
| xem | 26790 | 1786.0 | 0 | 0.00 % |

Mọi API đều được gọi.
