# visit — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 372; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 17 | 34 | 53 | 1000 |
| write | 27 | 55 | 172 | 2000 |
| support | 19 | 44 | 160 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 30 | 29 | 74 | 180 | 216 | 0.00 % | đúng status |
| KB-02.chua-xong | `GET /api/visits` | read | 11 | 10 | 21 | 24 | 25 | 0.00 % | đúng status |
| KB-02.theo-ngay | `GET /api/visits` | read | 10 | 27 | 40 | 41 | 42 | 0.00 % | đúng status |
| KB-03 | `GET /api/visits/{visitId}` | read | 30 | 17 | 30 | 31 | 31 | 0.00 % | đúng status |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 30 | 32 | 48 | 197 | 258 | 0.00 % | đúng status |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 30 | 23 | 36 | 38 | 39 | 0.00 % | đúng status |
| KB-06 | `GET /api/me/queue` | read | 33 | 18 | 27 | 51 | 60 | 0.00 % | đúng status |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 30 | 12 | 20 | 37 | 44 | 0.00 % | đúng status |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 30 | 22 | 31 | 59 | 69 | 0.00 % | đúng status |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 30 | 17 | 27 | 42 | 48 | 0.00 % | đúng status |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 18 | 30 | 42 | 54 | 57 | 0.00 % | đúng status |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 12 | 22 | 52 | 54 | 54 | 0.00 % | đúng status |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 12 | 36 | 98 | 134 | 143 | 0.00 % | đúng status |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 30 | 37 | 64 | 144 | 175 | 0.00 % | đúng status |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 6 | 24 | 43 | 48 | 49 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 30 | – | 0 | 0.00 % |
| xem | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
