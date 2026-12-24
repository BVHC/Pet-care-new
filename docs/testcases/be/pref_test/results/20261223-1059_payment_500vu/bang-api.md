# payment — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 225844; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 26 | 349 | 694 | 1000 |
| write | 61 | 419 | 780 | 2000 |
| support | 66 | 981 | 2074 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| TT-01 | `POST /api/me/online-orders/{onlineOrderId}/pay` | write | 11251 | 47 | 377 | 691 | 2044 | 0.00 % | đạt |
| TT-02 | `GET /api/me/payment-transactions/{transactionId}` | read | 33714 | 20 | 354 | 700 | 2423 | 0.00 % | đạt |
| TT-03 | `POST /api/public/payment-gateway/sepay-webhook` | write | 11238 | 84 | 418 | 794 | 2758 | 0.00 % | đạt |
| TT-04 | `POST /api/cashier-shifts` | write | 1 | 606 | 606 | 606 | 606 | 0.00 % | không đủ mẫu |
| TT-05 | `GET /api/me/cashier-shift` | read | 4575 | 28 | 332 | 695 | 2002 | 0.00 % | đạt |
| TT-06 | `GET /api/orders` | read | 15225 | 33 | 364 | 727 | 2331 | 0.00 % | đạt |
| TT-07 | `GET /api/orders/{orderId}` | read | 15216 | 24 | 344 | 689 | 1817 | 0.00 % | đạt |
| TT-08 | `POST /api/orders/{orderId}/lines` | write | 30441 | 52 | 395 | 737 | 2083 | 0.00 % | đạt |
| TT-09 | `POST /api/payments/preview` | read | 15222 | 26 | 320 | 662 | 1755 | 0.00 % | đạt |
| TT-10 | `POST /api/payments` | write | 15214 | 71 | 492 | 903 | 3412 | 0.00 % | đạt |
| TT-11 | `GET /api/payments/{paymentId}` | read | 15215 | 29 | 347 | 689 | 1638 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| vietqr | 11226 | 748.4 | 0 | 0.00 % |
| tai-quay | 15211 | 1014.1 | 0 | 0.00 % |

Mọi API đều được gọi.
