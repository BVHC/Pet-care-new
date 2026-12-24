# appointment — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 219263; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 16 | 174 | 312 | 1000 |
| write | 26 | 322 | 655 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| LH-01 | `GET /api/branches/{branchId}/available-slots` | read | 57931 | 15 | 171 | 311 | 1121 | 0.00 % | đạt |
| LH-02 | `POST /api/appointments` | write | 23597 | 31 | 413 | 763 | 2393 | 0.00 % | đạt |
| LH-03.khach | `GET /api/appointments` | read | 23600 | 18 | 181 | 321 | 1065 | 0.00 % | đạt |
| LH-03.quay | `GET /api/appointments` | read | 37974 | 17 | 181 | 328 | 1375 | 0.00 % | đạt |
| LH-04 | `GET /api/appointments/{appointmentId}` | read | 40921 | 14 | 167 | 295 | 1394 | 0.00 % | đạt |
| LH-05 | `POST /api/appointments/{appointmentId}/reschedule` | write | 11641 | 30 | 412 | 778 | 2343 | 0.00 % | đạt |
| LH-06 | `POST /api/appointments/{appointmentId}/cancel` | write | 23599 | 18 | 195 | 342 | 1277 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| khach | 23603 | 1573.5 | 0 | 0.00 % |
| quay | 66012 | 4400.8 | 0 | 0.00 % |

Mọi API đều được gọi.
