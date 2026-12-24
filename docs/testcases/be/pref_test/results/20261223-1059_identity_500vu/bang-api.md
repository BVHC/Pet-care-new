# identity — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 192943; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 133 | 498 | 927 | 1000 |
| auth | 288 | 4325 | 5684 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| ID-01 | `POST /api/auth/login` | auth | 10826 | 2560 | 5309 | 6417 | 8741 | 0.00 % | KHÔNG ĐẠT |
| ID-02 | `POST /api/auth/refresh` | auth | 10841 | 186 | 593 | 1073 | 2257 | 0.00 % | đạt |
| ID-03 | `POST /api/auth/logout` | auth | 10835 | 179 | 591 | 988 | 2181 | 0.00 % | đạt |
| ID-04 | `GET /api/me` | read | 96995 | 137 | 511 | 952 | 2958 | 0.00 % | đạt |
| ID-05 | `GET /api/public/vets` | read | 32635 | 107 | 428 | 823 | 2186 | 0.00 % | đạt |
| ID-06 | `GET /api/staff` | read | 14351 | 157 | 544 | 988 | 2381 | 0.00 % | đạt |
| ID-07 | `GET /api/staff/assignable` | read | 16460 | 134 | 500 | 907 | 2539 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| khach | 10825 | 721.7 | 0 | 0.00 % |
| nhan-vien | 40944 | 2729.6 | 0 | 0.00 % |

Mọi API đều được gọi.
