# Báo cáo integration test backend — tổng quan

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Mỗi module một file trong thư mục này. Báo cáo unit test cùng kỳ: [`../unit_test/00-tong-quan.md`](../unit_test/00-tong-quan.md).

## 1. Đánh giá tổng quan hệ thống

### Điểm tổng hợp: **86.0%**

Bộ IT kiểm được hầu hết những gì dự án hứa: mọi FSM trừ một có `*FsmIT` chạy trên bean thật, các chuỗi hệ quả liên aggregate của 03 *Phụ lục* đều có IT, các vùng khóa của `concurrency-locking.md` đều có IT đa luồng (trừ catalog và payment), và các luồng lõi (identity, appointment, visit, sales, workforce, inpatient) gần như kín. Điểm bị kéo xuống bởi **mã thêm từ 07–10/12 chưa có IT**: thanh toán online qua Stripe / SePay, bài viết của bác sĩ và bình luận, vòng đời chi nhánh, gộp khách, tra lô. Cũng chính mã mới đó làm **5 test đỏ**, cả 5 đều lặp lại khi chạy lại (không flaky), do test hoặc mã chưa được cập nhật.

| Tiêu chí | Trọng số | Số đo toàn hệ thống | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 90.8% (296/326) · điểm nối liên module 88.1% (208/236) · line toàn mã 86.4% | **88.7%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 93.7% · job ST 100.0% (26/26) · FSM có `*FsmIT` 93.8% (15/16) | **95.3%** |
| Data Persistence & Integrity | 20 % | bảng được IT kiểm trực tiếp 98.7% (76/77) · tầng entity/repository/mapper 90.5% · bảng có ca phá ràng buộc 18.2% (14/77) | **80.1%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 93.0% (306/329) · vùng khóa có IT đa luồng 92.0% (23/25) · endpoint ghi có IT đa luồng 68.7% (136/198) · endpoint ghi có IT tiêm lỗi 43.4% (86/198) | **74.3%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 82.7% (249/301) · endpoint có ca 400/404/409 83.7% (273/326) · endpoint có `@Operation` 86.2% (281/326) | **83.7%** |
| Test Reliability | 10 % | test pass lần đầu 99.9% (4217/4222) · lớp IT không chờ thời gian thực 75.2% (231/307) | **95.0%** |
| **Điểm tổng hợp** | | 0.20×88.7 + 0.20×95.3 + 0.20×80.1 + 0.15×74.3 + 0.15×83.7 + 0.10×95.0 | **86.0%** |

Số đo hệ thống tính từ **số đếm gộp** của mọi module (không phải trung bình điểm các module), cùng công thức như ở module (mục 4).

**Điểm tổng hợp theo module** (cao → thấp):

