# Báo cáo unit test backend — tổng quan

> Ngày chạy: 21/12/2026 · nhánh `manh` @ `5cdb6a2d` · Java 21 · Maven 3.9.11 · JaCoCo 0.8.13. Đây là **lần chạy lại sau khi bổ sung unit test nghiệp vụ** cho 4 module BE-2 có BR coverage < 60 % hoặc lớp ghi dữ liệu 0 % (inventory, content, catalog, report): chỉ thêm / mở rộng file `*Test.java`, **không sửa mã `main`, pom hay cấu hình**. Các test mới chưa commit. So sánh trước / sau ở mục 3.

## 1. Đánh giá tổng quan hệ thống

### Điểm tổng hợp: **83.9 %**

Unit test backend: phần lõi định danh, lịch hẹn, nội trú, nhân sự, bán hàng, và sau lần bổ sung này cả kho, bài viết / feedback, báo cáo, được kiểm chặt và ổn định. Vùng ghi dữ liệu còn gần như chưa có unit test: hồ sơ khám (visit), lưu trú (boarding), tri thức AI. Số đo chỉ phản ánh unit test; IT (Testcontainers) chưa được đo.

| Tiêu chí | Số đo toàn hệ thống |
|---|---|
| Code Coverage | 83.3% line (tầng nghiệp vụ); toàn mã 80.7% |
| Branch Coverage | 78.1% (tầng nghiệp vụ); toàn mã 75.6% |
| Edge Case Coverage (chỉ báo) | 86.9% (1.71 assert đường lỗi / test) |
| Business Rule Coverage | 80.8% (185/229 mã BR có unit test) |
| Test Reliability | 99.99% test pass (7709/7710); 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **83.9%** = 0,20×83.3 + 0,20×78.1 + 0,30×80.8 + 0,20×86.9 + 0,10×100.0 |

**Công thức:** `Score = 20 % × L + 20 % × B + 30 % × BR + 20 % × E + 10 % × P`, với L = Code (line) coverage, B = Branch coverage, BR = Business Rule coverage, E = Edge case (chỉ báo), P = tỷ lệ test pass. Số đo hệ thống tính từ số đếm gộp của mọi module (không phải trung bình các điểm module). Module không có mã BR riêng (fees, inpatient, payment, platform, shop) bỏ thành phần BR và chia lại trọng số cho L, B, E, P (20/20/20/10 trên tổng 70). Test duy nhất không pass là `PetcareApplicationTests` (cần Docker); ngoài ra còn vài test chờ thời gian thực (chi tiết mục 5.5).

**Điểm tổng hợp theo module** (cao → thấp):

| Module | Điểm tổng hợp |
|---|---|
| [inpatient](./inpatient.md) | 99.5% |
| [report](./report.md) | 98.8% |
| [fees](./fees.md) | 96.5% |
| [identity](./identity.md) | 96.0% |
| [appointment](./appointment.md) | 94.2% |
| [workforce](./workforce.md) | 91.3% |
| [sales](./sales.md) | 85.7% |
| [shop](./shop.md) | 85.6% |
| [content](./content.md) | 84.6% |
| [platform](./platform.md) | 84.3% |
| [branch](./branch.md) | 82.8% |
| [care](./care.md) | 82.5% |
| [payment](./payment.md) | 81.8% |
| [inventory](./inventory.md) | 81.6% |
| [visit](./visit.md) | 81.3% |
| [customer](./customer.md) | 79.5% |
| [catalog](./catalog.md) | 78.3% |
| [ai](./ai.md) | 72.7% |
| [boarding](./boarding.md) | 65.9% |

**Điều kéo điểm xuống:** boarding (nhánh 38,5 %), ai (tầng truy hồi tri thức ~0 %, nhánh 64,9 %), visit (`HealthRecordService`, `VisitServiceUsageService` 0 %); BR coverage của care (4/6), visit (11/17), inventory (8/13).

**Điều giữ điểm lên:** identity (2711 test, nhánh 94,8 %, 34/36 mã BR), inpatient (nhánh 99,0 %), report (100 %, 4/4 mã BR), workforce (97,1 %), appointment (93,3 %); suite chạy lặp ổn định, thời gian đi qua `Clock`.

**Muốn tăng điểm:** bổ sung unit test cho `HealthRecordService`, `VisitServiceUsageService`, `KennelService`, `KnowledgeService` và các mã BR còn trống (mục 6); chuyển `PetcareApplicationTests` sang nhóm IT.

