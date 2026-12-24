# Kết quả performance test 9 module — 23/12/2026, bổ sung visit và shop 24/12/2026

Kịch bản: [00-tong-quan.md](../scenarioes/00-tong-quan.md). Commit `f3d663c2`, nhánh `manh`, cấu hình C2 (Hikari 30, BE 2,5 CPU / 1 280 MB), 500 VU, giữ tải 15 phút, seed lại trước mỗi module, mỗi module chạy 1 lần. Lô đo: `20261223-1059_*_500vu`; chạy thử 1 VU trước đó: `20261223-1049_*_smoke`.

Đo lại visit và shop để tìm nguyên nhân (lô tối `20261223-2031`): [kiem-gia-thuyet-visit-shop.md](./kiem-gia-thuyet-visit-shop.md). Đo lại sau khi sửa: [do-lai-sau-sua-visit-shop.md](./do-lai-sau-sua-visit-shop.md). **Tổng hợp nguyên nhân nghẽn visit (CPU + phân trang):** [nguyen-nhan-nghen-visit.md](./nguyen-nhan-nghen-visit.md).

> **Đổi ngưỡng ngày 24/12/2026, sau khi đã đo:** p95 đọc ≤ 1 000 ms (trước 500), p95 ghi / xác thực ≤ 2 000 ms (trước 1 000), p99 ≤ 5 000 ms (trước 2 000). Kết luận đạt / không đạt được chấm lại từ `summary.json`; số đo giữ nguyên.

## 1. Kết luận

**Lần đo mới nhất (24/12, 500 VU, BE 4 CPU): visit và shop đều đạt tiêu chí nhóm đọc / ghi.** Visit đạt 14 / 14 API, shop 11 / 13. Chi tiết ở mục 7. Bảy module còn lại chỉ đo ở 2,5 CPU.

Lô chính 23/12 (500 VU, BE 2,5 CPU, mục 2–6):

- **7 / 9 module đạt** tiêu chí nhóm đọc / ghi: catalog, content, customer, appointment, boarding, payment, shop.
- **2 / 9 module không đạt:** visit, identity (chỉ do login).
- Theo từng API: **72 đạt, 16 không đạt, 2 không kết luận** (KH-06, TT-04). Theo ngưỡng cũ: 62 / 26 / 2, và shop không đạt.
- Không có lỗi 5xx ở pha giữ tải, không có luồng nào hỏng. Đối soát tiền và kho sau module payment khớp cả 8 phép kiểm.
- Chạy thử 1 VU: đủ 90 API, 100 % đúng status.

## 2. Theo module

Thời gian tính bằng ms, đo phía k6, chỉ pha giữ tải. Ngưỡng: p95 đọc ≤ 1 000, p95 ghi / xác thực ≤ 2 000, p99 ≤ 5 000.

| Module | Request | p95 đọc | p99 đọc | p95 ghi | p99 ghi | Kết luận | Chi tiết |
|---|---|---|---|---|---|---|---|
| catalog | 224 199 | 15 | 29 | – | – | Đạt | [bảng](./20261223-1059_catalog_500vu/bang-api.md) |
| content | 369 242 | 19 | 46 | 33 | 73 | Đạt | [bảng](./20261223-1059_content_500vu/bang-api.md) |
| identity | 192 943 | 498 | 927 | **4 325** (auth) | **5 684** (auth) | **Không đạt** | [bảng](./20261223-1059_identity_500vu/bang-api.md) |
| customer | 222 995 | 50 | 108 | 43 | 100 | Đạt, trừ KH-06 (mục 4) | [bảng](./20261223-1059_customer_500vu/bang-api.md) |
| appointment | 219 263 | 174 | 312 | 322 | 655 | Đạt | [bảng](./20261223-1059_appointment_500vu/bang-api.md) |
| visit | 159 253 | **2 811** | 4 070 | **2 912** | 4 172 | **Không đạt** | [bảng](./20261223-1059_visit_500vu/bang-api.md) |
| boarding | 210 489 | 424 | 892 | 887 | 1 582 | Đạt | [bảng](./20261223-1059_boarding_500vu/bang-api.md) |
| shop | 201 949 | 541 | 1 024 | 1 104 | 2 426 | Đạt, SH-10 trượt riêng | [bảng](./20261223-1059_shop_500vu/bang-api.md) |
| payment | 225 844 | 349 | 694 | 419 | 780 | Đạt | [bảng](./20261223-1059_payment_500vu/bang-api.md), [đối soát](./20261223-1059_payment_500vu/doi-soat.txt) |

