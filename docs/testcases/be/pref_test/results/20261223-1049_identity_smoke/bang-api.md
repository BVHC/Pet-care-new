# identity — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 450; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 7 | 11 | 19 | 1000 |
| auth | 12 | 101 | 127 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| ID-01 | `POST /api/auth/login` | auth | 30 | 96 | 122 | 136 | 141 | 0.00 % | đúng status |
| ID-02 | `POST /api/auth/refresh` | auth | 30 | 12 | 15 | 23 | 27 | 0.00 % | đúng status |
| ID-03 | `POST /api/auth/logout` | auth | 30 | 10 | 12 | 19 | 22 | 0.00 % | đúng status |
| ID-04 | `GET /api/me` | read | 248 | 8 | 11 | 16 | 326 | 0.00 % | đúng status |
| ID-05 | `GET /api/public/vets` | read | 90 | 6 | 8 | 18 | 21 | 0.00 % | đúng status |
| ID-06 | `GET /api/staff` | read | 10 | 10 | 23 | 31 | 33 | 0.00 % | đúng status |
| ID-07 | `GET /api/staff/assignable` | read | 12 | 8 | 13 | 17 | 18 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| khach | 30 | – | 0 | 0.00 % |
| nhan-vien | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
