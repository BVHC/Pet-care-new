# content — chạy thử 1 VU

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Tổng request: 245; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 10 | 18 | 33 | 1000 |
| write | 29 | 31 | 31 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| BV-01 | `GET /api/public/articles` | read | 40 | 6 | 22 | 24 | 24 | 0.00 % | đúng status |
| BV-02 | `GET /api/public/articles/{slug}` | read | 60 | 8 | 12 | 17 | 18 | 0.00 % | đúng status |
| BV-03 | `GET /api/public/article-categories` | read | 30 | 5 | 10 | 15 | 16 | 0.00 % | đúng status |
| BV-04 | `GET /api/public/pages/{key}` | read | 22 | 6 | 9 | 16 | 18 | 0.00 % | đúng status |
| BV-05 | `GET /api/public/articles/{slug}/comments` | read | 60 | 13 | 22 | 33 | 34 | 0.00 % | đúng status |
| BV-06 | `POST /api/me/articles/{articleId}/comments` | write | 1 | 26 | 26 | 26 | 26 | 0.00 % | đúng status |
| BV-07 | `POST /api/me/feedbacks` | write | 1 | 31 | 31 | 31 | 31 | 0.00 % | đúng status |
| BV-08 | `GET /api/me/feedbacks` | read | 1 | 13 | 13 | 13 | 13 | 0.00 % | đúng status |
| BV-09 | `GET /api/feedbacks` | read | 30 | 14 | 31 | 39 | 40 | 0.00 % | đúng status |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| doc-gia | 30 | – | 0 | 0.00 % |
| quan-ly | 30 | – | 0 | 0.00 % |

Mọi API đều được gọi.
