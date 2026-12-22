# shop — 13 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo mua hàng online từ giỏ đến khi nhận hàng, với 1 000 sản phẩm và tồn kho giữ theo lô.

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Status | Vì sao chọn |
|---|---|---|---|---|---|
| SH-01 | `GET /api/me/cart` | Khách | read | 200 | Mở giỏ |
| SH-02 | `PUT /api/me/cart/items/{productId}` | Khách | write | 200 | Thêm hàng, gọi nhiều nhất trong nhóm ghi |
| SH-03 | `GET /api/me/online-orders/fulfillment-branches` | Khách | read | 200 | Chọn chi nhánh đủ hàng |
| SH-04 | `GET /api/me/online-orders/quote` | Khách | read | 200 | Tính tiền và phí giao |
| SH-05 | `POST /api/me/online-orders` | Khách | write | 201 | Đặt đơn, giữ hàng |
| SH-06 | `GET /api/me/online-orders` | Khách | read | 200 | Đơn của tôi |
| SH-07 | `POST /api/me/online-orders/{onlineOrderId}/cancel` | Khách | write | 200 | Hủy đơn, nhả hàng |
| SH-08 | `POST /api/me/online-orders/{onlineOrderId}/confirm-received` | Khách | write | 200 | Kết thúc đơn |
| SH-09 | `GET /api/online-orders` | Lễ tân, quản lý | read | 200 | Danh sách việc của chi nhánh |
| SH-10 | `POST /api/online-orders/{onlineOrderId}/confirm-transfer` | Lễ tân | write | 200 | Xác nhận tiền, xuất kho FEFO |
| SH-11 | `POST /api/online-orders/{onlineOrderId}/start-processing` | Lễ tân | write | 200 | Bắt đầu chuẩn bị |
| SH-12 | `POST /api/online-orders/{onlineOrderId}/ship` | Lễ tân | write | 200 | Bàn giao vận chuyển |
| SH-13 | `POST /api/online-orders/{onlineOrderId}/mark-delivered` | Lễ tân | write | 200 | Đã giao |

## 2. Luồng

**Luồng A — mua hàng, 400 VU** (`kh0001`–`kh0400`). Mỗi VU đóng cả vai khách và lễ tân của chi nhánh xử lý.

| Bước | Gọi | Nội dung |
|---|---|---|
| 1 | SH-02 × 1–4 | Sản phẩm khác nhau, số lượng 1–3 |
| 2 | SH-01, SH-03 | Kiểm giỏ, lấy chi nhánh đủ hàng |
| 3 | SH-04 | `branchId`, `addressId` |
| 4 | SH-05 | `{branchId, addressId, paymentMethod}`; VietQR 75 %, COD 25 % |
| 5a (VietQR) | SH-10 → SH-11 → SH-12 → SH-13 → SH-08 | `ship` cần `{carrier, trackingCode}` |
| 5b (COD) | SH-07 | `{reason}`; đơn COD còn ở `PROCESSING` nên khách hủy được (ADR-0174) |
| 6 | SH-06 | `page=0, size=20` |

**Luồng B — chỉ xem, 100 VU:** SH-09 60 % (không tham số hoặc `status=DELIVERED`), SH-01 20 %, SH-06 20 %. Phần khách dùng `kh0401`–`kh0500`.

## 3. Dữ liệu và va chạm

- Mỗi khách một giỏ và mỗi VU một khách, nên không tranh chấp giỏ.
- Chọn sản phẩm: 70 % vào 100 mặt hàng bán chạy, 30 % vào 900 mặt hàng còn lại. Chỉ hàng thường; thuốc và vaccine bị từ chối (BR-BH-07).
- VU dùng chi nhánh `v % 5` làm nơi xử lý, vì lễ tân chỉ thao tác được đơn của chi nhánh mình.
- `confirm-transfer` chỉ nhận đơn VietQR đang chờ thanh toán. Không cần gọi `/pay` trước (ADR-0175).
- Đặt đơn dọn giỏ. Nếu SH-05 lỗi, hàng còn trong giỏ; lượt sau dùng tiếp giỏ đó, trần là 30 dòng.
- Tồn kho 1 000 000 / lô nên không hết hàng.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| SH-05 khóa mọi lô của các sản phẩm trong giỏ, giữ đến hết transaction | p95 tăng theo số dòng trong giỏ; chờ khóa ở `stock_lots` |
| SH-05 lấy hai mã liên tiếp từ `document_counters`, chung toàn chuỗi | Các lượt đặt xếp hàng dù khác chi nhánh |
| SH-10 xuất kho FEFO, ghi audit và thông báo | Là API nhân viên chậm nhất |
| SH-03 kiểm tồn ở từng chi nhánh | Số câu SQL tăng theo số chi nhánh |

Báo thêm **số đơn hoàn tất / phút** và số đơn hủy / phút.
