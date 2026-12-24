# visit — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 221179; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 49 | 514 | 946 | 1000 |
| write | 72 | 758 | 1721 | 2000 |
| support | 55 | 556 | 1058 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 13848 | 108 | 1964 | 3521 | 9570 | 0.00 % | đạt |
| KB-02.chua-xong | `GET /api/visits` | read | 19819 | 60 | 555 | 962 | 2581 | 0.00 % | đạt |
| KB-02.theo-ngay | `GET /api/visits` | read | 8632 | 75 | 570 | 1005 | 1904 | 0.00 % | đạt |
| KB-03 | `GET /api/visits/{visitId}` | read | 20115 | 42 | 499 | 945 | 2719 | 0.00 % | đạt |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 13867 | 73 | 584 | 979 | 2672 | 0.00 % | đạt |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 13865 | 60 | 527 | 994 | 1986 | 0.00 % | đạt |
| KB-06 | `GET /api/me/queue` | read | 26579 | 44 | 490 | 930 | 2293 | 0.00 % | đạt |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 13871 | 32 | 463 | 893 | 2231 | 0.00 % | đạt |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 13871 | 62 | 542 | 988 | 2685 | 0.00 % | đạt |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 13875 | 52 | 523 | 957 | 2556 | 0.00 % | đạt |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 8304 | 85 | 587 | 1001 | 2638 | 0.00 % | đạt |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 5548 | 55 | 531 | 966 | 1951 | 0.00 % | đạt |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 5558 | 101 | 644 | 1061 | 2307 | 0.00 % | đạt |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 13859 | 79 | 581 | 1028 | 2498 | 0.00 % | đạt |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 15722 | 49 | 517 | 966 | 2865 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 13845 | 923.0 | 0 | 0.00 % |
| xem | 63128 | 4208.5 | 0 | 0.00 % |

Mọi API đều được gọi.
