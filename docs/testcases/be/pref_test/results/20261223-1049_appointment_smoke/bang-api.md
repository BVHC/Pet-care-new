# appointment — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 228; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 14 | 20 | 34 | 1000 |
| write | 22 | 34 | 60 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| LH-01 | `GET /api/branches/{branchId}/available-slots` | read | 68 | 13 | 16 | 31 | 54 | 0.00 % | đúng status |
| LH-02 | `POST /api/appointments` | write | 30 | 25 | 35 | 69 | 82 | 0.00 % | đúng status |
| LH-03.khach | `GET /api/appointments` | read | 30 | 15 | 22 | 31 | 34 | 0.00 % | đúng status |
| LH-03.quay | `GET /api/appointments` | read | 16 | 16 | 19 | 19 | 19 | 0.00 % | đúng status |
| LH-04 | `GET /api/appointments/{appointmentId}` | read | 36 | 13 | 23 | 32 | 34 | 0.00 % | đúng status |
| LH-05 | `POST /api/appointments/{appointmentId}/reschedule` | write | 18 | 26 | 52 | 53 | 54 | 0.00 % | đúng status |
| LH-06 | `POST /api/appointments/{appointmentId}/cancel` | write | 30 | 17 | 20 | 21 | 22 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| khach | 30 | – | 0 | 0.00 % |
| quay | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
