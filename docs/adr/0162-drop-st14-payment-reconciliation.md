# ADR-0162: Bỏ ST14 đối soát cổng thanh toán và `querydr`; gỡ DB ở V68

- **Trạng thái:** Proposed (BE-1 viết cho BE-2, 30/11/2026; người dùng chốt "bỏ job 14, job 10 + job 11 là đủ"; chờ BE-2 xác nhận — `payment` của BE-2)
- **Liên quan:** thay phần ST14 của ADR-0161 (D6, D7, D8, P3, P4, P5) và BR-TG-10 (08 §C); ADR-0156 mục 4 ("chênh lệch hiện ở đối soát") đổi thành xử lý tay; nợ D090 (h) đóng, (a) giữ.

## Bối cảnh

ST14 đối soát hằng đêm giao dịch của hôm trước với cổng. VNPay không có API báo cáo theo ngày, nên ST14 hỏi `querydr` từng giao dịch (ADR-0161 D6). Đo trên sandbox 29–30/11/2026: mọi `querydr` (kể cả giao dịch đã trả) trả `99 Unexpected error` không chữ ký, phiên luôn `FAILED`; không có tài liệu `querydr` chính thức để sửa yêu cầu. ST11 đã bỏ hỏi cổng từ 30/11 (ADR-0161 D2), nên ST14 là chỗ duy nhất còn gọi API merchant. E2E 30/11 xác nhận ST10 + ST11 + IPN đủ cho vòng thanh toán: giao dịch bỏ ngang → ST11 `EXPIRED` → khách trả lại → IPN `SUCCEEDED` → đơn `PAID`.

## Quyết định

1. **Bỏ ST14** (`PaymentReconciliationJob`, `PaymentReconciliationService`, `PaymentReconciliationDao`) và **payment-v1 #4–#6** (`GET /payment-reconciliations`, `GET /payment-reconciliations/{id}/items`, `POST /payment-reconciliation-items/{id}/resolve`) cùng DTO. Giữ mã ST14 / BR-TG-10 làm khoảng trống (như ADR-0122, 0156).
2. **Bỏ `querydr`:** `PaymentGatewayClient` chỉ còn `createSession` + `verifyCallback`; bỏ `queryTransaction`, `fetchSettlementReport`, `supportsSettlementReport`, `PaymentGatewayException`, `PaymentProperties.apiUrl` (`PAYMENT_API_URL`), `PAYMENT_RECONCILIATION_TIME_BUDGET`. Kết quả thanh toán chỉ tin từ IPN đã ký (BR-TG-07).
3. **Tiền về lệch / muộn** (IPN thành công trên giao dịch đã đóng, tiền về cho đơn đã hủy, số tiền lệch): giữ hành vi hiện có — không đổi trạng thái ngoài cạnh đã có, ghi log `PAYMENT_LATE_SUCCESS_ON_FINAL` / `PAYMENT_LATE_SUCCESS` / `PAYMENT_AMOUNT_MISMATCH`, **xử lý tay** (đối chiếu trang quản trị merchant VNPay). Không thêm bảng hay cột thay thế.
4. **V68** (`V68__drop_payment_reconciliation.sql`): `DROP TABLE reconciliation_items; DROP TABLE payment_reconciliations;` (V45 đã áp dụng, không sửa). Không có [CFG] hay mẫu thông báo nào của ST14.
5. **FE: không sửa trong ADR này** (việc của FE-1). FE còn `paymentApi.listReconciliations` / `listReconciliationItems` / `resolveItem`, hai hook, kiểu `Reconciliation*` và mock #4–#6 trong `VITE_API_MOCK_ONLY`; chưa màn hình nào dùng, nên không vỡ gì, chỉ còn là mã chết trỏ tới endpoint đã bỏ.

## Hệ quả

- ERD còn 81 bảng (`SchemaMigrationIT`), FK tới `accounts` còn 69 cột. `OpenApiContractParityIT` không đổi (payment-v1 chưa nằm trong tập đếm, vẫn 248). Hợp đồng FE↔BE còn 334 endpoint.
- Rủi ro chấp nhận (dự án luận văn, không có người dùng thật): IPN không tới (mạng / ngrok sập) sau khi khách đã trả → ST11 đóng `EXPIRED`, hệ thống không tự phát hiện; khách có thể trả lần hai, hoàn tay. Phát hiện bằng log + trang merchant.
- Test bỏ: `PaymentReconciliation{Job,Items,List,Resolve}IT`, `PaymentReconciliationServiceTest`, phần `querydr` của `VnpayGatewayClientTest` / `FakeGatewayClientTest`, `Tier3Be2SchemaIT.reconciliationIsOnePerDayAndItemsHaveAKind`.
