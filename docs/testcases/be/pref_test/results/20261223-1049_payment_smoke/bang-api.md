# payment — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 506; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 8 | 11 | 17 | 1000 |
| write | 16 | 29 | 47 | 2000 |
| support | 14 | 29 | 33 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| TT-01 | `POST /api/me/online-orders/{onlineOrderId}/pay` | write | 30 | 14 | 36 | 180 | 233 | 0.00 % | đúng status |
| TT-02 | `GET /api/me/payment-transactions/{transactionId}` | read | 90 | 7 | 10 | 11 | 14 | 0.00 % | đúng status |
| TT-03 | `POST /api/public/payment-gateway/sepay-webhook` | write | 30 | 26 | 38 | 41 | 42 | 0.00 % | đúng status |
| TT-04 | `POST /api/cashier-shifts` | write | 1 | 15 | 15 | 15 | 15 | 0.00 % | đúng status |
| TT-05 | `GET /api/me/cashier-shift` | read | 11 | 8 | 12 | 13 | 13 | 0.00 % | đúng status |
| TT-06 | `GET /api/orders` | read | 30 | 9 | 17 | 18 | 19 | 0.00 % | đúng status |
| TT-07 | `GET /api/orders/{orderId}` | read | 30 | 7 | 8 | 9 | 9 | 0.00 % | đúng status |
| TT-08 | `POST /api/orders/{orderId}/lines` | write | 56 | 15 | 19 | 24 | 25 | 0.00 % | đúng status |
| TT-09 | `POST /api/payments/preview` | read | 30 | 10 | 11 | 18 | 20 | 0.00 % | đúng status |
| TT-10 | `POST /api/payments` | write | 30 | 19 | 23 | 26 | 27 | 0.00 % | đúng status |
| TT-11 | `GET /api/payments/{paymentId}` | read | 30 | 9 | 11 | 11 | 11 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| vietqr | 30 | – | 0 | 0.00 % |
| tai-quay | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