## 2. Kết luận ngắn

- **7710 test, 1 đỏ.** Duy nhất `PetcareApplicationTests.contextLoads` lỗi `Error`, nguyên nhân là Docker Desktop đang tắt (Testcontainers không tạo được `postgresContainer`, Flyway không khởi tạo được). Đây là lỗi môi trường chứ không phải lỗi mã; test này là test Spring + DB, đặt trong Surefire theo tên `*Tests`.
- Chạy 2 lần liên tiếp: **0** test đổi trạng thái → không thấy test flaky.
- Phủ toàn bộ mã: line **80.7 %**, branch **75.6 %**, instruction 79.7 %, method 71.5 %. Phần lớn khoảng trống nằm ở controller, repository, entity, DTO, mapper — những lớp do IT (Testcontainers) đảm nhiệm, chưa đo trong báo cáo này. Ở **tầng nghiệp vụ** (service, fsm, job, listener, platform) con số thật hơn: xem bảng dưới.
- Mạnh (tầng nghiệp vụ, line ≥ 90 %, nhánh ≥ 85 %): inpatient, report, workforce, identity, fees, appointment, care; inventory sát ngưỡng (90,1 % / 84,6 %).
- Yếu cần chú ý (nhánh tầng nghiệp vụ): **boarding** (38,5 %), **ai** (64,9 %), content (66,9 %), catalog (70,2 %), payment (73,3 %), customer (73,9 %).

## 3. Bảng điểm theo module

| Module | Test | Line (nghiệp vụ) | Branch (nghiệp vụ) | Edge (chỉ báo) | BR có unit test | Test pass | Điểm tổng hợp |
|---|---|---|---|---|---|---|---|
| [ai](./ai.md) | 705 | 66.9% | 64.9% | 61.5% | 80.0% | 100.00% | **72.7%** |
| [appointment](./appointment.md) | 399 | 94.3% | 93.3% | 96.0% | 91.7% | 100.00% | **94.2%** |
| [boarding](./boarding.md) | 153 | 53.0% | 38.5% | 63.1% | 83.3% | 100.00% | **65.9%** |
| [branch](./branch.md) | 150 | 87.7% | 82.1% | 89.3% | 70.0% | 100.00% | **82.8%** |
| [care](./care.md) | 250 | 91.9% | 89.4% | 81.2% | 66.7% | 100.00% | **82.5%** |
| [catalog](./catalog.md) | 103 | 71.0% | 70.2% | 80.4% | 80.0% | 100.00% | **78.3%** |
| [content](./content.md) | 123 | 76.0% | 66.9% | 80.1% | 100.0% | 100.00% | **84.6%** |
| [customer](./customer.md) | 153 | 82.1% | 73.9% | 84.3% | 71.4% | 100.00% | **79.5%** |
| [fees](./fees.md) | 13 | 97.0% | 100.0% | 90.8% | — | 100.00% | **96.5%** |
| [identity](./identity.md) | 2711 | 96.6% | 94.8% | 96.9% | 94.4% | 100.00% | **96.0%** |
| [inpatient](./inpatient.md) | 223 | 99.7% | 99.0% | 99.4% | — | 100.00% | **99.5%** |
| [inventory](./inventory.md) | 135 | 90.1% | 84.6% | 90.8% | 61.5% | 100.00% | **81.6%** |
| [payment](./payment.md) | 101 | 84.6% | 73.3% | 78.2% | — | 100.00% | **81.8%** |
| [platform](./platform.md) | 295 | 87.1% | 80.6% | 77.3% | — | 100.00% | **84.3%** |
| [report](./report.md) | 25 | 100.0% | 100.0% | 94.1% | 100.0% | 100.00% | **98.8%** |
| [sales](./sales.md) | 899 | 85.6% | 85.6% | 91.3% | 77.3% | 100.00% | **85.7%** |
| [shop](./shop.md) | 181 | 82.7% | 79.2% | 87.5% | — | 100.00% | **85.6%** |
| [visit](./visit.md) | 718 | 84.2% | 84.6% | 90.8% | 64.7% | 100.00% | **81.3%** |
| [workforce](./workforce.md) | 372 | 98.8% | 97.1% | 98.2% | 75.0% | 100.00% | **91.3%** |

"Nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (platform: toàn bộ). "—" = module không có mã BR riêng. Phủ toàn module (gồm controller, repository, DTO…) nằm trong từng file module.

### Trước / sau lần bổ sung test (21/12/2026)