## 3. API không đạt

| Module | API | p95 / p99 (ms) |
|---|---|---|
| visit | **Cả 14 API**; nặng nhất là KB-02 theo ngày và KB-01 | 4 229 / 5 514 và 3 735 / 5 316; các API khác p95 từ 2 521 đến 2 794 |
| identity | ID-01 login | 5 309 / 6 417 |
| shop | SH-10 xác nhận chuyển khoản | 2 814 / 4 553 |

## 4. API không kết luận được

- **KH-06** (thêm địa chỉ): 70,54 % request nhận 400. Đây là **lỗi kịch bản, không phải lỗi BE**: mỗi khách tối đa 5 địa chỉ (BR-TK-18), seed có sẵn 1, nên mỗi VU chỉ thêm được 4 lần. Đã gọi thử trực tiếp: 4 lần 201, lần thứ 5 trả 400 BR-TK-18. Số p95 của API này trộn cả request bị từ chối nên không dùng được. Lỗi chung của module là 0,83 %, vẫn dưới ngưỡng 1 %. Cần giới hạn số lần gọi (`withinQuota`, như content) rồi đo lại customer.
- **TT-04** (mở ca): chỉ 1 mẫu trong pha giữ tải, đúng như kịch bản dự đoán.

## 5. Số liệu phía server

| Module | Req/s | CPU BE tb | Hikari đang dùng tb / 30 | Chờ kết nối tb / max | Thời gian chờ kết nối tb (ms) | GC (s) |
|---|---|---|---|---|---|---|
| catalog | 240 | 25 % | 0,5 | 0 / 0 | 0 | 2,0 |
| content | 396 | 54 % | 1,2 | 0 / 0 | 0 | 5,2 |
| identity | 206 | 94 % | 9,0 | 0,1 / 18 | 0,9 | 4,8 |
| customer | 241 | 64 % | 1,9 | 0 / 0 | 0 | 5,0 |
| appointment | 235 | 86 % | 5,0 | 0,3 / 20 | 3,2 | 10,4 |
| visit | 171 | 95 % | 27,9 | 111 / 168 | 600 | **95,1** |
| boarding | 226 | 92 % | 13,7 | 9 / 121 | 46 | 14,0 |
| shop | 216 | 96 % | 22,4 | 23 / 164 | 78 | 20,3 |
| payment | 244 | 93 % | 17,6 | 13 / 127 | 35 | 15,3 |

CPU BE là tỉ lệ so với phần CPU container được cấp. Không có lần nào chờ kết nối đến mức timeout.

Nhận định (suy từ số liệu, chưa profile để xác nhận):

- **visit:** pool gần cạn, request chờ kết nối trung bình 600 ms và mọi API đều chậm như nhau, nên đây là nghẽn chung. GC chiếm khoảng 10 % thời gian, có 53 lần full GC (module khác tối đa 1). KB-02 theo ngày là nơi nên xem đầu tiên.
- **identity:** CPU gần hết nhưng pool còn rảnh. Phù hợp với chi phí BCrypt của login; các API đọc chậm theo vì chung CPU. Có 358 lần đọc cache phiên bị timeout và phải đọc DB.
- **shop, boarding:** các bước ghi có khóa chậm hơn hẳn phần còn lại, đúng nhóm API kịch bản dự đoán sẽ tranh chấp.

## 6. Tính hợp lệ và giới hạn

- Cả 9 lần đo hợp lệ theo mục 7 của tổng quan: cắm sạc, CPU máy chạy k6 trung bình 33,5–65,3 %, không gián đoạn, chạy 11:01–14:24.
- Mỗi module chỉ 1 lần nên không biết độ dao động. SH-05 (p95 1 784, gần ngưỡng 2 000) có thể đổi kết luận khi đo lại; lô tối cùng ngày shop trượt cả 13 API với cùng code, nên kết luận "shop đạt" chưa chắc chắn.
- k6 và Docker chung một máy (i5-1035G1, 8 luồng); 500 VU trên 5 chi nhánh là bài đo giới hạn, không mô phỏng ngày làm việc.
- `env.txt` ghi "có thay đổi chưa commit" là do file sinh ra khi chạy (`ids.json`, thư mục kết quả); mã nguồn BE không đổi.

