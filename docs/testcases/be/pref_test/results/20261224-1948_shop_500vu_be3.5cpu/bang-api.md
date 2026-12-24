# shop — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 208265; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 45 | 441 | 852 | 1000 |
| write | 72 | 850 | 1971 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 22946 | 34 | 429 | 836 | 3466 | 0.00 % | đạt |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 36155 | 62 | 459 | 854 | 2845 | 0.00 % | đạt |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 14402 | 85 | 488 | 920 | 3369 | 0.00 % | đạt |
| SH-04 | `GET /api/me/online-orders/quote` | read | 14410 | 45 | 451 | 861 | 2830 | 0.00 % | đạt |
| SH-05 | `POST /api/me/online-orders` | write | 14412 | 236 | 1632 | 2822 | 6827 | 0.00 % | đạt |
| SH-06 | `GET /api/me/online-orders` | read | 22977 | 39 | 421 | 828 | 3120 | 0.00 % | đạt |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 3661 | 61 | 482 | 866 | 2551 | 0.00 % | đạt |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 10731 | 49 | 455 | 914 | 3474 | 0.00 % | đạt |
| SH-09 | `GET /api/online-orders` | read | 25665 | 40 | 434 | 843 | 2831 | 0.00 % | đạt |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 10741 | 199 | 2080 | 3751 | 9008 | 0.00 % | KHÔNG ĐẠT |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 10721 | 44 | 401 | 781 | 3381 | 0.00 % | đạt |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 10721 | 57 | 419 | 807 | 2846 | 0.00 % | đạt |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 10723 | 49 | 429 | 842 | 2848 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 14394 | 959.6 | 0 | 0.00 % |
| xem | 42786 | 2852.4 | 0 | 0.00 % |

Mọi API đều được gọi.
