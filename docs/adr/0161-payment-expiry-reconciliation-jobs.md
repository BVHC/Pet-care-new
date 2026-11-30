# ADR-0161: ST11 hết hạn giao dịch, ST10 chờ giao dịch đang mở, ST14 đối soát VNPay bằng `querydr`

> **30/11/2026: phần ST14 (D6, D7, D8, P3, P4, P5) bị thay bởi ADR-0162** — bỏ ST14, `querydr`, payment-v1 #4–#6, gỡ bảng ở V68. D0–D5, D9, P1 vẫn hiệu lực.

- **Trạng thái:** Proposed (BE-1 viết cho BE-2, 29/11/2026; sửa 30/11/2026: ST11 không hỏi cổng, xem D2; chờ BE-2 xác nhận — `payment`, `shop` của BE-2, T65)
- **Liên quan:** 08 §B (FSM #14 cạnh #4), §C (BR-TG-06…10, FSM #15, "thành công về muộn"); ADR-0145 (khóa đơn online), ADR-0146 (ST10), ADR-0159 (UC63), ADR-0007 (job), ADR-0155 (metric); nợ D089, D090.

## Bối cảnh

Test sandbox VNPay 29/11: trả thành công, khách hủy ở cổng, khách hủy đơn đều đúng. Còn: ST11 chưa có (giao dịch bỏ ngang đứng `PENDING`, trả lại bị 409); ST10 hủy giao dịch `PENDING` không hỏi cổng (tiền về muộn mất dấu); ST14 gọi `fetchSettlementReport` mà VNPay không có, và gọi cổng **trong** transaction. Lộ thêm bug: VNPay gửi `vnp_TransactionNo=0` khi khách hủy, hệ thống lưu `"0"`, index UNIQUE `uq_payment_transactions_gateway_txn` (V45) làm lần hủy thứ hai vỡ → IPN `99` mãi.

30/11: bản ST11 đầu hỏi `querydr` trước khi đóng; mọi `querydr` lên sandbox trả `99 Unexpected error` không chữ ký (kể cả giao dịch đã trả), nên không giao dịch nào được đóng. Người dùng chốt: ST11 chỉ đóng giao dịch quá hạn, không hỏi cổng.

## Quyết định

| # | Vấn đề | Quyết định |
|---|---|---|
| D0 | Mã `0` khi khách hủy | `VnpayProtocol.gatewayTxnId`: rỗng / toàn `0` → `null` (IPN và `querydr`) |
| D1 | ST11 ở đâu | `payment/job/PaymentTransactionExpiryJob` + `service/PaymentTransactionExpiryService`; cron `35 1/5 * * * *` (`PAYMENT_TXN_EXPIRY_CRON`), lô 50, ngân sách 60 s |
| D2 | ST11 làm gì (30/11) | Quét `PENDING` có `expires_at <= now − grace` → mỗi giao dịch một tx: `OnlineOrderApi.tryLockForPayment` (SKIP LOCKED) → đọc lại giao dịch → guard còn `PENDING` và quá hạn → `EXPIRED` (UPDATE có điều kiện, đúng 1 dòng). **Không hỏi cổng** — lệch BR-TG-09 bản T54, spec 08 đã sửa theo. Kết quả thành công chỉ tin từ IPN; IPN tới sau khi đã `EXPIRED` → D5 |
| D3 | ST11 thông báo | Không gửi `PAYMENT_FAILED`; đơn vẫn `PENDING_PAYMENT`, giữ hàng nguyên |
| D4 | ST10 và giao dịch đang mở | ST10 bỏ qua đơn còn giao dịch `PENDING` (`PaymentTransactionApi.hasPendingForOnlineOrder`, log `ONLINE_ORDER_EXPIRY_WAITING_TXN`); ST11 đóng rồi lượt ST10 sau mới hủy (chậm nhất ~ `due + 15 + 10 + 5 + 15` phút). Khách tự hủy giữ nguyên (spec chỉ chặn khi đã `SUCCEEDED`) |
| D5 | IPN thành công trên giao dịch FINAL | Không đổi trạng thái (08 §C), log `PAYMENT_LATE_SUCCESS_ON_FINAL`, vẫn `02`; ST14 / xử lý tay |
| D6 | ST14 khi cổng không có báo cáo ngày | `PaymentGatewayClient.supportsSettlementReport()` (default `true`; VNPay `false`) → hỏi `queryTransaction` từng giao dịch của ngày đó. Trên sandbox `querydr` đang trả `99` → phiên `FAILED` (D090 h) |
| D7 | ST14 so gì | "Đã thu tiền hay chưa": lệch khi đúng một bên `SUCCEEDED` (`STATUS_DIFF`) hoặc tiền lệch khi có bên đã thu (`AMOUNT_DIFF`); cổng không biết giao dịch chỉ lệch khi cục bộ `SUCCEEDED` (`MISSING_GATEWAY`); chỉ cổng có chỉ lệch khi cổng đã thu (`MISSING_LOCAL`) |
| D8 | ST14 gọi cổng ngoài transaction | (1) tx ngắn giành ngày, commit `RUNNING`; (2) đọc + hỏi cổng ngoài tx; (3) tx ghi mục lệch + `finish`. Lỗi → `FAILED` (không mục lệch); `claimDate` giành lại ngày `FAILED` hoặc `RUNNING` cũ hơn 2 × trần. Hai lượt song song: lượt thua không hỏi cổng |
| D9 | Job khóa đơn | `OnlineOrderApi.tryLockForPayment` (`FOR NO KEY UPDATE SKIP LOCKED`); IPN và #1 giữ `lockForPayment` (chờ) |

`PaymentOutcomeApplier` (ghi kết quả cuối của cổng: `markPaid` / `FAILED` / tiền về muộn) tách khỏi `PaymentCallbackService` ở bản 29/11 vẫn giữ, hiện chỉ IPN dùng.

## Hiệu năng & concurrency (người dùng chọn 29/11)

| # | Rủi ro | Chọn | Trade-off chấp nhận |
|---|---|---|---|
| P1 | ST11 đóng giao dịch trong khi IPN của khách vừa trả ở ngân hàng chưa tới → khách trả lần hai | Chỉ xét `expires_at + grace <= now`; `grace` = `app.jobs.payment-txn-expiry.grace` (`PAYMENT_TXN_EXPIRY_GRACE`, 10 phút; `0` = đóng ngay), tham số kỹ thuật, không [CFG]. Không hỏi cổng nên đây là lớp bảo vệ duy nhất | Khách bỏ ngang chờ thêm ~10 phút mới trả lại được |
| P2 | VNPay sập làm ST11 giữ thread | **Không còn áp dụng** (30/11): ST11 không gọi cổng | — |
| P3 | ST14 hỏi tuần tự | Hỏi mọi giao dịch, trần `app.jobs.payment-reconciliation.time-budget` (10 phút); hết trần → `FAILED`, mốc 02:20 / 02:35 / 02:50 làm lại | Tốn lượt gọi; chậm khi nhiều giao dịch (chạy 02:05) |
| P4 | `findTransactions` lọc `created_at` không index | Không thêm index; D090 ghi ngưỡng ~100 nghìn dòng → `(gateway, created_at)` | Quét bảng 1 lần / ngày |
| P5 | Giữ connection khi gọi cổng | ST14 `reconcile` từ chối chạy trong transaction (ST11 không còn gọi cổng) | — |

Không đổi: tranh khóa `stock_lots` như IPN; IPN sai chữ ký bị chặn trước DB. Pool Hikari 10, scheduler 4 thread: mỗi job ≤ 1 connection; ST11 chỉ các tx ngắn trên DB.

**Khóa:** ST11 = `online_orders` (SKIP LOCKED) → UPDATE `payment_transactions`; cùng khóa đầu với IPN, khách hủy, ST10 (ADR-0145) nên chạy lần lượt.

## Giả định / giới hạn

- Tiền về muộn sau `expires_at + grace` (IPN tới khi đã `EXPIRED`): giao dịch giữ `EXPIRED`, đơn không `PAID`; chỉ log + xử lý tay (D090 a). Khách có thể đã trả lại bằng giao dịch mới → trả hai lần, hoàn tay.
- `querydr` trên sandbox trả `99` (đo 30/11): ST14 trên VNPay chưa chạy được cho tới khi sửa yêu cầu (D090 h).
- `vnp_TransactionStatus` của `querydr`: chỉ `01` là chưa xong; `04` / `05` / `07` thành `FAILED` (chưa đối chiếu VNPay).
- ST14 trên VNPay không phát hiện `MISSING_LOCAL` (mọi mã do hệ thống sinh).

## Hệ quả

- Không migration, không [CFG]. Biến môi trường mới: `PAYMENT_TXN_EXPIRY_CRON`, `PAYMENT_TXN_EXPIRY_GRACE`, `PAYMENT_RECONCILIATION_TIME_BUDGET`.
- API nội bộ: `OnlineOrderApi.tryLockForPayment`, `PaymentTransactionApi.hasPendingForOnlineOrder`, `PaymentGatewayClient.supportsSettlementReport` (default). `PaymentReconciliationDao.claimDate` có thêm `staleBefore`, `markFailed`.
- Đổi hành vi: ST10 không còn hủy giao dịch `PENDING` (chờ ST11); ST14 ghi phiên `FAILED` khi lỗi thay vì rollback cả phiên. ITs `OnlineOrderPaymentExpiryIT`, `PaymentReconciliationJobIT` sửa theo. Spec 08 §C BR-TG-09 và FSM #15 cạnh #2 / #4 sửa theo D2.
- Test: `PaymentTransactionExpiry{Service,Job}Test`, `PaymentReconciliationServiceTest`, `VnpayProtocolTest`, `PaymentTransactionExpiryIT` (package `shop`, era 1978: hết hạn, grace, SKIP LOCKED, IPN muộn, D0).
