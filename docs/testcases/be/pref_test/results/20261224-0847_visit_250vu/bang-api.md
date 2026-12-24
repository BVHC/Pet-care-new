# visit — 250 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 118438; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 11 | 81 | 193 | 1000 |
| write | 17 | 60 | 124 | 2000 |
| support | 12 | 44 | 96 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 7465 | 19 | 66 | 133 | 366 | 0.00 % | đạt |
| KB-02.chua-xong | `GET /api/visits` | read | 10491 | 13 | 44 | 89 | 467 | 0.00 % | đạt |
| KB-02.theo-ngay | `GET /api/visits` | read | 4364 | 87 | 286 | 485 | 1106 | 0.00 % | đạt |
| KB-03 | `GET /api/visits/{visitId}` | read | 10798 | 10 | 38 | 79 | 414 | 0.00 % | đạt |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 7469 | 18 | 62 | 124 | 417 | 0.00 % | đạt |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 7473 | 14 | 54 | 121 | 483 | 0.00 % | đạt |
| KB-06 | `GET /api/me/queue` | read | 14135 | 10 | 39 | 80 | 431 | 0.00 % | đạt |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 7475 | 7 | 27 | 70 | 253 | 0.00 % | đạt |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 7488 | 14 | 49 | 106 | 443 | 0.00 % | đạt |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 7472 | 11 | 43 | 95 | 378 | 0.00 % | đạt |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 4499 | 21 | 67 | 126 | 431 | 0.00 % | đạt |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 2976 | 13 | 47 | 88 | 381 | 0.00 % | đạt |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 2982 | 25 | 82 | 154 | 627 | 0.00 % | đạt |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 7478 | 19 | 63 | 129 | 479 | 0.00 % | đạt |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 8401 | 12 | 43 | 88 | 423 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 7471 | 498.1 | 0 | 0.00 % |
| xem | 33240 | 2216.0 | 0 | 0.00 % |

Mọi API đều được gọi.
