# boarding — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 480; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 11 | 19 | 32 | 1000 |
| write | 21 | 40 | 66 | 2000 |
| support | 18 | 21 | 55 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| LT-01 | `GET /api/branches/{branchId}/boarding-availability` | read | 60 | 10 | 16 | 34 | 34 | 0.00 % | đúng status |
| LT-02 | `POST /api/boarding-bookings` | write | 60 | 26 | 49 | 79 | 94 | 0.00 % | đúng status |
| LT-03.khach | `GET /api/boarding-bookings` | read | 30 | 14 | 22 | 26 | 28 | 0.00 % | đúng status |
| LT-03.quay | `GET /api/boarding-bookings` | read | 13 | 13 | 18 | 20 | 20 | 0.00 % | đúng status |
| LT-04 | `GET /api/boarding-bookings/{bookingId}` | read | 33 | 10 | 13 | 13 | 14 | 0.00 % | đúng status |
| LT-05 | `POST /api/boarding-bookings/{bookingId}/cancel` | write | 30 | 14 | 27 | 31 | 32 | 0.00 % | đúng status |
| LT-06 | `GET /api/boarding-bookings/{bookingId}/check-in-readiness` | read | 30 | 14 | 21 | 27 | 29 | 0.00 % | đúng status |
| LT-07 | `POST /api/boarding-bookings/{bookingId}/check-in` | write | 30 | 27 | 46 | 68 | 76 | 0.00 % | đúng status |
| LT-08 | `POST /api/boarding-bookings/{bookingId}/start-checkout` | write | 30 | 24 | 37 | 57 | 63 | 0.00 % | đúng status |
| LT-09 | `POST /api/boarding-bookings/{bookingId}/hand-over` | write | 30 | 18 | 25 | 28 | 29 | 0.00 % | đúng status |
| LT-10 | `GET /api/boarding-bookings/{bookingId}/care-logs` | read | 30 | 10 | 15 | 18 | 20 | 0.00 % | đúng status |
| LT-11 | `POST /api/boarding-bookings/{bookingId}/care-logs` | write | 60 | 13 | 17 | 34 | 51 | 0.00 % | đúng status |
| LT-12 | `GET /api/kennels` | read | 14 | 10 | 20 | 30 | 33 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| dat-online | 30 | – | 0 | 0.00 % |
| nhan-tra | 30 | – | 0 | 0.00 % |
| xem | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
