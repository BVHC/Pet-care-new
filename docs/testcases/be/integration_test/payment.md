# Integration test — module payment (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 2 | 26 | 26 | 0 | 0 | 10 s |

Module không có thư mục IT riêng; số liệu test lấy từ `shop/PaymentTransactionExpiryIT` và `shop/MyOnlineOrderIT` (26 test). Phủ mã tính từ mọi IT.

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 20.0% · điểm nối liên module (`*Api` impl + listener) 60.0% · line toàn module 43.0% | **38.9%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 25.0% · job ST 100.0% · FSM có `*FsmIT` — | **50.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 75.0% · bảng có ca phá ràng buộc DB 0.0% | **72.5%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 77.8% · đồng thời (vùng khóa 0.0%, endpoint ghi 0.0%) · endpoint ghi có ca tiêm lỗi / rollback 0.0% | **31.1%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 0.0% · endpoint có ca 400/404/409 0.0% · endpoint có `@Operation` 100.0% | **20.0%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 100.0% | **100.0%** |
| **Điểm tổng hợp** | | 0.20×38.9 + 0.20×50.0 + 0.20×72.5 + 0.15×31.1 + 0.15×20.0 + 0.10×100.0 | **49.9%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 1/5 (20.0%).
  - Chưa IT nào chạy tới: `GET /api/me/payment-transactions/{}`, `POST /api/public/payment-gateway/stripe-webhook`, `POST /api/public/payment-gateway/sepay-webhook`, `GET /api/public/payment-gateway/callback`.
- Điểm nối liên module: implementation `*Api` 3/5 (60.0%) method public; listener —.
  - Chưa chạy: `PaymentTransactionService.markSucceeded`, `PaymentTransactionService.confirmManualVietQr`.
- Line toàn module khi chạy IT: 43.0% (315/732 dòng); branch 90/400 (22.5%).

| Tầng | Line | Branch |
|---|---|---|
| api | — | n/a |
| controller | 9/13 (69.2%) | n/a |
| dto | 9/15 (60.0%) | n/a |
| gateway | 84/197 (42.6%) | 50/156 (32.1%) |
| job | 42/53 (79.2%) | 6/8 (75.0%) |
| repository | 45/60 (75.0%) | 5/8 (62.5%) |
| service | 126/394 (32.0%) | 29/228 (12.7%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| SepayWebhookService | service | 4.3% | 484 | 0/70 |
| OnlinePaymentService | service | 30.9% | 416 | 8/40 |
| StripeWebhookService | service | 4.5% | 339 | 0/63 |
| PaymentTransactionService | service | 29.7% | 104 | 1/14 |
| PaymentOutcomeApplier | service | 39.9% | 95 | 5/12 |
| PaymentTransactionExpiryJob | job | 73.6% | 66 | 6/8 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC63 | 25% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| PaymentTransactionExpiryJob | ST11 | có |

UC63 (thanh toán online) chỉ có `POST /api/me/online-orders/{id}/pay` được chạy; webhook Stripe, webhook SePay (VietQR), callback cổng và tra giao dịch chưa có IT.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `payment_transactions` | có | — | — |

Tầng entity + repository + mapper: 45/60 (75.0%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 7/9 (77.8%).
  - Chưa chạy: `PaymentTransactionService.confirmManualVietQr`, `PaymentTransactionService.markSucceeded`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Online payment callback (ADR-0161) → **chưa có IT đa luồng**.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 0/3 (0.0%).
  - Chưa có: `POST /api/me/online-orders/{}/pay`, `POST /api/public/payment-gateway/stripe-webhook`, `POST /api/public/payment-gateway/sepay-webhook`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 0/3 (0.0%).
- Lớp IT đa luồng của module: không có.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 0/2 (0.0%) (endpoint công khai không tính).
  - Chưa có: `POST /api/me/online-orders/{}/pay`, `GET /api/me/payment-transactions/{}`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 0/5 (0.0%).
  - Chưa có: `POST /api/me/online-orders/{}/pay`, `GET /api/me/payment-transactions/{}`, `POST /api/public/payment-gateway/stripe-webhook`, `POST /api/public/payment-gateway/sepay-webhook`, `GET /api/public/payment-gateway/callback`.
- Endpoint có `@Operation` (Swagger, convention 10): 5/5 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 26/26 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): không có.
- Test chậm nhất: `MyOnlineOrderIT.cancelOfAPaidOrAnyOtherNonPendingStateIs409AndKeepsTheReservationAndTheOrder` 1.4 s; `MyOnlineOrderIT.confirmReceivedInAnyOtherStateIs409AndChangesNothing` 1.0 s; `MyOnlineOrderIT.listIsNewestFirstWithIdAsTieBreakerPagedFilterableAndOnlyMine` 0.7 s.

## 9. Nhận xét và việc nên làm

- **Rủi ro cao nhất hệ thống (luồng tiền)**: `StripeWebhookService` (339 lệnh), `SepayWebhookService` (484), `PaymentTransactionService.markSucceeded`, `confirmManualVietQr` chưa từng chạy trong IT. Cần IT cho: chữ ký sai → từ chối, webhook trùng → idempotent, webhook đến song song với job hết hạn ST11 (ADR-0161).
- V78 (`payment_method` thêm Stripe) chưa có trong `SchemaMigrationIT`.
- Chưa có ca 401/403 cho `pay` và `GET /api/me/payment-transactions/{id}`; chưa có ca lỗi 400/404/409 nào.