Bốn module BE-2 có BR coverage dưới 60 % (content, inventory, report) hoặc lớp ghi dữ liệu 0 % (catalog: `PublicCatalogService`) được bổ sung unit test nghiệp vụ theo `docs/convention/backend/09-testing.md`: mỗi rule một ca vi phạm (kiểm `ruleId`) và một ca biên hợp lệ, `InOrder` cho khóa → kiểm → ghi, nhánh lỗi không ghi gì, thời gian qua `Clock.fixed(…, TimeConfig.BUSINESS_ZONE)`. 15 module còn lại cho số đo y hệt lần trước.

| Module | Test | Line nghiệp vụ (%) | Branch nghiệp vụ (%) | Edge (%) | BR có unit test | Điểm tổng hợp |
|---|---|---|---|---|---|---|
| inventory | 93 → 135 | 54.8 → 90.1 | 51.2 → 84.6 | 68.9 → 90.8 | 4/13 → 8/13 | 54.2% → **81.6%** |
| content | 49 → 123 | 43.5 → 76.0 | 31.8 → 66.9 | 49.6 → 80.1 | 5/15 → 15/15 | 45.0% → **84.6%** |
| catalog | 93 → 103 | 58.0 → 71.0 | 57.8 → 70.2 | 71.4 → 80.4 | 8/10 → 8/10 | 71.4% → **78.3%** |
| report | 19 → 25 | 100.0 → 100.0 | 92.9 → 100.0 | 88.0 → 94.1 | 1/4 → 4/4 | 73.7% → **98.8%** |
| **Hệ thống** | 7578 → 7710 | 79.9 → 83.3 | 74.7 → 78.1 | 84.8 → 86.9 | 168/229 → 185/229 | 79.9% → **83.9%** |

File test mới: `inventory/service/StockReceiptServiceTest`, `StockAdjustmentServiceTest`, `StockQueryServiceTest`; `catalog/service/PublicCatalogServiceTest`; `content/service/ArticleServiceTest`, `ArticleCategoryServiceTest`, `PublicArticleServiceTest`, `FeedbackSubmitServiceTest`, `FeedbackReviewServiceTest`. File mở rộng + gắn nhãn `BR-…` trong `@DisplayName`: `inventory/service/LotTraceServiceTest`, `content/service/DoctorArticleServiceTest`, `ArticleCommentServiceTest`, `report/service/ReportServiceTest`.

Không làm (theo quyết định đã chốt): BR-KO-08, 09 (chuyển kho, T74 chưa xây); không sửa mã `main`; test cho hành vi đã có IT (BR-KO-10, 12) giữ nguyên ở IT.

**Phát hiện khi viết test (chưa sửa):** `ArticleService` (UC81) cho SUPER_MANAGER xuất bản thẳng / sửa / xóa / đọc nháp riêng của VET vì không lọc `author_account_id` — trái BR-BV-05, BR-BV-07 (`08` §F.3). Chi tiết: [`content.md`](./content.md) mục 7.

### Phủ toàn module (JaCoCo, unit test only)

| Module | Line | Branch | Nhánh phủ | Instruction | Method | Thời gian test |
|---|---|---|---|---|---|---|
| ai | 74.9% | 72.4% | 1383/1909 | 77.6% | 76.0% | 18 s |
| appointment | 92.3% | 90.4% | 388/429 | 92.0% | 86.0% | 7 s |
| boarding | 52.9% | 37.3% | 203/544 | 46.4% | 41.6% | 2 s |
| branch | 84.5% | 82.6% | 246/298 | 83.0% | 70.5% | 2 s |
| care | 91.2% | 85.8% | 271/316 | 93.0% | 82.9% | 4 s |
| catalog | 73.5% | 69.0% | 207/300 | 67.0% | 59.5% | 1 s |
| content | 70.1% | 66.4% | 200/301 | 68.7% | 53.4% | 1 s |
| customer | 75.9% | 66.7% | 298/447 | 75.1% | 62.4% | 2 s |
| fees | 69.2% | 85.7% | 12/14 | 80.6% | 68.8% | 0 s |
| identity | 92.6% | 90.1% | 1028/1141 | 93.3% | 84.9% | 10 s |
| inpatient | 95.8% | 90.5% | 199/220 | 94.3% | 82.4% | 1 s |
| inventory | 63.6% | 62.4% | 251/402 | 64.2% | 56.9% | 1 s |
| payment | 78.8% | 73.8% | 295/400 | 80.5% | 73.1% | 1 s |
| platform | 87.1% | 80.6% | 279/346 | 88.5% | 87.3% | 4 s |
| report | 90.4% | 100.0% | 14/14 | 92.2% | 80.4% | 0 s |
| sales | 80.6% | 78.7% | 389/494 | 79.7% | 71.4% | 4 s |
| shop | 82.9% | 74.8% | 199/266 | 82.6% | 73.8% | 1 s |
| visit | 83.8% | 79.1% | 607/767 | 81.2% | 68.8% | 3 s |
| workforce | 95.4% | 85.0% | 311/366 | 93.9% | 80.3% | 1 s |
| **Tổng** | **80.7%** | **75.6%** | 6780/8974 | 79.7% | 71.5% | 64 s |

