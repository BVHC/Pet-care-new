# customer — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 125; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 10 | 19 | 26 | 1000 |
| write | 14 | 32 | 33 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KH-01.phone | `GET /api/customers` | read | 16 | 8 | 9 | 9 | 9 | 0.00 % | đúng status |
| KH-01.name | `GET /api/customers` | read | 9 | 12 | 24 | 25 | 25 | 0.00 % | đúng status |
| KH-01.petName | `GET /api/customers` | read | 5 | 13 | 15 | 15 | 15 | 0.00 % | đúng status |
| KH-02 | `POST /api/customers` | write | 5 | 11 | 27 | 30 | 30 | 0.00 % | đúng status |
| KH-03 | `GET /api/customers/{customerId}` | read | 30 | 12 | 20 | 25 | 26 | 0.00 % | đúng status |
| KH-04 | `GET /api/me/customer-profile` | read | 3 | 7 | 7 | 7 | 7 | 0.00 % | đúng status |
| KH-05 | `GET /api/me/addresses` | read | 4 | 7 | 11 | 12 | 12 | 0.00 % | đúng status |
| KH-06 | `POST /api/me/addresses` | write | 1 | 24 | 24 | 24 | 24 | 0.00 % | đúng status |
| KH-07 | `GET /api/me/pets` | read | 7 | 16 | 41 | 50 | 52 | 0.00 % | đúng status |
| KH-08 | `POST /api/me/pets` | write | 1 | 25 | 25 | 25 | 25 | 0.00 % | đúng status |
| KH-09 | `GET /api/pets/{petId}` | read | 36 | 9 | 13 | 13 | 13 | 0.00 % | đúng status |
| KH-10 | `PATCH /api/pets/{petId}` | write | 5 | 14 | 33 | 33 | 33 | 0.00 % | đúng status |
| KH-11 | `GET /api/pets/{petId}/weights` | read | 3 | 8 | 12 | 12 | 12 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| khach | 30 | – | 0 | 0.00 % |
| quay | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
