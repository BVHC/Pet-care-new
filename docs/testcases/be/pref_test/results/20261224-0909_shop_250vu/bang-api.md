# shop — 250 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 111315; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 11 | 40 | 78 | 1000 |
| write | 17 | 65 | 125 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 12159 | 9 | 30 | 62 | 394 | 0.00 % | đạt |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 19357 | 16 | 53 | 100 | 600 | 0.00 % | đạt |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 7757 | 21 | 63 | 114 | 528 | 0.00 % | đạt |
| SH-04 | `GET /api/me/online-orders/quote` | read | 7757 | 12 | 37 | 72 | 314 | 0.00 % | đạt |
| SH-05 | `POST /api/me/online-orders` | write | 7756 | 31 | 102 | 200 | 962 | 0.00 % | đạt |
| SH-06 | `GET /api/me/online-orders` | read | 12253 | 10 | 35 | 69 | 551 | 0.00 % | đạt |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 1992 | 17 | 57 | 118 | 447 | 0.00 % | đạt |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 5760 | 13 | 46 | 93 | 559 | 0.00 % | đạt |
| SH-09 | `GET /api/online-orders` | read | 13456 | 10 | 33 | 69 | 524 | 0.00 % | đạt |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 5766 | 29 | 90 | 163 | 728 | 0.00 % | đạt |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 5762 | 12 | 45 | 83 | 433 | 0.00 % | đạt |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 5769 | 16 | 56 | 109 | 578 | 0.00 % | đạt |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 5771 | 12 | 47 | 91 | 447 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 7752 | 516.8 | 0 | 0.00 % |
| xem | 22355 | 1490.3 | 0 | 0.00 % |

Mọi API đều được gọi.
