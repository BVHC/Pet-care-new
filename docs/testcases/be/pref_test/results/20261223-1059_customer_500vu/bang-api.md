# customer — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 222995; 5xx: 0.00 %; status ngoài dự kiến: 0.83 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 9 | 50 | 108 | 1000 |
| write | 10 | 43 | 100 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KH-01.phone | `GET /api/customers` | read | 13998 | 6 | 29 | 69 | 232 | 0.00 % | đạt |
| KH-01.name | `GET /api/customers` | read | 8508 | 12 | 49 | 104 | 276 | 0.00 % | đạt |
| KH-01.petName | `GET /api/customers` | read | 5542 | 20 | 64 | 122 | 364 | 0.00 % | đạt |
| KH-02 | `POST /api/customers` | write | 3202 | 8 | 42 | 100 | 199 | 0.00 % | đạt |
| KH-03 | `GET /api/customers/{customerId}` | read | 28047 | 10 | 43 | 102 | 436 | 0.00 % | đạt |
| KH-04 | `GET /api/me/customer-profile` | read | 20081 | 5 | 25 | 61 | 289 | 0.00 % | đạt |
| KH-05 | `GET /api/me/addresses` | read | 17492 | 6 | 26 | 69 | 273 | 0.00 % | đạt |
| KH-06 | `POST /api/me/addresses` | write | 2610 | 7 | 36 | 80 | 263 | 70.54 % | KHÔNG ĐẠT |
| KH-07 | `GET /api/me/pets` | read | 37243 | 26 | 86 | 204 | 693 | 0.00 % | đạt |
| KH-08 | `POST /api/me/pets` | write | 2728 | 12 | 51 | 108 | 198 | 0.00 % | đạt |
| KH-09 | `GET /api/pets/{petId}` | read | 54791 | 7 | 34 | 81 | 329 | 0.00 % | đạt |
| KH-10 | `PATCH /api/pets/{petId}` | write | 10789 | 10 | 45 | 101 | 360 | 0.00 % | đạt |
| KH-11 | `GET /api/pets/{petId}/weights` | read | 17964 | 6 | 31 | 76 | 308 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| khach | 133637 | 8909.1 | 0 | 0.00 % |
| quay | 28048 | 1869.9 | 0 | 0.00 % |

Mọi API đều được gọi.
