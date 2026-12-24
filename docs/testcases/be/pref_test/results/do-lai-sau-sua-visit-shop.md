# Đo lại visit và shop sau khi sửa — 23/12/2026

Lô `20261223-2242_*_sau-sua`: C2, 500 VU, giữ 15 phút, seed lại trước mỗi lần, mỗi kịch bản 1 lần. So với lô trước sửa `20261223-2031_*` và lô sáng `20261223-1059_*`.

Đã sửa: (1) mã lượt khám, đơn, đơn online, giao dịch online lấy từ sequence; (2) `GET /visits` nhận `page` / `size`. Kịch bản `visit-phan-trang` gửi `page=0&size=20` khi xem theo ngày.

> **Trạng thái code:** sau lần đo này, phần sequence (V79) đã được gỡ khỏi code ngày 23/12/2026; phần phân trang vẫn giữ. Số liệu "sau" dưới đây đo khi còn cả hai.

> **Đổi ngưỡng ngày 24/12/2026, sau khi đã đo:** p95 đọc ≤ 1 000 ms (trước 500), p95 ghi / xác thực ≤ 2 000 ms (trước 1 000), p99 ≤ 5 000 ms (trước 2 000). Kết luận đạt / không đạt được chấm lại từ `summary.json`; số đo giữ nguyên. Hai kết luận 0 / 14 và 0 / 13 dưới đây không đổi.

## 1. Kết luận

1. **Hai sửa đổi làm đúng việc của chúng:** hết hàng đợi ở bộ đếm, danh sách theo ngày không còn là API chậm nhất.
2. **Nhưng cả hai module vẫn không đạt:** visit 0 / 14, shop 0 / 13. p95 phía BE chỉ giảm 19 % (visit) và 14 % (shop), nằm trong mức dao động giữa các lần đo (tới khoảng 40 %, ADR-0177), nên chưa thể coi là nhanh hơn chắc chắn.
3. **Kết luận trước "bộ đếm là nguyên nhân chính" là sai.** Bỏ khóa đi, kết nối vẫn bị giữ hết: khoảng 19 trong 30 phiên mở transaction nhưng đang chờ BE. Giả thuyết phù hợp nhất hiện nay là **thiếu CPU ở BE**.

## 2. Số liệu

| | visit trước | visit sau | shop sáng | shop tối, trước | shop sau |
|---|---|---|---|---|---|
| Req/s | 169 | 179 | 216 | 168 | 176 |
| Trung bình phía BE (ms) | 842 | 676 | 201 | 771 | 617 |
| p95 phía BE (ms) | 2 606 | 2 104 | 764 | 2 460 | 2 118 |
| Chờ kết nối tb (ms) | 615 | 433 | 78 | 552 | 388 |
| Phiên chờ khóa tb | 6,4 | 0,0 | – | 16,6 | 0,07 |
| Phiên mở transaction, chờ BE tb | 15,4 | 19,4 | – | 5,7 | 18,5 |
| Tổng thời gian câu lệnh DB (s) | 7 304 | 575 | – | 20 307 | 1 807 |
| GC (s) / full GC | 95 / 50 | 28 / 1 | 20 / 0 | 25 / 1 | 24 / 1 |
| CPU BE tb | 96 % | 97 % | 96 % | 96 % | 97 % |

p95 đo ở k6 của các API được nhắm tới (ms):

| API | Trước | Sau |
|---|---|---|
| KB-01 tiếp nhận | 3 809 | 2 501 |
| KB-02 theo ngày | 4 188 | 2 439 |
| SH-05 đặt đơn | 4 056 | 2 760 |
| SH-10 xác nhận chuyển khoản | 5 827 | 2 747 |

Bốn API này nay chậm ngang các API khác cùng module (p95 khoảng 2 200–2 700), tức phần chậm riêng đã hết, còn lại là phần chậm chung.

Đối chứng: `visit-khong-ngay` (trước sửa, còn khóa) có trung bình 492 ms, tốt hơn visit sau sửa (676 ms). Vậy bỏ khóa không cho lợi ích chung đo được.

## 3. Vì sao nghĩ là CPU

500 VU nghỉ trung bình 2 giây nên tạo tối đa khoảng 250 req/s. Với 2,5 CPU, BE phải tốn không quá khoảng 10 ms CPU mỗi request mới kịp.

| Module | CPU mỗi request (ms) | Kết quả |
|---|---|---|
| appointment | 9,2 | đạt |
| payment | 9,6 | đạt |
| boarding | 10,2 | đạt |
| shop sáng | 11,1 | đạt, SH-10 trượt riêng |
| visit sau sửa | 13,5 | trượt |
| shop sau sửa | 13,7 | trượt |

Vượt mức này thì request dồn lại, transaction kéo dài và pool cạn. Đây là tương quan, **chưa phải bằng chứng**. Cách kiểm: tăng CPU BE, giữ nguyên phần còn lại; hoặc profile để biết CPU tốn ở đâu.

## 4. Giới hạn

- Mỗi kịch bản 1 lần. visit đo gộp hai sửa đổi nên không tách được đóng góp của từng cái.
- Chạy 22:47–23:31, ngoài khung 08:00–22:30 của kịch bản (`-AnyTime`). Cả hai kịch bản không dùng lịch hẹn, nhưng job ST05 có thể đã xử lý lịch hẹn seed khung 22:30–23:30.
- Redis chậm hơn lô trước (đọc tb 59 và 35 ms, so với 28 và 9 ms), chưa rõ vì sao; có thể máy chậm hơn vào cuối buổi.
- FE hiện chưa gửi `page` / `size`, nên hệ thống thật chưa hưởng phần phân trang.
- 0 lỗi 5xx, 0 luồng hỏng; 12 949 đơn và 12 949 đơn online ở lần shop không trùng mã.

## 5. Bổ sung 24/12: đã tăng CPU để kiểm giả thuyết

- **visit: phù hợp với giả thuyết thiếu CPU.** Có phân trang và 4 CPU thì đạt 14 / 14 API, p95 phía BE 2 104 → 584 ms. Chỉ tăng lên 3,5 CPU mà không phân trang vẫn 0 / 14. Xem [nguyen-nhan-nghen-visit.md](./nguyen-nhan-nghen-visit.md).
- **shop: chưa kết luận được.**

| shop, 500 VU, còn khóa bộ đếm | 2,5 CPU sáng 23/12 | 2,5 CPU tối 23/12 | 3,5 CPU | 4 CPU |
|---|---|---|---|---|
| Trung bình phía BE (ms) | 201 | 771 | 150 | 324 |
| p95 phía BE (ms) | 764 | 2 460 | 624 | 1 196 |
| CPU BE tb | 96 % | 96 % | 76 % | 68 % |
| Kết nối bận tb / 30 | 22,4 | 28,3 | 15,8 | 27,1 |
| Chờ kết nối tb (ms) | 78 | 552 | 55 | 172 |
| API đạt | 12 / 13 | 0 / 13 | 12 / 13 | 11 / 13 |

Ở 4 CPU, BE còn dư CPU mà kết nối vẫn gần cạn, nên thiếu CPU không giải thích được phần chậm còn lại của shop. SH-05 và SH-10 là hai API lấy mã từ bộ đếm, nên khóa bộ đếm có thể lại là giới hạn khi đã đủ CPU; cần đo lặp lại mới biết.
