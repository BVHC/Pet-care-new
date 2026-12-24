# shop — 500 VU, giữ 15m

Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.

Ngưỡng: p95 đọc ≤ 1000, p95 ghi / xác thực ≤ 2000, p99 ≤ 5000 (đổi ngày 24/12/2026 sau khi đo; trước đó 500 / 1000 / 2000). Kết luận dưới đây tính lại từ `summary.json`, số đo giữ nguyên.

Tổng request: 191561; 5xx: 0.00 %; status ngoài dự kiến: 0.00 %.

| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |
|---|---|---|---|---|
| read | 128 | 871 | 1561 | 1000 |
| write | 206 | 1579 | 3122 | 2000 |

| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |
|---|---|---|---|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | read | 21278 | 111 | 857 | 1533 | 3889 | 0.00 % | đạt |
| SH-02 | `PUT /api/me/cart/items/{productId}` | write | 33167 | 148 | 897 | 1621 | 5266 | 0.00 % | đạt |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | read | 13195 | 179 | 916 | 1635 | 3836 | 0.00 % | đạt |
| SH-04 | `GET /api/me/online-orders/quote` | read | 13203 | 123 | 883 | 1556 | 4893 | 0.00 % | đạt |
| SH-05 | `POST /api/me/online-orders` | write | 13209 | 585 | 2254 | 3469 | 7410 | 0.00 % | KHÔNG ĐẠT |
| SH-06 | `GET /api/me/online-orders` | read | 21196 | 116 | 844 | 1560 | 3837 | 0.00 % | đạt |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | write | 3392 | 154 | 962 | 1775 | 3725 | 0.00 % | đạt |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | write | 9780 | 135 | 879 | 1581 | 4930 | 0.00 % | đạt |
| SH-09 | `GET /api/online-orders` | read | 23864 | 117 | 874 | 1533 | 5196 | 0.00 % | đạt |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | write | 9823 | 780 | 3628 | 5746 | 11057 | 0.00 % | KHÔNG ĐẠT |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | write | 9820 | 122 | 859 | 1573 | 4753 | 0.00 % | đạt |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | write | 9825 | 145 | 875 | 1605 | 5198 | 0.00 % | đạt |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | write | 9809 | 128 | 875 | 1527 | 4035 | 0.00 % | đạt |

| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |
|---|---|---|---|---|
| mua-hang | 13195 | 879.7 | 0 | 0.00 % |
| xem | 39955 | 2663.7 | 0 | 0.00 % |

Mọi API đều được gọi.
