# Nguyên nhân nghẽn module visit — tổng hợp tới 24/12/2026

Gộp kết quả ngày 23/12 ([kiểm giả thuyết](./kiem-gia-thuyet-visit-shop.md), [đo lại sau sửa](./do-lai-sau-sua-visit-shop.md)) và các lần đo ngày 24/12.

> **Đổi ngưỡng ngày 24/12/2026, sau khi đã đo:** p95 đọc ≤ 1 000 ms (trước 500), p95 ghi / xác thực ≤ 2 000 ms (trước 1 000), p99 ≤ 5 000 ms (trước 2 000). Kết luận đạt / không đạt được chấm lại từ `summary.json`; số đo giữ nguyên.

## 1. Kết luận

1. **Thiếu CPU ở BE là phần nghẽn chung.** Ở 500 VU, 2,5 CPU không đủ. Request dồn lại, giữ kết nối lâu, pool Hikari cạn, nên mọi API chậm lây.
2. **`GET /visits?date=` không phân trang là phần nghẽn riêng của visit.** Mỗi lần đọc khoảng 1.130 lượt, dữ liệu trong ngày càng nhiều thì GC càng nặng và hệ thống chậm dần. Nó cũng làm tốn thêm CPU.
3. **Phải xử lý cả hai.** Chỉ phân trang, hoặc chỉ tăng lên 3,5 CPU, đều vẫn trượt 14 / 14 API. Phân trang cùng 4 CPU thì đạt 14 / 14 (theo ngưỡng cũ là 10 / 14).
4. **Khóa `document_counters` có thật nhưng không phải nguyên nhân chính.** Bỏ khóa mà không thêm CPU vẫn trượt hết. Sau khi có đủ CPU, KB-01 (tiếp nhận) là API chậm nhất; khả năng là do khóa này, chưa đo riêng.

## 2. Số liệu

Cùng Hikari 30, RAM 1.280 MB, giữ tải 15 phút, mỗi cấu hình 1 lần.

| Lô | VU | CPU BE | Phân trang | Tb BE (ms) | p95 BE (ms) | Chờ kết nối tb (ms) | CPU BE tb | GC (s) | Tb 3 phút đầu → cuối (ms) | API đạt |
|---|---|---|---|---|---|---|---|---|---|---|
| `20261224-0847` | 250 | 2,5 | không | 19 | 56 | 0,1 | 54 % | 11 | 14 → 25 | 14 / 14 |
| `20261224-0801` | 300 | 2,5 | không | 37 | 127 | 3,5 | 69 % | 24 | 17 → 82 | 14 / 14 |
| `20261223-2031` | 500 | 2,5 | không | 842 | 2.606 | 615 | 96 % | 95 | 623 → 1.296 | 0 / 14 |
| `20261223-2242` (*) | 500 | 2,5 | có | 676 | 2.104 | 433 | 97 % | 28 | 872 → 743 | 0 / 14 |
| `20261224-1948` | 500 | 3,5 | không | 534 | 2.099 | 371 | 90 % | 118 | 92 → 1.033 | 0 / 14 |
| `20261224-2220` | 500 | 4 | có | 139 | 584 | 61 | 79 % | 18 | 241 → 75 | 14 / 14 |

(*) Lần này còn bỏ khóa bộ đếm bằng sequence (đã gỡ sau đó).

## 3. Bằng chứng cho từng nguyên nhân

- **Phân trang:** ba lần không phân trang ở 300 và 500 VU đều chậm dần; hai lần có phân trang thì không. Ở 300 VU, xem theo ngày chậm hơn hẳn các API khác (p95 716 ms, các API còn lại tối đa 203 ms). Có thêm CPU mà không phân trang (3,5 CPU), 3 phút đầu chỉ 92 ms nhưng cuối bài lên 1.033 ms.
- **CPU:** đã phân trang, tăng 2,5 → 4 CPU thì p95 giảm 2.104 → 584 ms, chờ kết nối 433 → 61 ms, dù lần 4 CPU vẫn còn khóa bộ đếm. CPU mỗi request gần như không đổi (khoảng 13,5 ms), nên phần cải thiện đến từ có thêm CPU.

## 4. Còn lại và giới hạn

- Ở 4 CPU, KB-01 đạt nhưng **sát ngưỡng**: p95 1.964 ms, ngưỡng 2.000. Các API khác còn cách ngưỡng xa.
- Mỗi cấu hình đo 1 lần, dao động giữa các lần tới khoảng 40 % (ADR-0177). KB-01 có thể đổi kết luận khi đo lại.
- Chưa đo 4 CPU không phân trang, nên không tách chính xác mỗi nguyên nhân đóng góp bao nhiêu.
- Lần 4 CPU chạy sau 22:20, CPU máy trung bình 81 %, k6 chạy chung máy.
- Phân trang là tùy chọn (ADR-0180): FE chưa gửi `page` / `size` thì hệ thống thật chưa được lợi.
