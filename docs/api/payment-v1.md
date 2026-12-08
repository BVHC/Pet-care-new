# Online Payment API v1 (tầng 3) — Pet Care v16

> **Module:** TG (thanh toán online) · **Owner:** BE-2. Tạo giao dịch thanh toán online cho đơn, nhận kết quả từ cổng (callback). Trung lập với cổng: chọn VNPay / ZaloPay / MoMo là việc của nhóm. **Đặc tả bổ sung GĐ2, đã duyệt ở T54 (Hiến, 5/11/2026). #1–#3 cài ở UC63 (ADR-0159, một merchant VNPay cho cả chuỗi; BE-1 viết cho BE-2, chờ BE-2 xác nhận). #4–#6 (đối soát, ST14) bỏ ở ADR-0162.**
> **Nguồn chân lý:** 01 UC63, ST11; 08-tang3-be2-spec.md §C (BR-TG-06…09; 03 #15 Giao dịch thanh toán online); 05 bổ sung payment_transactions.
> **Contract máy đọc:** [`./openapi/payment-v1.yaml`](./openapi/payment-v1.yaml) — sinh cùng lúc với file này nên luôn khớp.

**Legend:** `CONFIRMED` = có trong docs · `ASSUMPTION (A#)` = suy luận ít phát minh nhất · `TBD (Q#)` = cần quyết định (mục E). Method/path/shape là **PROPOSED** theo quy ước chung ở [`00-method.md`](./00-method.md); envelope, mã lỗi, phân trang, kiểu dữ liệu theo mục 3 của file đó.

**Đóng băng phạm vi (không có endpoint):**
- Đăng ký sandbox, mã website (`vnp_TmnCode`) và khóa bí mật là cấu hình môi trường (`PAYMENT_*`, `docs/payment-gateway-setup.md`), không nằm trong hợp đồng này. Callback theo đúng định dạng IPN của VNPay (ADR-0159).
- ST11 (hết hạn giao dịch) là tác vụ hệ thống, không có endpoint. Không có đối soát với cổng (ST14 bỏ ở ADR-0162): kết quả thanh toán chỉ tin từ IPN.
- Không có hoàn tiền (ADR-0156): giao dịch thành công về muộn chỉ được ghi log, xử lý tay (ADR-0162).

---

## A. Danh sách endpoint (4)

| # | Endpoint | Thao tác | Use case | Rule |
|---|---|---|---|---|
| 1 | `POST /me/online-orders/{onlineOrderId}/pay` | Bắt đầu thanh toán đơn online | UC63 | BR-TG-06, 09, 11 |
| 2 | `GET /me/payment-transactions/{transactionId}` | Trạng thái giao dịch của tôi | UC63 | BR-TG-06 |
| 3 | `GET /public/payment-gateway/callback` | Nhận kết quả thanh toán từ cổng | UC63 | BR-TG-07, 08, 09 |
| 4 | `POST /public/payment-gateway/sepay-webhook` | Nhận webhook biến động số dư SePay (VietQR) | UC63 | BR-TG-07, 08 |

---

## B. Ma trận thiết kế

| Thao tác | Actor | Quyền / phạm vi | Chuyển trạng thái | Idempotent | Ghi chú |
|---|---|---|---|---|---|
| Bắt đầu thanh toán đơn online | A02 | CUSTOMER, chỉ đơn của mình | — → PENDING (Giao dịch#1) | — | Giao diện chuyển khách tới `redirectUrl`. Kết quả chỉ tin từ callback đã ký (A3). |
| Trạng thái giao dịch của tôi | A02 | CUSTOMER, chỉ đơn của mình | — | — | Trang kết quả sau khi quay lại từ cổng hỏi endpoint này. |
| Nhận kết quả thanh toán từ cổng | S02 | Public, kiểm chữ ký | PENDING → SUCCEEDED / FAILED (Giao dịch#2, #3) | Có | IPN của VNPay: luôn HTTP 200 với `{RspCode, Message}` (không bọc envelope, không có lỗi 4xx). Idempotent theo mã tham chiếu: gọi lại sau khi đã ghi trả `02` và không đổi gì. Số tiền lệch → `FAILED`, `04` (BR-TG-08). Lỗi giữa chừng → rollback, `99`, VNPay gọi lại. |
| Nhận webhook biến động số dư SePay (VietQR) | S02 | Public, kiểm header `Authorization: Apikey` | PENDING → SUCCEEDED / FAILED (Giao dịch#2, #3) | Có | SePay gọi POST kèm `Authorization: Apikey <SEPAY_WEBHOOK_API_KEY>`. Tách mã `TT...` từ `code` / `content` / `description`, kiểm tra `transferType = in` và số tiền khớp rồi áp dụng cùng `PaymentOutcomeApplier`. |

---

## C. Chi tiết endpoint

### Online payment

- **`POST /me/online-orders/{onlineOrderId}/pay`** — Bắt đầu thanh toán đơn online. Response `201` `PaymentSession`. Lỗi: `400` `BR-TG-06` đơn đã quá hạn thanh toán (`BR-BH-12`) · `401` · `403` · `404` · `409` Đơn không ở `PENDING_PAYMENT` · đã có giao dịch `PENDING` (`BR-TG-06`).
- **`GET /me/payment-transactions/{transactionId}`** — Trạng thái giao dịch của tôi. Response `200` `PaymentTransaction`. Lỗi: `400` · `401` · `403` · `404` Không tìm thấy giao dịch — cả khi thuộc người khác.
### Gateway callback

- **`GET /public/payment-gateway/callback`** — Nhận kết quả thanh toán từ cổng. Public. Query: `vnp_TmnCode`, `vnp_TxnRef`, `vnp_Amount`, `vnp_ResponseCode`, `vnp_TransactionStatus?`, `vnp_TransactionNo?`, `vnp_PayDate?`, `vnp_SecureHash`. Response `200` `VnpayIpnAck`.
- **`POST /public/payment-gateway/sepay-webhook`** — Nhận webhook biến động số dư SePay (VietQR). Public. Request `SepayWebhookPayload` (tùy chọn). Response `200` `SepayWebhookAck`.

### Schema

Trường có `?` là không bắt buộc / có thể null. Kiểu `email`, `date`, `datetime`… theo mục 3 của `00-method.md`.

- **`PaymentTransactionStatus`** — enum: `PENDING`, `SUCCEEDED`, `FAILED`, `EXPIRED`, `CANCELLED`. 03 #15
- **`PaymentSession`** — {`transactionId`: int64, `code`: string, `amount`: int64, `redirectUrl`: string, `expiresAt`: date-time}
- **`VietQrInfo`** — {`qrImageUrl`: string, `bankBin`: string, `bankName`: string, `accountNo`: string, `accountName`: string, `transferContent`: string}
- **`PaymentTransaction`** — {`transactionId`: int64, `onlineOrderId`: int64, `status`: PaymentTransactionStatus, `amount`: int64, `expiresAt`: date-time, `paidAt?`: date-time, `failureReason?`: string, `vietQr?`: VietQrInfo}
- **`SepayWebhookPayload`** — {`id?`: int64, `gateway?`: string, `transactionDate?`: string, `accountNumber?`: string, `code?`: string, `content?`: string, `transferType?`: string, `transferAmount?`: int64, `referenceCode?`: string, `description?`: string}
- **`SepayWebhookAck`** — {`success`: boolean, `message`: string}
- **`VnpayIpnAck`** — {`RspCode`: string, `Message`: string}

---

## D. Bảo mật & độ tin cậy

1. `POST /me/online-orders/{onlineOrderId}/pay` chỉ CUSTOMER và chỉ đơn của mình; đơn người khác trả 404 (ADR-0006).
2. Callback là **công khai** (ADR-0005) nhưng chỉ xử lý khi chữ ký HMAC-SHA512 (`vnp_SecureHash`) hợp lệ và `vnp_TmnCode` đúng mã website của hệ thống; idempotent theo `vnp_TxnRef`. Chữ ký sai trả `RspCode 97` và không ghi gì ngoài log (BR-TG-07). Khóa bí mật của cổng chỉ ở biến môi trường.
3. Số tiền cổng báo phải khớp số tiền giao dịch; lệch thì `FAILED` (`RspCode 04`) và ghi log, không tự đánh dấu đơn đã trả (BR-TG-08).

---

## E. Giả định & câu hỏi mở

| ID | Giả định | Lý do |
|---|---|---|
| A1 | Callback theo định dạng IPN của VNPay (GET, tham số `vnp_*`, phản hồi `{RspCode, Message}` không bọc envelope); đổi cổng thì đổi endpoint này | IPN thật của VNPay là GET và chờ RspCode (ADR-0159, thay dạng chung `GatewayCallbackRequest` của bản T54) |
| A2 | Chỉ một cổng được tích hợp ở GĐ2 | YAGNI; 08 §C |
| A3 | Khách quay lại từ cổng thì giao diện hỏi `GET /me/payment-transactions/{id}` (không tin tham số trên URL quay về) | Kết quả chỉ tin từ callback đã ký |

| ID | Câu hỏi | Trạng thái | Gốc |
|---|---|---|---|
| Q1 | Chọn VNPay, ZaloPay hay MoMo và đăng ký tài khoản sandbox | Đã chốt: VNPay; đăng ký sandbox là phụ thuộc bên ngoài (08 §G, ADR-0137) | time.md T65 |
| Q2 | Có giới hạn IP của cổng được gọi callback không | Đã chốt: không allowlist IP, tin chữ ký HMAC-SHA512 + số tiền + idempotent (08 §G, ADR-0137 D4) | BR-TG-07 |
| Q3 | Cổng có hỗ trợ hủy phiên chưa thanh toán không | Đã chốt: VNPay không hủy được phiên; giao dịch hết hạn bằng ST11 (08 §G, ADR-0137 D3) | 03 #15 Giao dịch#5 |

---

## F. OpenAPI 3.1

[`./openapi/payment-v1.yaml`](./openapi/payment-v1.yaml)
