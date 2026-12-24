# Kiểm giả thuyết: vì sao visit và shop chậm — 23/12/2026, lô tối

Lô `20261223-2031_*`, commit `f3d663c2`, C2 (Hikari 30, BE 2,5 CPU / 1 280 MB), 500 VU, giữ 15 phút, seed lại trước mỗi lần, mỗi kịch bản 1 lần. Chạy bằng `scripts/run-shop-visit.ps1`. Có bật `pg_stat_statements` và lấy mẫu `pg_stat_activity` mỗi 2 giây. Lô sáng để so: `20261223-1059_*`.

`visit-khong-ngay` = kịch bản visit nhưng mọi lần gọi `GET /visits?date=` được thay bằng danh sách chưa xong.

> **Đính chính:** đo lại sau khi bỏ khóa bộ đếm ([do-lai-sau-sua-visit-shop.md](./do-lai-sau-sua-visit-shop.md)) cho thấy khóa này là có thật nhưng **không phải nguyên nhân chính** như mục 1.1 dưới đây viết.

> **Đổi ngưỡng ngày 24/12/2026, sau khi đã đo:** p95 đọc ≤ 1 000 ms (trước 500), p95 ghi / xác thực ≤ 2 000 ms (trước 1 000), p99 ≤ 5 000 ms (trước 2 000). Kết luận đạt / không đạt được chấm lại từ `summary.json`; số đo giữ nguyên.

## 1. Kết luận

1. **Nguyên nhân chung của hai module: xếp hàng ở `document_counters`** (bộ đếm sinh mã chứng từ). Câu tăng bộ đếm chiếm 90–95 % tổng thời gian câu lệnh trong DB. Transaction giữ khóa dòng bộ đếm tới lúc commit.
2. **Riêng visit có thêm `GET /visits?date=` không phân trang.** Bỏ nó thì GC giảm 75 %, độ trễ trung bình giảm 42 %, nhưng 13 / 14 API vẫn trượt.
3. **Các API còn lại chậm lây:** khoảng 70 % thời gian phản hồi là chờ kết nối Hikari.

## 2. Số liệu

| | visit sáng | visit tối | visit-khong-ngay | shop sáng | shop tối |
|---|---|---|---|---|---|
| Req/s | 171 | 169 | 197 | 216 | 168 |
| Trung bình phía BE (ms) | 818 | 842 | 492 | 201 | 771 |
| p95 phía BE (ms) | 2 628 | 2 606 | 1 984 | 764 | 2 460 |
| Chờ kết nối tb (ms) | 600 | 615 | 329 | 78 | 552 |
| Kết nối bận tb / 30 | 27,9 | 28,0 | 22,7 | 22,4 | 28,3 |
| GC (s) / số full GC | 95 / 53 | 95 / 50 | 24 / 1 | 20 / 0 | 25 / 1 |
| Dữ liệu k6 nhận (GB) | 5,08 | 4,87 | 1,00 | 0,39 | 0,30 |
| CPU BE tb | 95 % | 96 % | 96 % | 96 % | 96 % |
| CPU máy tb | 59 % | 61 % | 70 % | 65 % | 76 % |
| API đạt | 0 / 14 | 0 / 14 | 1 / 14 | 12 / 13 | 0 / 13 |

Khóa trong DB (lô tối):

| | visit | visit-khong-ngay | shop |
|---|---|---|---|
| Số lần tăng bộ đếm | 22 792 | 25 630 | 33 115 |
| Trung bình mỗi lần (ms) | 297 | 368 | 555 |
| Tỉ lệ tổng thời gian câu lệnh DB | 92,7 % | 95,1 % | 90,5 % |
| Phiên chờ khóa tb mỗi mẫu | 6,4 | 8,6 | 16,6 |
| … trong đó chờ `document_counters` | 6,4 | 8,6 | 16,0 |
| Phiên đứng đầu chuỗi khóa đang "idle in transaction" (chờ BE) | 72 % | 92 % | 67 % |

Dòng cuối: phần lớn thời gian phiên giữ khóa không chạy SQL mà chờ BE gửi câu tiếp theo, trong khi CPU BE khoảng 96 %. BE càng bận thì khóa càng bị giữ lâu.

Trung bình theo đoạn 3 phút (ms, phía BE):

| Phút | 3 | 6 | 9 | 12 | 15 |
|---|---|---|---|---|---|
| visit | 623 | 520 | 822 | 1 114 | 1 296 |
| visit-khong-ngay | 1 215 | 325 | 755 | 204 | 304 |
| shop | 1 448 | 682 | 874 | 629 | 503 |

## 3. Từng giả thuyết

| | Giả thuyết | Kết quả | Bằng chứng |
|---|---|---|---|
| V1 | `GET /visits?date=` không phân trang làm nghẽn | **Đúng, nhưng chỉ là một phần** | 6 776 lần gọi đọc 7,67 triệu dòng visit (~1 130 dòng/lần). Có nó, visit chậm dần theo số lượt trong ngày; đoạn cuối 1 296 so với 304 ms khi bỏ. SQL của nó rẻ, chi phí nằm ở dựng dữ liệu và GC phía BE |
| V2 | `POST /visits` xếp hàng ở bộ đếm | **Đúng** | Mọi phiên chờ khóa đều ở `document_counters`. Mỗi lần check-in lấy 2 mã (lượt khám, đơn). Bỏ V1 không cứu được KB-01: p95 3 809 → 4 387 ms |
| V3 | API khác chậm lây | **Đúng** | KB-03, KB-07… có p95 gần bằng nhau; chờ kết nối 615 / 842 ms |
| S1 | SH-05 và SH-10 chiếm phần lớn kết nối | **Đúng** | tb 16,6 phiên chờ khóa trong 30 kết nối; SH-05 lấy 2 mã, SH-10 lấy 1 mã |
| S2 | Khóa bộ đếm và khóa lô hàng nối đuôi | **Đúng** | 297 / 330 lượt chặn ở `stock_lots` là do phiên đang chờ `document_counters`. Riêng thời gian khóa lô chỉ 3,6 % |
| S3 | API đọc của shop chậm lây | **Đúng** | p95 của 5 API đọc đều 2 409–2 483 ms; chờ kết nối 552 / 771 ms |
| S4 | N+1 ở `fulfillment-branches` | **Có, ảnh hưởng nhỏ** | 72 570 câu tính tồn (gồm cả API khác), 2,4 % thời gian DB |

## 4. Giới hạn

- Mỗi kịch bản chỉ 1 lần. visit lặp lại rất sát lô sáng; **shop thì không**: p95 764 → 2 460 ms dù cùng code. Chưa rõ vì sao. CPU máy cao hơn (76 so với 65 %) và phần đo thêm có thể góp phần; hàng đợi khóa làm hệ thống nhạy với chênh lệch nhỏ. Không dùng một lần đo shop để kết luận đạt / không đạt.
- Hai nguyên nhân mới được xác định bằng đo, **chưa sửa code và chưa đo sau sửa**. Mức cải thiện khi bỏ hàng đợi bộ đếm là chưa biết; CPU BE có thể thành giới hạn kế tiếp.
- `pg_stat_statements` tính cả làm nóng và tăng tải, không chỉ 15 phút giữ tải.
