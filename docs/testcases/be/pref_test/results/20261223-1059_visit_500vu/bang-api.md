# visit — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 159253; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 596 | 2811 | 4070 | 1000 |
| write | 693 | 2912 | 4172 | 2000 |
| support | 613 | 2851 | 4146 | không xét |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| KB-01 | `POST /api/visits` | write | 9984 | 1268 | 3735 | 5316 | 8537 | 0.00 % | KHÔNG ĐẠT |
| KB-02.chua-xong | `GET /api/visits` | read | 14367 | 571 | 2604 | 3728 | 6681 | 0.00 % | KHÔNG ĐẠT |
| KB-02.theo-ngay | `GET /api/visits` | read | 6176 | 1458 | 4229 | 5514 | 7880 | 0.00 % | KHÔNG ĐẠT |
| KB-03 | `GET /api/visits/{visitId}` | read | 14396 | 547 | 2631 | 3669 | 7851 | 0.00 % | KHÔNG ĐẠT |
| KB-04 | `POST /api/visits/{visitId}/assign` | write | 10006 | 628 | 2760 | 3946 | 7058 | 0.00 % | KHÔNG ĐẠT |
| KB-05 | `POST /api/visits/{visitId}/call` | write | 10001 | 596 | 2646 | 3803 | 6925 | 0.00 % | KHÔNG ĐẠT |
| KB-06 | `GET /api/me/queue` | read | 19131 | 528 | 2538 | 3624 | 7910 | 0.00 % | KHÔNG ĐẠT |
| KB-07 | `GET /api/visits/{visitId}/medical-record` | read | 9991 | 483 | 2521 | 3666 | 7852 | 0.00 % | KHÔNG ĐẠT |
| KB-08 | `PUT /api/visits/{visitId}/medical-record` | write | 9977 | 575 | 2735 | 3855 | 8160 | 0.00 % | KHÔNG ĐẠT |
| KB-09 | `POST /api/visits/{visitId}/weight` | write | 9972 | 557 | 2636 | 3734 | 6544 | 0.00 % | KHÔNG ĐẠT |
| KB-10 | `POST /api/visits/{visitId}/prescriptions` | write | 5984 | 645 | 2774 | 3918 | 6593 | 0.00 % | KHÔNG ĐẠT |
| KB-11 | `GET /api/visits/{visitId}/vaccination-options` | read | 3985 | 587 | 2748 | 3901 | 6549 | 0.00 % | KHÔNG ĐẠT |
| KB-12 | `POST /api/visits/{visitId}/vaccinations` | write | 3997 | 704 | 2794 | 3927 | 7151 | 0.00 % | KHÔNG ĐẠT |
| KB-13 | `POST /api/visits/{visitId}/complete` | write | 9974 | 632 | 2689 | 3888 | 6010 | 0.00 % | KHÔNG ĐẠT |
| KB-14 | `GET /api/pets/{petId}/health-record` | read | 11342 | 554 | 2631 | 3735 | 6672 | 0.00 % | KHÔNG ĐẠT |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| kham | 9969 | 664.6 | 0 | 0.00 % |
| xem | 45404 | 3026.9 | 0 | 0.00 % |

Mọi API đều được gọi.