| Module | Chủ | Test | Đỏ | Integration | Workflow | Persistence | Transaction | Contract & Security | Reliability | Điểm |
|---|---|---|---|---|---|---|---|---|---|---|
| [inpatient](./inpatient.md) | BE-1 | 218 | 0 | 98.7% | 100.0% | 90.5% | 100.0% | 100.0% | 100.0% | **97.8%** |
| [workforce](./workforce.md) | BE-1 | 577 | 0 | 99.1% | 100.0% | 85.0% | 100.0% | 100.0% | 96.5% | **96.5%** |
| [appointment](./appointment.md) | BE-1 | 394 | 0 | 95.2% | 100.0% | 89.6% | 100.0% | 100.0% | 93.1% | **96.3%** |
| [visit](./visit.md) | BE-1 | 529 | 1 | 95.2% | 100.0% | 82.0% | 90.0% | 100.0% | 93.8% | **93.3%** |
| [identity](./identity.md) | BE-1 | 941 | 1 | 94.8% | 100.0% | 80.0% | 93.8% | 93.1% | 88.9% | **91.9%** |
| [ai](./ai.md) | FE-1 | 206 | 0 | 90.8% | 97.5% | 95.7% | 68.5% | 91.2% | 97.5% | **90.5%** |
| [sales](./sales.md) | BE-2 | 204 | 0 | 94.9% | 100.0% | 78.8% | 75.4% | 96.2% | 99.0% | **90.4%** |
| [fees](./fees.md) | BE-2 | 10 | 0 | 98.5% | 100.0% | 71.4% | 70.0% | 100.0% | 80.0% | **87.5%** |
| [boarding](./boarding.md) | BE-2 | 167 | 0 | 92.8% | 100.0% | 79.6% | 58.8% | 95.5% | 97.8% | **87.4%** |
| [catalog](./catalog.md) | BE-2 | 34 | 0 | 98.1% | 100.0% | 83.3% | 70.0% | 69.8% | 100.0% | **87.3%** |
| [care](./care.md) | BE-1 | 160 | 0 | 89.1% | 100.0% | 79.6% | 66.2% | 92.5% | 94.1% | **87.0%** |
| [report](./report.md) | BE-2 | 11 | 0 | 96.6% | 100.0% | — | — | 47.1% | 100.0% | **86.7%** |
| [platform](./platform.md) | chung | 65 | 0 | 87.6% | — | 71.4% | 100.0% | — | 95.6% | **86.7%** |
| [customer](./customer.md) | BE-2 | 180 | 0 | 90.9% | 88.9% | 81.7% | 69.2% | 86.0% | 96.0% | **85.2%** |
| [inventory](./inventory.md) | BE-2 | 134 | 0 | 85.3% | 92.9% | 73.9% | 66.3% | 91.6% | 95.0% | **83.6%** |
| [branch](./branch.md) | BE-2 | 69 | 0 | 87.1% | 88.9% | 73.4% | 75.0% | 53.6% | 91.4% | **78.3%** |
| [shop](./shop.md) | BE-2 | 102 | 0 | 77.5% | 73.4% | 77.9% | 64.5% | 85.8% | 97.1% | **78.0%** |
| [content](./content.md) | BE-2 | 82 | 0 | 65.9% | 81.1% | 68.2% | 40.7% | 58.8% | 96.0% | **67.6%** |
| [payment](./payment.md) | BE-2 | 26 | 0 | 38.9% | 50.0% | 72.5% | 31.1% | 20.0% | 100.0% | **49.9%** |

"—" = tiêu chí không áp dụng (report chỉ đọc nên không có bảng riêng hay method ghi; platform không có endpoint / UC / FSM): trọng số chia lại cho các tiêu chí còn lại. Số test của payment là 26 test của `shop` nhắm vào thanh toán (`PaymentTransactionExpiryIT`, `MyOnlineOrderIT`), cũng được tính trong shop.

**Điều kéo điểm xuống:**
- **payment**: webhook Stripe, webhook SePay, callback cổng, tra giao dịch: 0 IT.
- **content**: 14/35 endpoint chưa IT nào gọi; còn làm đỏ 3 test ở nơi khác.
- **branch**: vòng đời chi nhánh 0 IT; Swagger 2/25.
- **shop**: không có `OnlineOrderFsmIT`; chưa có IT nào kiểm xác nhận chuyển khoản.
- Tiêm lỗi để chứng minh rollback chỉ có ở 43.4% endpoint ghi.

**Điều giữ điểm lên:** inpatient, workforce, appointment, visit, identity: gần 100 % endpoint và method ghi, có bộ `*LockIT` / `*RollbackIT` / `*SecurityIT` riêng cho từng thao tác; Postgres 17 thật, Flyway thật, `ddl-auto=validate`; thời gian đi qua `MutableClock`.

## 2. Kết quả chạy

