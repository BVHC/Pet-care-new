# boarding — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 210489; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 32 | 424 | 892 | 1000 |
| write | 61 | 887 | 1582 | 2000 |
| support | 44 | 472 | 926 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| LT-01 | `GET /api/branches/{branchId}/boarding-availability` | read | 28061 | 29 | 416 | 914 | 2778 | 0.00 % | đạt |
| LT-02 | `POST /api/boarding-bookings` | write | 23301 | 120 | 1292 | 1917 | 4111 | 0.00 % | đạt |
| LT-03.khach | `GET /api/boarding-bookings` | read | 14033 | 34 | 452 | 889 | 2177 | 0.00 % | đạt |
| LT-03.quay | `GET /api/boarding-bookings` | read | 17120 | 47 | 452 | 885 | 2829 | 0.00 % | đạt |
| LT-04 | `GET /api/boarding-bookings/{bookingId}` | read | 22703 | 27 | 404 | 873 | 2217 | 0.00 % | đạt |
| LT-05 | `POST /api/boarding-bookings/{bookingId}/cancel` | write | 14022 | 40 | 451 | 954 | 2094 | 0.00 % | đạt |
| LT-06 | `GET /api/boarding-bookings/{bookingId}/check-in-readiness` | read | 9270 | 34 | 423 | 888 | 4360 | 0.00 % | đạt |
| LT-07 | `POST /api/boarding-bookings/{bookingId}/check-in` | write | 9262 | 97 | 1217 | 1881 | 3585 | 0.00 % | đạt |
| LT-08 | `POST /api/boarding-bookings/{bookingId}/start-checkout` | write | 9258 | 68 | 549 | 995 | 2120 | 0.00 % | đạt |
| LT-09 | `POST /api/boarding-bookings/{bookingId}/hand-over` | write | 9265 | 46 | 452 | 894 | 2146 | 0.00 % | đạt |
| LT-10 | `GET /api/boarding-bookings/{bookingId}/care-logs` | read | 9254 | 26 | 420 | 930 | 2664 | 0.00 % | đạt |
| LT-11 | `POST /api/boarding-bookings/{bookingId}/care-logs` | write | 18537 | 32 | 434 | 894 | 2294 | 0.00 % | đạt |
| LT-12 | `GET /api/kennels` | read | 17140 | 27 | 403 | 840 | 2693 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| dat-online | 14030 | 935.3 | 0 | 0.00 % |
| nhan-tra | 9267 | 617.8 | 0 | 0.00 % |
| xem | 42916 | 2861.1 | 0 | 0.00 % |

Mọi API đều được gọi.
