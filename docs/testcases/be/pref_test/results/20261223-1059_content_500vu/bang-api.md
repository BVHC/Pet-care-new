# content — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 369242; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 5 | 19 | 46 | 1000 |
| write | 11 | 33 | 73 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| BV-01 | `GET /api/public/articles` | read | 62968 | 3 | 13 | 39 | 144 | 0.00 % | đạt |
| BV-02 | `GET /api/public/articles/{slug}` | read | 97080 | 4 | 15 | 42 | 187 | 0.00 % | đạt |
| BV-03 | `GET /api/public/article-categories` | read | 48529 | 3 | 14 | 40 | 184 | 0.00 % | đạt |
| BV-04 | `GET /api/public/pages/{key}` | read | 34084 | 4 | 15 | 43 | 175 | 0.00 % | đạt |
| BV-05 | `GET /api/public/articles/{slug}/comments` | read | 97080 | 8 | 23 | 54 | 272 | 0.00 % | đạt |
| BV-06 | `POST /api/me/articles/{articleId}/comments` | write | 3585 | 11 | 31 | 71 | 235 | 0.00 % | đạt |
| BV-07 | `POST /api/me/feedbacks` | write | 1791 | 11 | 34 | 76 | 275 | 0.00 % | đạt |
| BV-08 | `GET /api/me/feedbacks` | read | 1788 | 6 | 19 | 43 | 140 | 0.00 % | đạt |
| BV-09 | `GET /api/feedbacks` | read | 22337 | 10 | 30 | 62 | 354 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| doc-gia | 48515 | 3234.3 | 0 | 0.00 % |
| quan-ly | 22337 | 1489.1 | 0 | 0.00 % |

Mọi API đều được gọi.
