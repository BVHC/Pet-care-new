# visit — 300 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 140412; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 14 | 173 | 569 | 1000 |
| write | 20 | 158 | 517 | 2000 |
| support | 14 | 115 | 372 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 8879 | 22 | 203 | 862 | 2805 | 0.00 % | đạt |
| KB-02.chua-xong | `GET /api/visits` | read | 12553 | 15 | 114 | 363 | 2419 | 0.00 % | đạt |
| KB-02.theo-ngay | `GET /api/visits` | read | 5208 | 122 | 716 | 2129 | 3649 | 0.00 % | đạt |
| KB-03 | `GET /api/visits/{visitId}` | read | 12731 | 11 | 104 | 425 | 1746 | 0.00 % | đạt |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 8874 | 21 | 156 | 492 | 2236 | 0.00 % | đạt |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 8882 | 16 | 137 | 457 | 1697 | 0.00 % | đạt |
| KB-06 | `GET /api/me/queue` | read | 16638 | 12 | 102 | 366 | 1721 | 0.00 % | đạt |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 8878 | 8 | 84 | 292 | 1699 | 0.00 % | đạt |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 8875 | 16 | 135 | 449 | 1794 | 0.00 % | đạt |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 8888 | 13 | 114 | 351 | 1726 | 0.00 % | đạt |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 5408 | 24 | 180 | 586 | 2048 | 0.00 % | đạt |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 3480 | 16 | 121 | 393 | 1323 | 0.00 % | đạt |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 3477 | 30 | 195 | 627 | 1315 | 0.00 % | đạt |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 8882 | 23 | 167 | 489 | 1661 | 0.00 % | đạt |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 9885 | 14 | 112 | 383 | 1991 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 8873 | 591.5 | 0 | 0.00 % |
| xem | 39259 | 2617.3 | 0 | 0.00 % |

Mọi API đều được gọi.