| Nhóm | Lớp IT | Test | Đỏ | Thời gian (wall, gồm JaCoCo + khởi động) |
|---|---|---|---|---|
| hệ thống (`com/petcare/*IT`, `module/*IT`) | 9 | 139 | 3 | 2 ph |
| platform | 9 | 65 | 0 | 3 ph |
| identity | 40 | 941 | 1 | 14 ph |
| care | 17 | 160 | 0 | 6 ph |
| appointment | 26 | 394 | 0 | 7 ph |
| visit | 40 | 529 | 1 | 12 ph |
| workforce | 51 | 577 | 0 | 13 ph |
| inpatient | 19 | 218 | 0 | 6 ph |
| branch | 7 | 69 | 0 | 2 ph |
| catalog | 3 | 34 | 0 | 2 ph |
| customer | 10 | 180 | 0 | 2 ph |
| inventory | 12 | 134 | 0 | 2 ph |
| sales | 20 | 204 | 0 | 3 ph |
| boarding | 18 | 167 | 0 | 3 ph |
| content | 10 | 82 | 0 | 2 ph |
| report | 1 | 11 | 0 | 1 ph |
| fees | 1 | 10 | 0 | 1 ph |
| shop | 7 | 102 | 0 | 3 ph |
| ai | 16 | 206 | 0 | 5 ph |
| **Tổng** | **316** | **4222** | **5** | **≈ 88 ph** |

So với mốc trong CLAUDE.md (23/11: 3872 IT, 284 lớp, 0 đỏ): +350 test, +32 lớp, nhưng 5 đỏ mới. Phủ JaCoCo khi chỉ chạy IT: line 86.4% (20510/23740), branch 69.2% (6212/8974). Chạy lại 5 lớp đỏ một lần: cả 5 đỏ lại đúng chỗ cũ → **0 test flaky** trong lần chạy này. Hai flaky đã biết (`AuditLogViewIT.queriesUseExpectedIndex`, `ReminderScanIndexIT`) lần này xanh.

### 5 test đỏ (đều lặp lại, không phải flaky)

| Test | Nguyên nhân | Module gây ra | Sửa |
|---|---|---|---|
| `OpenApiContractParityIT` (cả lớp, lỗi ở `@BeforeAll loadDocuments`) | `/v3/api-docs` trả 500: `@ApiErrorDoc(status = 409)` trên `MyArticleController#withdraw` thiếu `description`, springdoc từ chối sinh tài liệu | content (commit `ebac5019` / `d964e916`, 09–10/12) | thêm `description`; sau đó chạy lại để biết pin số operation còn đúng không |
| `VisitContractEnumIT.enumValuesOfTheVisitResponseEqualTheContract` | cùng nguyên nhân (đọc `/v3/api-docs`) | content | như trên |
| `SchemaMigrationIT.flywayAppliedAllMigrationsSuccessfully` | danh sách version mong đợi dừng ở V76; repo đã có V77 (`articles` category nullable) và V78 (`payment_method` Stripe) | content, payment | thêm `"77", "78"` vào danh sách + chú thích |
| `Tier3Be2ContractWiringIT.existingRealBeansInheritThePlaceholderDefaults` | vẫn đòi `StockQueryApi.sumQuantityByBranch` ném `UnsupportedOperationException`, nhưng `StockQueryService` đã cài bản thật | inventory | bỏ dòng `sumQuantityByBranch` (luật T55) |
| `SessionAuthCacheIT.refreshAcceptsTheNewTokenAndRejectsTheOldOneImmediately` | lỗi trong test: đọc envelope `/auth/refresh` thành `Map<String, Map<…>>`, trường `message` là chuỗi nên Jackson ném lỗi (API trả 200 đúng) | identity (test thêm 06/12, `3f26f282`) | đổi kiểu phản hồi thành `Map<String, Object>` |

Không lỗi nào cho thấy hành vi nghiệp vụ sai; cả 5 là test / chú thích tài liệu chưa theo kịp mã mới. Riêng lỗi `@ApiErrorDoc` làm **toàn bộ tài liệu OpenAPI của hệ thống không sinh được** (Swagger UI hỏng) — cần sửa trước khi merge vào `dev`.

## 3. Đánh giá theo từng tiêu chí