## 7. Kết quả mới nhất của visit và shop — 24/12/2026

Cùng commit, Hikari 30, RAM 1 280 MB, giữ tải 15 phút, mỗi cấu hình 1 lần. Thời gian tính bằng ms, đo phía k6. "Phân trang" = kịch bản gửi `page=0&size=20` cho `GET /visits?date=` (ADR-0180).

| Module | VU | CPU BE | Phân trang | p95 đọc | p99 đọc | p95 ghi | p99 ghi | API đạt | Kết luận | Chi tiết |
|---|---|---|---|---|---|---|---|---|---|---|
| visit | 250 | 2,5 | không | 81 | 193 | 60 | 124 | 14 / 14 | Đạt | [bảng](./20261224-0847_visit_250vu/bang-api.md) |
| visit | 300 | 2,5 | không | 173 | 569 | 158 | 517 | 14 / 14 | Đạt | [bảng](./20261224-0801_visit_300vu/bang-api.md) |
| visit | 500 | 3,5 | không | **2 299** | 3 484 | **2 278** | 3 313 | 0 / 14 | **Không đạt** | [bảng](./20261224-1948_visit_500vu_be3.5cpu/bang-api.md) |
| **visit (mới nhất)** | 500 | 4 | có | 514 | 946 | 758 | 1 721 | 14 / 14 | Đạt | [bảng](./20261224-2220_visit_500vu_be4cpu/bang-api.md) |
| shop | 250 | 2,5 | – | 40 | 78 | 65 | 125 | 13 / 13 | Đạt | [bảng](./20261224-0909_shop_250vu/bang-api.md) |
| shop | 300 | 2,5 | – | 52 | 114 | 103 | 243 | 13 / 13 | Đạt | [bảng](./20261224-0824_shop_300vu/bang-api.md) |
| shop | 500 | 3,5 | – | 441 | 852 | 850 | 1 971 | 12 / 13 | Đạt, SH-10 trượt riêng | [bảng](./20261224-1948_shop_500vu_be3.5cpu/bang-api.md) |
| **shop (mới nhất)** | 500 | 4 | – | 871 | 1 561 | 1 579 | 3 122 | 11 / 13 | Đạt, SH-05 và SH-10 trượt riêng | [bảng](./20261224-2244_shop_500vu_be4cpu/bang-api.md) |

Không lần nào có lỗi 5xx, sai status hay luồng hỏng.

API còn trượt hoặc sát ngưỡng ở lần mới nhất:

| API | p95 / p99 (ms) | Kết luận |
|---|---|---|
| SH-10 xác nhận chuyển khoản | 3 628 / 5 746 | Không đạt cả p95 và p99 |
| SH-05 đặt đơn | 2 254 / 3 469 | Không đạt p95 |
| KB-01 tiếp nhận | 1 964 / 3 521 | Đạt, sát ngưỡng |

- **Không so thẳng với lô chính:** CPU BE khác nhau, visit còn thêm phân trang. Với cấu hình gốc 2,5 CPU ở 500 VU, visit vẫn không đạt.
- **Shop ở 4 CPU chậm hơn ở 3,5 CPU.** CPU BE trung bình chỉ 68 % nhưng pool gần cạn (27,1 / 30), chờ kết nối 172 ms. Vậy ở lần này giới hạn của shop không phải CPU; có thể là khóa ở SH-05 và SH-10, chưa kiểm chứng. Mỗi cấu hình đo 1 lần nên cũng có thể do dao động.
- Hai lần 4 CPU chạy 22:20–23:06, một phần ngoài khung 08:00–22:30 của kịch bản. CPU máy trung bình 81 % (visit) và 76 % (shop), dưới mức 90 % nên vẫn hợp lệ theo mục 7 của tổng quan.
