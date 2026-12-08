# ADR-0159: Thanh toán online VNPay (payment-v1 #1–#3) và `OnlineOrderApi` thật

- **Trạng thái:** Proposed (BE-1 viết cho BE-2, 28/11/2026; **chờ BE-2 xác nhận** — `payment`, `shop` là module của BE-2, T65)
- **Liên quan:** 08 §B (FSM #14 cạnh #2), §C (BR-TG-06…09, FSM #15); ADR-0137 D3 (`markPaymentCancelled`), D4 (tin cậy callback); ADR-0145 (thứ tự khóa ghi lên đơn online); ADR-0156 (không hoàn tiền); `PaymentGatewayClient` / `VnpayGatewayClient` của task 127. Thay `OnlineOrderApiPlaceholder` của T55c (ADR-0117).

## Bối cảnh

Khách đặt được đơn online (shop #7) nhưng không trả tiền được: payment-v1 #1–#3 chưa có, `OnlineOrderApi` là placeholder, đơn đứng `PENDING_PAYMENT` tới khi ST10 hủy. Cổng đã chọn là VNPay (ADR-0137), **một merchant cho cả chuỗi** (`vnp_TmnCode` + khóa ở biến môi trường `PAYMENT_*`, không theo chi nhánh).

## Quyết định

| # | Vấn đề | Quyết định |
|---|---|---|
| D1 | Mã giao dịch (`vnp_TxnRef`) | `DocumentCodeGenerator` docType `PAYMENT_TXN`, tiền tố `TT`, bỏ dấu `-` (`TT261100001`); mỗi lần thử một mã mới (VNPay không cho dùng lại) |
| D2 | Hạn giao dịch | `expires_at = now + [CFG] payment.txn_ttl_minutes`, không cắt theo `payment_due_at` |
| D3 | Ký URL trong transaction | `createSession` chỉ tính HMAC tại chỗ, không gọi mạng → chạy trong transaction của #1. **Ngoại lệ có chủ ý** của quy tắc "không gọi provider trong transaction"; `queryTransaction` (ST11) vẫn phải ở ngoài |
| D4 | Thứ tự lỗi #1 | 401 → 403 role → 404 (không có / của khách khác, đọc không khóa) → **409** trạng thái ≠ `PENDING_PAYMENT` → **409** đã có giao dịch `PENDING` → **400 `BR-TG-06`** quá `payment_due_at` |
| D5 | #2 | Chỉ đọc, không hỏi cổng. Local không có IPN công khai thì dùng tunnel (ngrok) |
| D6 | Callback (#3) | Đúng IPN của VNPay: **`GET /api/public/payment-gateway/callback?vnp_*`**, luôn HTTP 200 `{RspCode, Message}` không bọc envelope: `00` ghi nhận · `01` không thấy giao dịch · `02` đã xử lý · `04` sai số tiền · `97` sai chữ ký / sai `vnp_TmnCode` · `99` lỗi khác. Hợp đồng bản T54 (POST JSON `GatewayCallbackRequest`, 400 khi sai chữ ký) bỏ; generator thêm cờ `bare` cho phản hồi không bọc |
| D7 | Lỗi giữa chừng | Không catch trong transaction; `PaymentCallbackFacade` (ngoài transaction) bắt sau rollback → `99`, VNPay gọi lại |
| D8 | Khóa | Xem mục Khóa |
| D9 | Giờ | `paid_at = Instant.now(clock)`; `vnp_CreateDate` = đúng `created_at` của giao dịch (trước đây là "bây giờ" lúc ký, có thể lệch 1 giây so với `querydr` của ST11), định dạng giờ Việt Nam. Container `backend` có `TZ: Asia/Ho_Chi_Minh` như môi trường test |
| D10 | Actor | `consumeReservation` ghi tài khoản của khách đặt đơn; audit `ONLINE_ORDER_PAID` ghi actor hệ thống (`actor(null, null)`) |
| D11 | Kiểm thử | Chỉ unit test (theo yêu cầu); không IT / E2E — E2E làm tay với sandbox + ngrok |

**Kết quả callback:** đơn `PENDING_PAYMENT` + thành công + khớp tiền → `OnlineOrderApi.markPaid` (Order `PAID`, giao dịch `SUCCEEDED`, xuất kho FEFO từ phần giữ, đơn `PAID`, outbox `ONLINE_ORDER_PAID`, audit, `petcare.order.paid` tag `source=ONLINE`). Thành công nhưng đơn đã hủy / đã trả → chỉ giao dịch `SUCCEEDED`, đơn giữ nguyên, không hoàn (ADR-0156), ST14 báo lệch. Lệch tiền → `FAILED` `AMOUNT_MISMATCH` (không thêm `reconciliation_items` tại chỗ vì mục đối soát cần một phiên ST14). Thất bại → `FAILED` `GATEWAY_FAILED` + `markPaymentCancelled` (đơn vẫn chờ). Cổng báo chưa có kết quả → không ghi, `99`.

## Khóa

Thứ tự của ADR-0145, mọi khóa nhả khi commit / rollback:
- **#1:** chủ đơn đọc không khóa → `online_orders` `FOR NO KEY UPDATE` (`OnlineOrderApi.lockForPayment`) → guard → `document_counters` → INSERT `payment_transactions` (index `uq_payment_transactions_order_pending` là lớp chặn thứ hai, trùng → 409).
- **#3:** giao dịch đọc theo mã không khóa → `online_orders` → đọc lại giao dịch dưới khóa đơn (mọi luồng ghi giao dịch đều giữ khóa đơn trước nên không cần khóa dòng giao dịch) → `markPaid`: `orders` → `payment_transactions` (UPDATE có điều kiện `PENDING`, phải trúng 1 dòng) → `stock_reservations` → `stock_lots`. Khách hủy, ST10 và callback cùng khóa `online_orders` trước nên tuần tự.

## Hệ quả

- `OnlineOrderApi`: thêm `findCustomerId`, `lockForPayment` + record `PaymentTarget`; `markPaid` thêm `gatewayTxnId`. `PaymentTransactionApi.markSucceeded` mới. `PaymentGatewayClient.SessionRequest` thêm `createdAt` (constructor 5 tham số giữ nguyên). `verifyCallback` của VNPay / Fake từ chối `vnp_TmnCode` khác mã website.
- Không migration, không [CFG], không mẫu thông báo mới (V40 đã có `ONLINE_ORDER_PAID*`, `PAYMENT_FAILED*`).
- `payment-v1.yaml` chưa nằm trong `DOCUMENTED` của `OpenApiContractParityIT` (đối soát #4–#6 của BE-2 chưa có `@Schema`), nên pin 248 không đổi.
- Còn mở: ST11 hết hạn giao dịch (job, làm sau); FE nút thanh toán + trang kết quả (FE-1); BE-2 xác nhận.
