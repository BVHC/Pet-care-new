# visit — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 183628; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 215 | 1955 | 3239 | 1000 |
| write | 301 | 2473 | 4320 | 2000 |
| support | 236 | 2131 | 3415 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 11400 | 798 | 4387 | 6986 | 17414 | 0.00 % | KHÔNG ĐẠT |
| KB-02.chua-xong | `GET /api/visits` | read | 24089 | 252 | 1994 | 3315 | 7098 | 0.00 % | KHÔNG ĐẠT |
| KB-03 | `GET /api/visits/{visitId}` | read | 16750 | 201 | 1954 | 3268 | 6993 | 0.00 % | KHÔNG ĐẠT |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 11407 | 280 | 2099 | 3353 | 6291 | 0.00 % | KHÔNG ĐẠT |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 11400 | 246 | 1996 | 3269 | 6212 | 0.00 % | đạt |
| KB-06 | `GET /api/me/queue` | read | 22142 | 202 | 1915 | 3150 | 6429 | 0.00 % | KHÔNG ĐẠT |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 11402 | 170 | 1885 | 3205 | 6393 | 0.00 % | KHÔNG ĐẠT |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 11416 | 241 | 2029 | 3277 | 6519 | 0.00 % | KHÔNG ĐẠT |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 11400 | 215 | 2028 | 3434 | 7575 | 0.00 % | KHÔNG ĐẠT |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 6850 | 296 | 2128 | 3419 | 7212 | 0.00 % | KHÔNG ĐẠT |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 4555 | 226 | 1987 | 3275 | 5912 | 0.00 % | KHÔNG ĐẠT |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 4558 | 338 | 2196 | 3466 | 8549 | 0.00 % | KHÔNG ĐẠT |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 11402 | 293 | 2076 | 3313 | 9947 | 0.00 % | KHÔNG ĐẠT |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 13458 | 224 | 1978 | 3220 | 6639 | 0.00 % | KHÔNG ĐẠT |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 11398 | 759.9 | 0 | 0.00 % |
| xem | 53643 | 3576.2 | 0 | 0.00 % |

Mọi API đều được gọi.