### 3.1 Integration Coverage — 88.7%
- 296/326 endpoint (90.8%) có handler được JaCoCo ghi nhận đã chạy trong ít nhất một IT, tức request đi hết filter bảo mật → validation → controller → service → Postgres thật.
- Endpoint chưa IT nào chạy tới, theo module: content 14 (bài viết của bác sĩ, bình luận), branch 4 (vòng đời chi nhánh), payment 4 (webhook Stripe, SePay, callback, tra giao dịch), customer 2 (gộp khách), inventory 2 (tra lô), identity 2 (`/api/me/notification-settings`), ai 1 (sản phẩm liên quan), shop 1 (`confirm-transfer`). Tất cả là mã mới từ 07–10/12.
- Điểm nối liên module (208/236 method public của các implementation `*Api` và listener): phần chưa chạy gần như trùng với hai luồng chưa có IT — **gộp khách** (7 listener `*CustomerMergedListener` chưa từng chạy) và **vòng đời chi nhánh** (`countOpenByBranch`, `countBookedByBranch`, `reassignBranch`, `cancelOpenByBranch`… ở 8 module).
- Line toàn mã khi chỉ chạy IT: 86.4%; tầng service của các module lõi đạt > 90 %.

### 3.2 Business Workflow Coverage — 95.3%
- Chuỗi hệ quả của 03 *Phụ lục* (CLAUDE.md) đều có IT:

  | Chuỗi | IT chính |
  |---|---|
  | Visit#1 check-in → Appointment `CHECKED_IN`, Order `OPEN` + dòng tự động | `VisitCheckInIT`, `AppointmentVisitApiIT`, `OrderFsmIT` |
  | Visit#5 hoàn tất → Appointment `COMPLETED`, Order `PENDING`, khóa bệnh án | `VisitCompleteIT`, `VisitFsmIT` |
  | Visit#6 hủy → Appointment `CANCELLED`, Order `CANCELLED` | `VisitFsmIT`, `AppointmentFsmIT`, `OrderFsmIT` |
  | Ghi / xóa mũi tiêm → FEFO trừ / hoàn đúng lô, dòng đơn, care task | `VaccinationRecordIT`, `VaccinationDeleteIT`, `CareTaskFsmIT` |
  | Order#8 thanh toán → FEFO + payment trong ca | `PaymentIT`, `CashierShiftIT` |
  | Thú mất / đổi chủ → hủy lịch, booking, nhắc, care task | `PetLifecycleIT`, `BoardingBookingFsmIT`, `CareTaskFsmIT` |
  | Listener lỗi → publisher rollback | `DomainEventTransactionIT` |

