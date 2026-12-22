# payment (gồm thu ngân) — 11 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo hai đường thu tiền: VietQR online và thu tại quầy. Sai ở đây là sai tiền, nên ngoài độ trễ còn phải đối soát dữ liệu sau khi đo.

## 1. API

| Mã | Endpoint | Module | Vai trò gọi | Loại | Status | Vì sao chọn |
|---|---|---|---|---|---|---|
| TT-01 | `POST /api/me/online-orders/{onlineOrderId}/pay` | payment | Khách | write | 201 | Tạo phiên trả tiền |
| TT-02 | `GET /api/me/payment-transactions/{transactionId}` | payment | Khách | read | 200 | FE hỏi lại mỗi 3 giây |
| TT-03 | `POST /api/public/payment-gateway/sepay-webhook` | payment | SePay (k6 giả lập) | write | 200 | Xác nhận tiền vào, xuất kho |
| TT-04 | `POST /api/cashier-shifts` | sales | Lễ tân | write | 201, 409 | Mở ca, điều kiện để thu |
| TT-05 | `GET /api/me/cashier-shift` | sales | Lễ tân | read | 200 | Màn thu ngân |
| TT-06 | `GET /api/orders` | sales | Lễ tân | read | 200 | Danh sách chờ thu |
| TT-07 | `GET /api/orders/{orderId}` | sales | Lễ tân | read | 200 | Chi tiết đơn |
| TT-08 | `POST /api/orders/{orderId}/lines` | sales | Lễ tân | write | 201 | Thêm hàng vào đơn |
| TT-09 | `POST /api/payments/preview` | sales | Lễ tân | read | 200 | Kiểm tiền và tồn trước khi thu |
| TT-10 | `POST /api/payments` | sales | Lễ tân | write | 201 | Thu tiền, trừ kho FEFO |
| TT-11 | `GET /api/payments/{paymentId}` | sales | Lễ tân | read | 200 | In phiếu thu |

## 2. Luồng

**Luồng A — trả online VietQR, 200 VU** (`kh0001`–`kh0200`):

| Bước | Gọi | Nội dung |
|---|---|---|
| 1 | `PUT /api/me/cart/items/{productId}`, `POST /api/me/online-orders` (**support**) | 1–2 sản phẩm, `paymentMethod: VIETQR` |
| 2 | TT-01 | Trả về `code` dạng `TT…`, số tiền, mã giao dịch |
| 3 | TT-02 × 2 | Cách nhau 3 giây, trạng thái `PENDING` |
| 4 | TT-03 | Header `Authorization: Apikey <khóa giả>`; body `{id, accountNumber, content: "<code>", transferType: "in", transferAmount}` |
| 5 | TT-02 | Phải là `SUCCEEDED` |

**Luồng B — thu tại quầy, 300 VU** (100 lễ tân, 3 VU / lễ tân):

| Bước | Gọi | Nội dung |
|---|---|---|
| 0 | TT-04 | Một lần khi VU bắt đầu, `{afterHours: false}`; 409 nghĩa là ca đã mở |
| 1 | TT-05 (30 % số lượt), TT-06 | `status=PENDING`, `size=20` |
| 2 | `POST /api/orders` (**support**) | Đơn bán lẻ cho một khách tại quầy |
| 3 | TT-08 × 1–3 | `{lineType: "GOODS", productId, quantity}` |
| 4 | `POST /api/orders/{orderId}/close` (**support**) | Đơn sang chờ thu |
| 5 | TT-07, TT-09 | Lấy tổng tiền |
| 6 | TT-10 | `{orderIds, method, amount}`; tiền mặt 60 %, chuyển khoản 40 % |
| 7 | TT-11 | Phiếu vừa thu |

## 3. Dữ liệu và va chạm

- **TT-03 trả 200 cả khi bỏ qua giao dịch**, ví dụ sai số tài khoản hoặc không tìm thấy mã. Không được chỉ kiểm status: phải kiểm `message` là `CONFIRMED` và bước 5 là `SUCCEEDED`.
- `id` trong webhook phải khác nhau cho mỗi giao dịch. `transferAmount` phải đúng số tiền (BR-TG-08).
- Mỗi đơn online chỉ có một giao dịch chờ (BR-TG-06). Giao dịch sống 15 phút, dư cho một lượt.
- TT-04 chỉ có tối đa khoảng 100 lần 201, còn lại là 409, nên **không đủ mẫu** để kết luận p95. Phần lớn rơi vào lúc tăng tải. Báo số riêng.
- Ba VU chung một ca không chặn nhau: thu tiền chỉ khóa chia sẻ dòng ca.
- TT-10 gặp 400 `BR-TG-01` nghĩa là ca đã bị đóng; mở lại ca và thu lại một lần.
- TT-10 sai số tiền trả 400 `BR-TG-02`, nên luôn lấy tổng từ TT-09.
- Không đo webhook gửi lặp trong bài này. Đó là bài kiểm tính đúng, nên làm ở IT.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| Mã phiếu thu (`PT`), mã đơn và mã giao dịch đều qua `document_counters`; TT-10 còn lấy mã **sau** khi đã khóa lô hàng | TT-10 chậm nhất, chờ khóa trên hai bảng |
| TT-10 khóa lô của mọi sản phẩm trong đơn | p95 tăng theo số dòng |
| TT-03 khóa đơn, đơn bán, giao dịch rồi mới xuất kho | p95 của webhook cao hơn TT-01 |
| TT-06 đếm và phân trang trên hơn 20 000 đơn cũ | p95 đọc; đơn chờ thu còn lại do luồng hỏng |

## 5. Đối soát sau khi đo

Chạy sau khi tải dừng. Cả bốn điều phải đúng, nếu không thì lần đo được ghi là **có lỗi dữ liệu** dù đạt mọi ngưỡng thời gian:

1. Mỗi đơn quầy `PAID` có đúng một phiếu thu; tổng phiếu thu bằng tổng tiền các đơn.
2. Mỗi đơn online `PAID` có đúng một giao dịch `SUCCEEDED` khớp số tiền gồm phí giao.
3. Tổng số lượng xuất trong `stock_movements` bằng tổng số lượng đã bán; không lô nào âm.
4. Không còn hàng đang giữ (`HELD`) cho đơn đã thanh toán.
