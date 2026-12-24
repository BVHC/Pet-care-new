# visit — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 158353; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 634 | 2767 | 4416 | 1000 |
| write | 739 | 2938 | 4552 | 2000 |
| support | 668 | 2816 | 4580 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 9895 | 1342 | 3809 | 5550 | 11040 | 0.00 % | KHÔNG ĐẠT |
| KB-02.chua-xong | `GET /api/visits` | read | 14392 | 616 | 2575 | 3942 | 8923 | 0.00 % | KHÔNG ĐẠT |
| KB-02.theo-ngay | `GET /api/visits` | read | 6005 | 1414 | 4188 | 6531 | 17267 | 0.00 % | KHÔNG ĐẠT |
| KB-03 | `GET /api/visits/{visitId}` | read | 14416 | 590 | 2604 | 4038 | 10638 | 0.00 % | KHÔNG ĐẠT |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 9903 | 681 | 2698 | 4189 | 12475 | 0.00 % | KHÔNG ĐẠT |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 9924 | 633 | 2709 | 4284 | 9003 | 0.00 % | KHÔNG ĐẠT |
| KB-06 | `GET /api/me/queue` | read | 18913 | 576 | 2535 | 4081 | 12153 | 0.00 % | KHÔNG ĐẠT |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 9914 | 517 | 2521 | 3836 | 10452 | 0.00 % | KHÔNG ĐẠT |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 9929 | 647 | 2687 | 4260 | 10616 | 0.00 % | KHÔNG ĐẠT |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 9919 | 593 | 2684 | 4193 | 8379 | 0.00 % | KHÔNG ĐẠT |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 5902 | 707 | 2735 | 4519 | 10909 | 0.00 % | KHÔNG ĐẠT |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 4015 | 616 | 2654 | 4066 | 8002 | 0.00 % | KHÔNG ĐẠT |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 4024 | 759 | 2841 | 4300 | 8218 | 0.00 % | KHÔNG ĐẠT |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 9897 | 686 | 2769 | 4044 | 8989 | 0.00 % | KHÔNG ĐẠT |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 11401 | 599 | 2651 | 4172 | 11973 | 0.00 % | KHÔNG ĐẠT |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 9903 | 660.2 | 0 | 0.00 % |
| xem | 45288 | 3019.2 | 0 | 0.00 % |

Mọi API đều được gọi.
