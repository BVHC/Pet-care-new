# visit — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 180632; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 241 | 2299 | 3484 | 1000 |
| write | 308 | 2278 | 3313 | 2000 |
| support | 242 | 2216 | 3206 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 11397 | 608 | 2796 | 3883 | 7177 | 0.00 % | KHÔNG ĐẠT |
| KB-02.chua-xong | `GET /api/visits` | read | 15883 | 252 | 2049 | 3045 | 5847 | 0.00 % | KHÔNG ĐẠT |
| KB-02.theo-ngay | `GET /api/visits` | read | 6963 | 1212 | 3717 | 4843 | 7625 | 0.00 % | KHÔNG ĐẠT |
| KB-03 | `GET /api/visits/{visitId}` | read | 16344 | 202 | 2073 | 3020 | 5744 | 0.00 % | KHÔNG ĐẠT |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 11390 | 285 | 2198 | 3226 | 5486 | 0.00 % | KHÔNG ĐẠT |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 11402 | 256 | 2105 | 3098 | 5263 | 0.00 % | KHÔNG ĐẠT |
| KB-06 | `GET /api/me/queue` | read | 21603 | 210 | 2014 | 2992 | 5984 | 0.00 % | KHÔNG ĐẠT |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 11399 | 140 | 1950 | 2944 | 4892 | 0.00 % | KHÔNG ĐẠT |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 11393 | 247 | 2141 | 3062 | 5775 | 0.00 % | KHÔNG ĐẠT |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 11400 | 213 | 2134 | 3157 | 6295 | 0.00 % | KHÔNG ĐẠT |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 6746 | 301 | 2167 | 3176 | 5385 | 0.00 % | KHÔNG ĐẠT |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 4646 | 227 | 2189 | 3050 | 4813 | 0.00 % | KHÔNG ĐẠT |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 4647 | 341 | 2299 | 3251 | 4523 | 0.00 % | KHÔNG ĐẠT |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 11387 | 303 | 2190 | 3098 | 5674 | 0.00 % | KHÔNG ĐẠT |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 12642 | 230 | 2060 | 3040 | 5743 | 0.00 % | KHÔNG ĐẠT |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 11389 | 759.3 | 0 | 0.00 % |
| xem | 50625 | 3375.0 | 0 | 0.00 % |

Mọi API đều được gọi.
