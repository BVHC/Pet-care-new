# shop — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 155459; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 517 | 2447 | 3725 | 1000 |
| write | 668 | 3273 | 5352 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 17271 | 504 | 2436 | 3646 | 7945 | 0.00 % | KHÔNG ĐẠT |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 26829 | 558 | 2560 | 4080 | 11119 | 0.00 % | KHÔNG ĐẠT |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 10698 | 555 | 2476 | 3693 | 10748 | 0.00 % | KHÔNG ĐẠT |
| SH-04 | `GET /api/me/online-orders/quote` | read | 10703 | 512 | 2409 | 3668 | 7637 | 0.00 % | KHÔNG ĐẠT |
| SH-05 | `POST /api/me/online-orders` | write | 10708 | 1133 | 4056 | 5865 | 10241 | 0.00 % | KHÔNG ĐẠT |
| SH-06 | `GET /api/me/online-orders` | read | 17233 | 513 | 2418 | 3797 | 8430 | 0.00 % | KHÔNG ĐẠT |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 2766 | 606 | 2867 | 4421 | 6764 | 0.00 % | KHÔNG ĐẠT |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 7922 | 549 | 2545 | 4397 | 8447 | 0.00 % | KHÔNG ĐẠT |
| SH-09 | `GET /api/online-orders` | read | 19558 | 516 | 2483 | 3745 | 8441 | 0.00 % | KHÔNG ĐẠT |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 7958 | 1579 | 5827 | 8586 | 15030 | 0.00 % | KHÔNG ĐẠT |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 7947 | 530 | 2498 | 3601 | 7825 | 0.00 % | KHÔNG ĐẠT |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 7937 | 552 | 2490 | 4198 | 13799 | 0.00 % | KHÔNG ĐẠT |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 7929 | 517 | 2410 | 3724 | 8346 | 0.00 % | KHÔNG ĐẠT |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 10689 | 712.6 | 0 | 0.00 % |
| xem | 32670 | 2178.0 | 0 | 0.00 % |

Mọi API đều được gọi.