## 4. Cách đo và giới hạn

| Tiêu chí | Cách đo | Giới hạn cần biết |
|---|---|---|
| Code Coverage | JaCoCo 0.8.13 gắn bằng `JAVA_TOOL_OPTIONS=-javaagent:…` (`includes=com.petcare.*`) khi chạy `mvn test`; báo cáo bằng `jacoco:report` — không sửa `pom.xml` vì `argLine` của Surefire bị ghim | Chỉ tính unit test (`*Test`, `*Tests`). ~1 300 lớp, IT không chạy |
| Branch Coverage | Cột branch của JaCoCo (nhánh bytecode, gồm cả `switch`, `&&`, `?:` và null-check do compiler sinh) | Có thể thấp hơn nhánh "nghĩa nghiệp vụ" |
| Edge Case Coverage | **Chỉ báo, không phải số đo trực tiếp**: 0,6 × branch + 0,4 × mật độ assert đường lỗi (quét mã nguồn test) | Không phát hiện được ca biên cụ thể nào còn thiếu |
| Business Rule Coverage | Quét mã `BR-XX-n` trong `*Test.java`, đối chiếu danh sách rule ở `docs/02`, `07`, `08`, `09`; rule thuộc module theo tiền tố (TK, QT→identity; CN→branch; CK, BV, DG→content; KH→customer; SP→catalog; LH→appointment; TN, KB→visit; LT→boarding; BH, TG→sales; KO→inventory; TB→care; BC→report; NS→workforce; AI→ai) | Xấp xỉ theo tên mã: test kiểm đúng rule mà không nhắc mã bị tính thiếu; nhắc mã không bằng phủ hết rule |
| Test Reliability | 2 lần chạy liên tiếp so từng test; quét `Thread.sleep`, `await`, `Instant.now()` trần, `Random`, `@Disabled`; đọc các test nhạy thời gian | 2 lần chạy chưa đủ để loại trừ flaky hiếm (CLAUDE.md ghi `AuditLogViewIT`, `ReminderScanIndexIT` — đều là IT, không nằm ở đây) |

**Score = 20 % × L + 20 % × B + 30 % × BR + 20 % × E + 10 % × P**, trong đó L = Code (line) coverage, B = Branch coverage, BR = Business Rule coverage, E = Edge case (chỉ báo), P = tỷ lệ test pass (Test Reliability). Module không có mã BR riêng: bỏ BR và chia lại trọng số cho 4 thành phần còn lại (20/20/20/10 trên tổng 70). Rủi ro thời gian/môi trường của test mô tả bằng lời trong từng file module.

## 5. Đánh giá theo từng tiêu chí

### 5.1 Code Coverage
- Toàn dự án 80,7 % line (trước bổ sung: 77,9 %). Thấp nhất ở tầng nghiệp vụ: **boarding** 53,0 %, **ai** 66,9 %, catalog 71,0 %, content 76,0 %, customer 82,1 %.
- Hầu hết lớp 0 % còn lại là service đọc/tra cứu hoặc assembler/mapper (`CustomerSearchService`, `CashierShiftAssembler`, `OnlineOrderQueryService`, `PageContentService`, `ArticleQueryService`). Service **ghi** ở lõi nghiệp vụ còn 0 %: `HealthRecordService` (476 lệnh), `VisitServiceUsageService` (387), `KnowledgeService` (911). `StockReceiptService`, `StockAdjustmentService`, `ArticleService`, `PublicCatalogService` đã có unit test ở lần này.
- Bốn listener `*CustomerMergedListener` (appointment, care, content, shop) đều 0 % — cùng một sự kiện `CustomerMergedEvent` (tier 3) và cùng không có test.

