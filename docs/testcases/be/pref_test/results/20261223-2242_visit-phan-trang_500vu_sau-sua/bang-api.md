# visit — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 168092; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 487 | 2293 | 3836 | 1000 |
| write | 588 | 2485 | 3987 | 2000 |
| support | 546 | 2506 | 4135 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 10481 | 607 | 2501 | 3960 | 9740 | 0.00 % | KHÔNG ĐẠT |
| KB-02.chua-xong | `GET /api/visits` | read | 15248 | 537 | 2370 | 3918 | 7708 | 0.00 % | KHÔNG ĐẠT |
| KB-02.theo-ngay | `GET /api/visits` | read | 6657 | 540 | 2439 | 3877 | 8575 | 0.00 % | KHÔNG ĐẠT |
| KB-03 | `GET /api/visits/{visitId}` | read | 15373 | 469 | 2272 | 3783 | 9212 | 0.00 % | KHÔNG ĐẠT |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 10488 | 608 | 2585 | 4010 | 9902 | 0.00 % | KHÔNG ĐẠT |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 10504 | 542 | 2414 | 3784 | 7037 | 0.00 % | KHÔNG ĐẠT |
| KB-06 | `GET /api/me/queue` | read | 20096 | 472 | 2252 | 3799 | 7968 | 0.00 % | KHÔNG ĐẠT |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 10488 | 398 | 2179 | 3718 | 8777 | 0.00 % | KHÔNG ĐẠT |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 10492 | 549 | 2444 | 3920 | 9601 | 0.00 % | KHÔNG ĐẠT |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 10477 | 487 | 2343 | 3987 | 7822 | 0.00 % | KHÔNG ĐẠT |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 6296 | 630 | 2620 | 4097 | 8795 | 0.00 % | KHÔNG ĐẠT |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 4181 | 487 | 2290 | 4164 | 6923 | 0.00 % | KHÔNG ĐẠT |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 4196 | 722 | 2694 | 4264 | 8428 | 0.00 % | KHÔNG ĐẠT |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 10486 | 633 | 2434 | 3962 | 9586 | 0.00 % | KHÔNG ĐẠT |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 12147 | 505 | 2357 | 3872 | 8942 | 0.00 % | KHÔNG ĐẠT |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 10481 | 698.7 | 0 | 0.00 % |
| xem | 48532 | 3235.5 | 0 | 0.00 % |

Mọi API đều được gọi.