- Job ST: 26/26 job có IT chạy job hoặc service nó gọi (100.0%).
- FSM: 15/16 FSM có `*FsmIT`; thiếu `OnlineOrderFsmIT` (shop, FSM #14). Có thêm `OnlineOrderFulfillmentIT` kiểm 5 thao tác nhân viên trên 8 trạng thái, nhưng IT đó không phủ các chuyển trạng thái do callback, job và hủy.
- UC chưa đủ: UC13 (vòng đời chi nhánh), UC27 (gộp khách), UC63 (thanh toán online), UC65 (xác nhận chuyển khoản), UC79 (tra lô), UC80–UC82 (bài viết bác sĩ, duyệt, bình luận), UC92 (sản phẩm liên quan).

### 3.3 Data Persistence & Integrity — 80.1%
- 76/77 bảng đã xây (98.7%) được IT đọc lại bằng SQL hoặc repository để kiểm kết quả ghi. Chỉ `article_comments` chưa có. Không tính 8 bảng tier 3 chưa xây / đã bỏ: chuyển kho, kiểm kê, định mức, `surgeries`…
- Kiểm toàn schema ở `SchemaMigrationIT` (32 test, 1 đỏ): FK `RESTRICT`, identity `ALWAYS`, kiểu cột theo erd §0, cột trạng thái khớp FSM, không constraint deferrable, chỉ mục cho FK… Đây là lưới an toàn chung cho mọi module.
- Ca phá ràng buộc trực tiếp (`assertThatThrownBy` quanh `INSERT` / `UPDATE` sai): mới có ở 14/77 bảng (18.2%). Phần lớn ràng buộc chỉ được kiểm gián tiếp qua mã lỗi 409 của API.
- Tầng entity / repository / mapper chạy trong IT: 90.5%.

### 3.4 Transaction & Consistency — 74.3%
- 306/329 method ghi `@Transactional` (93.0%) đã chạy trong IT. Phần còn thiếu nằm ở content (11), branch (3), payment (2), shop (2), care (2).
- Vùng khóa: 23/25 vùng có IT đa luồng. Thiếu ở catalog (ADR-0106 `findByIdForUpdate`) và payment (callback / webhook song song với job ST11). `MyOnlineOrderIT` chỉ giả lập khóa của callback bằng SQL.
- Endpoint ghi có IT đa luồng: 68.7%. Có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để chứng minh rollback: 43.4%. Điểm yếu chung nằm ở module BE-2 / FE-1: boarding, care, content, inventory, shop, payment, fees đều 0 %. BE-1 có bộ `*RollbackIT` riêng cho từng thao tác.

### 3.5 Integration Contract & Security — 83.7%
- Endpoint cần đăng nhập có IT thử 401 (không token / phiên thu hồi) hoặc 403 (sai role / ngoài chi nhánh): 82.7%. Thiếu nhiều ở content (16), branch (9), report (5), catalog (4), customer (5).
- Endpoint có ca lỗi 400/404/409 với envelope `ErrorResponse`: 83.7%.
- Swagger `@Operation`: 86.2%. Thiếu gần hết ở branch (2/25) và catalog (4/22), nợ D026. `OpenApiContractParityIT` đang đỏ (mục 2), nên lần chạy này không kiểm được việc tài liệu khớp hợp đồng.

### 3.6 Test Reliability — 95.0%
- 4217/4222 test pass lần đầu. 5 test đỏ đều lặp lại khi chạy lại, nên không có flaky.
- 231/307 lớp IT không chờ thời gian thực. Các lớp còn lại có `Thread.sleep` ngắn (20–300 ms), phần lớn trong vòng thăm dò `pg_stat_activity` để đợi một transaction đứng chờ khóa. Đây là kỹ thuật đúng, nhưng chạy chậm và có thể đỏ giả khi máy tải nặng. Nhiều nhất ở identity (22/40), visit (12/40), appointment (9/26), workforce (9/51).
- **Rủi ro môi trường đã gặp ngay trong lần chạy này:** mỗi Spring context của IT tự tạo một container Postgres (`TestcontainersConfiguration` không dùng container `static`), và cache context của Spring giữ các container đó sống. Nhóm visit mở tới 24 container cùng lúc, máy hết RAM và lần chạy đầu bị dừng. Lần chạy lại dùng `-Dspring.test.context.cache.maxSize=4` (không đổi logic test). Nên đặt sẵn giới hạn này trong cấu hình Failsafe, hoặc dùng chung một container.

## 4. Cách đo và giới hạn

**Score = 20 % × IC + 20 % × BW + 20 % × DP + 15 % × TC + 15 % × CS + 10 % × TR.** Mỗi tiêu chí là trung bình có trọng số của các thành phần dưới đây; thành phần không áp dụng cho module bị bỏ và trọng số chia lại.

| Tiêu chí | Thành phần (trọng số trong tiêu chí) | Cách đo | Giới hạn |
|---|---|---|---|
| Integration Coverage | E endpoint chạy tới handler (0,4) · A điểm nối liên module (0,3) · L line toàn module (0,3) | JaCoCo khi chạy IT: handler controller có `METHOD covered > 0`; method public của lớp `implements` một interface trong `module/*/api` và của lớp `listener`; line của mọi lớp trong module | Handler chạy ≠ mọi nhánh của endpoint được kiểm; L tính cả DTO / entity |
| Business Workflow Coverage | U UC có endpoint chạy (0,5) · S job ST (0,25) · F FSM có `*FsmIT` (0,25) | Bảng endpoint → UC lấy từ `docs/api/*-v1.md`; U là trung bình tỷ lệ endpoint đã chạy của từng UC; job được tính khi method của job hoặc của service mà job gọi đã chạy | UC chỉ đo bằng endpoint; không đo từng bước nghiệp vụ trong UC |
| Data Persistence & Integrity | T bảng được IT đọc / ghi trực tiếp (0,5) · P tầng entity / repository / mapper (0,3) · N bảng có ca phá ràng buộc (0,2) | Quét IT + lớp hỗ trợ: `FROM/INTO/UPDATE/JOIN <bảng>` hoặc dùng repository của entity; N = có `assertThatThrownBy` / `assertThrows` bao một lệnh ghi SQL vào bảng; bảng thuộc module theo `@Table` của entity (+ bảng JDBC gán tay) | Kiểm ràng buộc gián tiếp qua API (409) và qua helper của `SchemaMigrationIT` không được N đếm |
| Transaction & Consistency | Wt method ghi được chạy (0,4) · C đồng thời (0,3; = ½ vùng khóa + ½ endpoint ghi) · Rf endpoint ghi có IT tiêm lỗi (0,3) | Wt: method public của `service` có `@Transactional` không `readOnly` (method hoặc class), JaCoCo; vùng khóa: bảng *Lock orders* của `concurrency-locking.md`, gán module + IT đa luồng bằng tay; endpoint ghi được một lớp IT có `CountDownLatch` / `ExecutorService` / `CompletableFuture` / tên `*LockIT` / `*RaceIT` gọi tới; Rf: lớp IT gọi endpoint có `@MockitoSpyBean` / `@MockitoBean` / `doThrow` / `doAnswer` | Đếm theo lớp IT, không theo từng test; IT gọi thẳng `*Api` (không qua HTTP) không vào C / Rf |
| Integration Contract & Security | Z endpoint cần đăng nhập có ca 401/403 (0,5) · X endpoint có ca 400/404/409 (0,3) · O endpoint có `@Operation` (0,2) | Tách từng `@Test` của IT; lấy đường dẫn `"/api…"` (ghép chuỗi, hằng của lớp / lớp cha / lớp hỗ trợ, helper 3 tầng, helper nhận hậu tố); mã trạng thái từ `HttpStatus.X`, `isEqualTo(403)`, helper `assertConflict` / `assertRule`…; 12 endpoint được xác nhận bằng cách đọc IT (bộ quét không theo được tham số), ghi trong script | Quét tĩnh, có thể sót ca dùng URL dựng phức tạp; endpoint công khai (`SecurityConfig.PUBLIC_PATHS`) không tính vào Z |
| Test Reliability | Pp pass lần đầu (0,8) · D lớp IT không chờ thời gian thực (0,2) | Báo cáo Failsafe; lớp đỏ được chạy lại 1 lần để tách flaky; D quét `Thread.sleep`, `TimeUnit.*.sleep`, `atMost(`, Awaitility | 1 lần chạy lại chưa đủ để loại flaky hiếm |

**Khác với một lần `mvn verify` liền mạch:** IT chạy theo 19 nhóm, mỗi nhóm một lệnh Maven, nên có Postgres riêng. Vì vậy lỗi lẫn dữ liệu giữa các era của những module khác nhau sẽ không lộ ra. Nhóm visit và các nhóm sau chạy với cache context tối đa 4 (mục 3.6).

## 5. Việc nên làm, theo thứ tự ưu tiên

1. **Sửa 5 test đỏ** (mục 2) trước khi merge vào `dev`. Ưu tiên `@ApiErrorDoc` của `MyArticleController#withdraw`, vì lỗi này làm hỏng toàn bộ `/v3/api-docs`.
2. **payment (BE-2):** IT cho webhook Stripe / SePay (sai chữ ký, gửi trùng, đến song song với job ST11), callback cổng, `confirmManualVietQr`.
3. **content (BE-2 / FE-1):** IT cho bài viết của bác sĩ (soạn → gửi → duyệt / từ chối / rút) và bình luận (tạo, sửa, xóa, ẩn / hiện), kèm 401/403 theo role.
4. **customer + 7 listener:** IT chuỗi gộp khách. Kiểm mọi hệ quả trong một transaction và rollback khi một listener lỗi.
5. **branch:** IT vòng đời chi nhánh (suspend / resume / close + closure-impact), kèm IT đa luồng với đặt lịch và đặt chỗ lưu trú.
6. **shop:** `OnlineOrderFsmIT` và IT cho `confirm-transfer` (VietQR).
7. Thêm IT tiêm lỗi (`*RollbackIT` theo mẫu workforce) cho boarding, inventory, care, shop.
8. Bổ sung ca 401/403 cho report, catalog, các endpoint con của branch; Swagger cho branch / catalog (D026).
9. Hạ tầng test: đặt `spring.test.context.cache.maxSize` trong Failsafe (hoặc container `static` dùng chung) để `mvn verify` không cần chạy theo nhóm; gom các vòng chờ `Thread.sleep` về một helper chờ khóa có hạn mức.
10. Quyết định số phận `/api/me/notification-settings`: ADR-0165 đã bỏ, nhưng mã có lại từ 10/12.

## 6. Cách chạy lại

```bash
# từ BE/ — Docker Desktop phải bật; chạy theo nhóm để không hết RAM
AGENT=~/.m2/repository/org/jacoco/org.jacoco.agent/0.8.13/org.jacoco.agent-0.8.13-runtime.jar
export JAVA_TOOL_OPTIONS="-javaagent:$AGENT=destfile=<thư mục>/jacoco-<nhóm>.exec,append=true,includes=com.petcare.* -Dspring.test.context.cache.maxSize=4 -Xmx2560m"
mvn -B verify -Dit.test='com/petcare/module/<module>/**/*IT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true
#   nhóm hệ thống: -Dit.test='com/petcare/*IT,com/petcare/module/*IT' · platform: 'com/petcare/platform/**/*IT'
unset JAVA_TOOL_OPTIONS
cat <thư mục>/jacoco-*.exec > merged.exec          # file exec của JaCoCo nối được
mvn org.jacoco:jacoco-maven-plugin:0.8.13:report -Djacoco.dataFile=merged.exec   # → BE/target/site/jacoco/
```
Báo cáo Failsafe: `BE/target/failsafe-reports/` (bị ghi đè mỗi nhóm, nên chép ra ngoài sau từng nhóm). Các script đo của báo cáo này (quét endpoint, bảng, trạng thái HTTP, tính điểm) không nằm trong repo.

## 7. Danh sách file

- [`ai.md`](./ai.md) — ai (FE-1) · điểm tổng hợp **90.5%**
- [`appointment.md`](./appointment.md) — appointment (BE-1) · điểm tổng hợp **96.3%**
- [`boarding.md`](./boarding.md) — boarding (BE-2) · điểm tổng hợp **87.4%**
- [`branch.md`](./branch.md) — branch (BE-2) · điểm tổng hợp **78.3%**
- [`care.md`](./care.md) — care (BE-1) · điểm tổng hợp **87.0%**
- [`catalog.md`](./catalog.md) — catalog (BE-2) · điểm tổng hợp **87.3%**
- [`content.md`](./content.md) — content (BE-2) · điểm tổng hợp **67.6%**
- [`customer.md`](./customer.md) — customer (BE-2) · điểm tổng hợp **85.2%**
- [`fees.md`](./fees.md) — fees (BE-2) · điểm tổng hợp **87.5%**
- [`identity.md`](./identity.md) — identity (BE-1) · điểm tổng hợp **91.9%**
- [`inpatient.md`](./inpatient.md) — inpatient (BE-1) · điểm tổng hợp **97.8%**
- [`inventory.md`](./inventory.md) — inventory (BE-2) · điểm tổng hợp **83.6%**
- [`payment.md`](./payment.md) — payment (BE-2) · điểm tổng hợp **49.9%**
- [`platform.md`](./platform.md) — platform (chung) · điểm tổng hợp **86.7%**
- [`report.md`](./report.md) — report (BE-2) · điểm tổng hợp **86.7%**
- [`sales.md`](./sales.md) — sales (BE-2) · điểm tổng hợp **90.4%**
- [`shop.md`](./shop.md) — shop (BE-2) · điểm tổng hợp **78.0%**
- [`visit.md`](./visit.md) — visit (BE-1) · điểm tổng hợp **93.3%**
- [`workforce.md`](./workforce.md) — workforce (BE-1) · điểm tổng hợp **96.5%**