### 5.2 Branch Coverage
- Toàn dự án 75,6 % (trước: 72,9 %). Tầng nghiệp vụ tốt nhất: report 100 %, inpatient 99,0 %, workforce 97,1 %, identity 94,8 %, appointment 93,3 %, care 89,4 %.
- Tệ nhất: boarding 38,5 %, ai 64,9 %, content 66,9 %, catalog 70,2 %, payment 73,3 %.
- Chênh lệch giữa line và branch lớn nhất ở boarding (53 → 38,5), payment (84,6 → 73,3) và content (76 → 67): test đi theo "đường đẹp", thiếu nhánh lỗi.

### 5.3 Edge Case Coverage
- Chỉ báo mạnh ở identity (1,74 assert âm / test), visit (2,08), sales (1,97), customer (2,00), inpatient (2,30), shop (2,33), workforce (1,90) — test viết nhiều kịch bản từ chối (403/409/BR).
- Yếu ở ai (0,84), care (1,03), platform (1,09), fees (1,15), payment (1,28), report (1,28). `ai` có nhiều test nhưng đa số là kiểm đường thành công của chat/guard. content tăng từ 1,15 lên 1,88 nhờ test mới viết theo hướng "một ca vi phạm + một ca biên hợp lệ" cho mỗi rule.
- Kỹ thuật tốt đã thấy: `@ParameterizedTest` cho ngưỡng và Unicode, `InOrder` kiểm thứ tự khóa → kiểm → ghi (identity 180, sales 115, visit 120, shop 96), các test mô phỏng đúng ca biên của dự án như `SlotGridParityTest` (quét từng phút) và test 2 thread cho `SystemConfigService`.
- Không có `@ParameterizedTest` ở boarding, branch, catalog, customer, fees, report, shop, workforce: nên bổ sung cho ngưỡng ngày/giờ, cân nặng, số lượng/lô, kích thước trang (inventory và content đã có ở lần này).

### 5.4 Business Rule Coverage
- Trong 229 mã BR đối chiếu được, 185 mã (81 %) có unit test nhắc tới, 18 mã chỉ ở IT, 19 mã có trong code nhưng không test nào nhắc, 7 mã không còn dấu vết trong code (chưa xác minh từng mã: có thể là rule đã bỏ ở ADR-0122/0125, rule thuần vận hành/giao diện, hoặc chưa cài).
- Tốt nhất: content (15/15), report (4/4), identity (34/36), appointment (11/12), boarding (15/18). Yếu nhất: inventory (8/13, trong đó 2 mã chuyển kho chưa xây), visit (11/17), care (4/6), branch (7/10), customer (10/14).
- Các mã "có trong code, không test nào nhắc" là danh sách việc ưu tiên: liệt kê trong từng file module, mục 4.

### 5.5 Test Reliability
- 7 710 test chạy 2 lần: 0 thay đổi, 0 skip, 0 `@Disabled`. Suite chạy ~64 s cộng dồn (2–5 phút wall-clock, lần đầu có JaCoCo và biên dịch lại).
- Test chậm nhất: `SlotGridParityTest` 5,6 s, `GeminiClientTest#slowProviderIsATimeoutAtTheConfiguredSeconds` 2,5 s, `ChatLogCleanupPropertiesTest` 2,1 s (nạp YAML). Không có test nào quá 6 s.
- Rủi ro đỏ giả: (1) `PetcareApplicationTests` cần Docker — đỏ khi Docker tắt (đã xảy ra ở lần chạy này); (2) `StripeWebhookServiceTest` dùng `Instant.now()` cho chữ ký; (3) test có chờ thời gian thực: `GeminiClientTest`, `DocumentExtractorTest`, `MailKickExecutorConfigTest`, `RedisVersionedCacheBreakerTest`, `SystemConfigServiceTest`.
- Điểm tốt: thời gian đi qua `Clock` (MutableClock / `Clock.fixed`) trong hầu hết module, không có `Random` không seed trong test nghiệp vụ.

## 6. Việc nên làm, theo thứ tự ưu tiên

