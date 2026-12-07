# ADR-0175: Thanh toán chuyển khoản VietQR (SePay Webhook tự động + Lễ tân duyệt dự phòng)

- **Trạng thái:** Proposed (07/12/2026)
- **Liên quan:** `docs/08-tang3-be2-spec.md` §B–§C (FSM #14, FSM #15, BR-TG-06…08), ADR-0145 (thứ tự khóa đơn online), ADR-0159 (VNPay IPN & `PaymentOutcomeApplier`), ADR-0174 (mở rộng `OnlinePaymentMethod`).
- **Triển khai:** `V74__online_order_payment_method_vietqr.sql`, `OnlinePaymentMethod`, `OnlineOrder`, `OnlineOrderService`, `MyOnlineOrderService`, `OnlineOrderFulfillmentService`, `OnlineOrderFulfillmentController`, `PaymentTransactionApi`, `PaymentTransactionDao`, `PaymentTransactionService`, `VietQrProperties`, `OnlinePaymentService`, `SepayWebhookService`, `PaymentGatewayCallbackController`, `m_shop.py` + `m_payment.py` + OpenAPI, FE (`CheckoutPage`, `VietQrPaymentPage`, `OrderHistoryPage`, `OrderConfirmationPage`, `AdminOrdersPage`, `OrderDetailPanel`, `OrderActionDialogs`).

## Bối cảnh

Sau ADR-0174 (`ONLINE` qua VNPay và `COD`), cần bổ sung hình thức chuyển khoản ngân hàng **VietQR** để khách hàng quét QR bằng app ngân hàng bất kỳ:
1. Hệ thống tự động xác nhận ngay khi tiền vào tài khoản qua **webhook SePay** (`Authorization: Apikey`).
2. Có **nút Lễ tân duyệt dự phòng** trên màn `Đơn online` của chi nhánh trong trường hợp webhook chậm hoặc cần đối chiếu trực tiếp.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Thêm `VIETQR` vào `OnlinePaymentMethod` (`ONLINE \| VIETQR \| COD`, `V74`); áp dụng quy tắc trả trước như `ONLINE` | Giữ nguyên VNPay Sandbox và COD; `VIETQR` tạo ở `PENDING_PAYMENT`, vẫn chạy ST10/ST11, khách tự hủy được ở `PENDING_PAYMENT` |
| D2 | QR sinh qua QuickLink `img.vietqr.io` từ `VietQrProperties` (`VIETQR_BANK_BIN`, `VIETQR_ACCOUNT_NO`, `VIETQR_ACCOUNT_NAME`, `VIETQR_TEMPLATE`); `POST /me/online-orders/{id}/pay` trả `/payment/vietqr?transactionId={id}` và resume phiên `PENDING` còn hạn | Không phải gọi thêm API ngoài khi tạo đơn; bấm "Mở mã QR" nhiều lần không đẻ giao dịch trùng |
| D3 | `POST /api/public/payment-gateway/sepay-webhook` xác thực `Authorization: Apikey` (constant-time `MessageDigest.isEqual`), chỉ nhận `transferType = "in"`, khớp số tài khoản (nếu cấu hình), tách `TT\d+` và ủy quyền cho `PaymentCallbackService` + `PaymentOutcomeApplier` | Tái sử dụng 100% logic khóa đơn, đối chiếu số tiền (`BR-TG-08`), trừ kho FEFO, ghi thu và idempotency đã có |
| D4 | `POST /api/online-orders/{id}/confirm-transfer` (role `RECEPTIONIST`) dùng khóa `online_orders` → `orders` → `payment_transactions` → `stock_reservations` (ADR-0145) qua `PaymentTransactionApi.confirmManualVietQr` | Cho phép lễ tân xác nhận ngay cả khi khách chưa mở `/pay` hoặc đã mở `/payment/vietqr`; nếu webhook về muộn sau đó, `PaymentCallbackService` trả `ALREADY_CONFIRMED` |

## Hệ quả

- Cấu hình nhạy cảm (`SEPAY_WEBHOOK_API_KEY`, số tài khoản) nằm hoàn toàn trong biến môi trường (`.env`), mask trong `toString()`.
- FE hiển thị màn `/payment/vietqr` với ảnh QR, nút copy STK / số tiền / nội dung `TT...`, đồng hồ đếm ngược và auto-poll `GET /api/me/payment-transactions/{id}` mỗi 3 giây đến khi chuyển sang `/payment?transactionId=...`.

