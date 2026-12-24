# shop — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 163694; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 376 | 2343 | 3944 | 1000 |
| write | 500 | 2545 | 4202 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 18037 | 334 | 2291 | 3901 | 11633 | 0.00 % | KHÔNG ĐẠT |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 28272 | 465 | 2494 | 4145 | 10137 | 0.00 % | KHÔNG ĐẠT |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 11373 | 451 | 2400 | 4025 | 8411 | 0.00 % | KHÔNG ĐẠT |
| SH-04 | `GET /api/me/online-orders/quote` | read | 11380 | 371 | 2358 | 4050 | 8308 | 0.00 % | KHÔNG ĐẠT |
| SH-05 | `POST /api/me/online-orders` | write | 11378 | 679 | 2760 | 4289 | 7536 | 0.00 % | KHÔNG ĐẠT |
| SH-06 | `GET /api/me/online-orders` | read | 18154 | 376 | 2291 | 3899 | 9109 | 0.00 % | KHÔNG ĐẠT |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 2990 | 500 | 2601 | 4231 | 8683 | 0.00 % | KHÔNG ĐẠT |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 8370 | 414 | 2483 | 4241 | 9622 | 0.00 % | KHÔNG ĐẠT |
| SH-09 | `GET /api/online-orders` | read | 20214 | 366 | 2387 | 3950 | 8769 | 0.00 % | KHÔNG ĐẠT |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 8389 | 633 | 2747 | 4405 | 9078 | 0.00 % | KHÔNG ĐẠT |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 8385 | 399 | 2321 | 4025 | 7213 | 0.00 % | KHÔNG ĐẠT |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 8383 | 474 | 2562 | 4247 | 7675 | 0.00 % | KHÔNG ĐẠT |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 8369 | 397 | 2396 | 4069 | 8336 | 0.00 % | KHÔNG ĐẠT |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 11335 | 755.7 | 0 | 0.00 % |
| xem | 33692 | 2246.1 | 0 | 0.00 % |

Mọi API đều được gọi.
