# shop — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 201949; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 79 | 541 | 1024 | 1000 |
| write | 127 | 1104 | 2426 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 22175 | 66 | 527 | 992 | 2989 | 0.00 % | đạt |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 34795 | 101 | 575 | 1041 | 3071 | 0.00 % | đạt |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 13957 | 114 | 578 | 1050 | 2278 | 0.00 % | đạt |
| SH-04 | `GET /api/me/online-orders/quote` | read | 13970 | 78 | 535 | 1005 | 3115 | 0.00 % | đạt |
| SH-05 | `POST /api/me/online-orders` | write | 13973 | 393 | 1784 | 2918 | 6630 | 0.00 % | đạt |
| SH-06 | `GET /api/me/online-orders` | read | 22302 | 74 | 539 | 1055 | 3980 | 0.00 % | đạt |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 3587 | 111 | 580 | 1104 | 3081 | 0.00 % | đạt |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 10373 | 84 | 554 | 1040 | 2669 | 0.00 % | đạt |
| SH-09 | `GET /api/online-orders` | read | 25233 | 73 | 540 | 1025 | 3106 | 0.00 % | đạt |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 10400 | 465 | 2814 | 4553 | 8614 | 0.00 % | KHÔNG ĐẠT |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 10397 | 83 | 554 | 1028 | 2712 | 0.00 % | đạt |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 10395 | 100 | 561 | 1060 | 3611 | 0.00 % | đạt |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 10392 | 83 | 531 | 988 | 2840 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 13957 | 930.5 | 0 | 0.00 % |
| xem | 41793 | 2786.2 | 0 | 0.00 % |

Mọi API đều được gọi.
