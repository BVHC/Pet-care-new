# visit — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 371; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 12 | 18 | 25 | 1000 |
| write | 20 | 34 | 73 | 2000 |
| support | 14 | 16 | 17 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 30 | 20 | 31 | 83 | 104 | 0.00 % | đúng status |
| KB-02.chua-xong | `GET /api/visits` | read | 11 | 8 | 8 | 8 | 8 | 0.00 % | đúng status |
| KB-02.theo-ngay | `GET /api/visits` | read | 4 | 15 | 18 | 19 | 19 | 0.00 % | đúng status |
| KB-03 | `GET /api/visits/{visitId}` | read | 32 | 12 | 15 | 16 | 17 | 0.00 % | đúng status |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 30 | 21 | 33 | 105 | 134 | 0.00 % | đúng status |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 30 | 16 | 25 | 33 | 36 | 0.00 % | đúng status |
| KB-06 | `GET /api/me/queue` | read | 33 | 12 | 16 | 19 | 19 | 0.00 % | đúng status |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 30 | 8 | 11 | 17 | 19 | 0.00 % | đúng status |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 30 | 16 | 22 | 36 | 41 | 0.00 % | đúng status |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 30 | 12 | 20 | 30 | 33 | 0.00 % | đúng status |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 19 | 22 | 43 | 44 | 44 | 0.00 % | đúng status |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 11 | 13 | 23 | 27 | 27 | 0.00 % | đúng status |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 11 | 31 | 55 | 71 | 75 | 0.00 % | đúng status |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 30 | 24 | 31 | 51 | 58 | 0.00 % | đúng status |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 10 | 14 | 24 | 28 | 30 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 30 | – | 0 | 0.00 % |
| xem | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