1. **content (lỗi nghiệp vụ, BE-2)** — `ArticleService.publish / update / delete / get` không lọc `author_account_id`: SUPER_MANAGER xuất bản thẳng, sửa, xóa hoặc đọc được nháp riêng của VET (trái BR-BV-05, BR-BV-07, FSM bài viết dòng 9; chi tiết ở [`content.md`](./content.md) mục 7). Cần BE-2 xác nhận rồi sửa + thêm test.
2. **visit** — `HealthRecordService` (khóa bệnh án), `VisitServiceUsageService`, nhánh còn thiếu của `VisitQueueService` (4/22).
3. **boarding** — `KennelService`, `BoardingQueryService` và hai lớp `*Notices`; ưu tiên rule sức chứa chuồng.
4. ~~inventory, content, catalog, report~~ — **đã bổ sung ở lần này** (mục 3). Còn lại: `SupplierService`, `CatalogQueryService`, `ProductService`, `DoctorArticleService` (50/86 nhánh); BR-KO-08, 09 chờ T74.
5. **platform** — `DocumentCodeGenerator` (gap-free, ADR-0107) và `PetcareApplicationTests`: cân nhắc chuyển vào nhóm IT (`*IT`) để `mvn test` không phụ thuộc Docker.
6. **ai** — `KnowledgeService`, `KnowledgeIndexer`, `ArticleWriter`, `KnowledgeImportService` ở tầng unit (hoặc xác nhận IT đã phủ).
7. Đổi `Instant.now()` trong `StripeWebhookServiceTest` sang `Clock` cố định; giảm các chờ thực tế trong test AI bằng clock/latch có thể tiêm.
8. Đo thêm: chạy `mvn verify` theo nhóm (cần Docker) và gộp `jacoco.exec` của IT để biết các lớp 0 % có thực sự được IT phủ không; bật JaCoCo thường trực bằng profile Maven nếu muốn theo dõi theo thời gian.

## 7. Cách chạy lại

```bash
# từ BE/ — không cần sửa pom
export JAVA_TOOL_OPTIONS="-javaagent:$HOME/.m2/repository/org/jacoco/org.jacoco.agent/0.8.13/org.jacoco.agent-0.8.13-runtime.jar=destfile=<đường dẫn>/jacoco.exec,append=true,includes=com.petcare.*"
mvn test -B -Dmaven.test.failure.ignore=true
unset JAVA_TOOL_OPTIONS
mvn org.jacoco:jacoco-maven-plugin:0.8.13:report -Djacoco.dataFile=<đường dẫn>/jacoco.exec   # → BE/target/site/jacoco/
```
Docker Desktop nên bật để `PetcareApplicationTests` xanh. Số liệu gốc nằm ở `BE/target/site/jacoco/jacoco.csv` và `BE/target/surefire-reports/` (bị `.gitignore`).

## 8. Danh sách file

- [`ai.md`](./ai.md) — ai (FE-1) · điểm tổng hợp **72.7%**
- [`appointment.md`](./appointment.md) — appointment (BE-1) · điểm tổng hợp **94.2%**
- [`boarding.md`](./boarding.md) — boarding (BE-2) · điểm tổng hợp **65.9%**
- [`branch.md`](./branch.md) — branch (BE-2) · điểm tổng hợp **82.8%**
- [`care.md`](./care.md) — care (BE-1) · điểm tổng hợp **82.5%**
- [`catalog.md`](./catalog.md) — catalog (BE-2) · điểm tổng hợp **78.3%**
- [`content.md`](./content.md) — content (BE-2) · điểm tổng hợp **84.6%**
- [`customer.md`](./customer.md) — customer (BE-2) · điểm tổng hợp **79.5%**
- [`fees.md`](./fees.md) — fees (BE-2) · điểm tổng hợp **96.5%**
- [`identity.md`](./identity.md) — identity (BE-1) · điểm tổng hợp **96.0%**
- [`inpatient.md`](./inpatient.md) — inpatient (BE-1) · điểm tổng hợp **99.5%**
- [`inventory.md`](./inventory.md) — inventory (BE-2) · điểm tổng hợp **81.6%**
- [`payment.md`](./payment.md) — payment (BE-2) · điểm tổng hợp **81.8%**
- [`platform.md`](./platform.md) — platform (hạ tầng chung) · điểm tổng hợp **84.3%**
- [`report.md`](./report.md) — report (BE-2) · điểm tổng hợp **98.8%**
- [`sales.md`](./sales.md) — sales (BE-2) · điểm tổng hợp **85.7%**
- [`shop.md`](./shop.md) — shop (BE-2) · điểm tổng hợp **85.6%**
- [`visit.md`](./visit.md) — visit (BE-1) · điểm tổng hợp **81.3%**
- [`workforce.md`](./workforce.md) — workforce (BE-1) · điểm tổng hợp **91.3%**
