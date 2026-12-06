# System Overview — trạng thái kỹ thuật thực tế

> Mô tả **codebase hiện có**, không phải thiết kế mục tiêu. Nghiệp vụ: `docs/01`–`05` (tra qua `docs/INDEX.md`); quy ước code: `docs/convention/backend/`; quy tắc toàn hệ thống, công cụ platform: `CLAUDE.md`; thứ tự khóa: `docs/architecture/concurrency-locking.md`; bẫy FE: `docs/architecture/frontend-notes.md`. **Chi tiết hành vi, thứ tự khóa / lỗi và danh sách test nằm trong ADR của từng dòng** — file này chỉ là bản đồ.
<<<<<<< HEAD
> Cập nhật: 2026-12-04 (ADR-0169 AI v2 S6 đồng xuất hiện + I-15; ADR-0168 AI v2 S2 nhắc chăm sóc + I-14; ADR-0167 AI v2 S4 sự kiện + thống kê gợi ý; ADR-0166 AI v2 S9 phiên bản + lý do có cấu trúc; ADR-0165 AI v2 S3 dị ứng + bộ lọc an toàn; `dev`; vị trí `origin/*` kiểm bằng `git log`, không ghi cứng ở đây). Trạng thái task: `docs/time.md`.
>
> Nhật ký (mới nhất trước, giữ 5 dòng; cũ hơn: `git log` của file này):
> - 2026-12-04 — AI v2 S6: đồng xuất hiện mua chung C cho nhóm sản phẩm (T99, ADR-0169, Proposed): V71 ([CFG] `ai.reco.copurchase_min_support` = 3, `ai.reco.weight_copurchase` = 0,2; 87 → 89 khóa), `I-15 OrderQueryApi.findCoPurchaseCounts` (FE-1 cài thay BE-2, chờ xác nhận), `CoPurchaseScorer`, trọng số 0,4/0,24/0,16/0,2 (rớt về 0,5/0,3/0,2 khi thiếu ngưỡng), `ReasonCode.CO_PURCHASE`, khóa cache + `ai.mock.ts`.
> - 2026-12-04 — AI v2 S2: nhắc chăm sóc đúng thời điểm (T98, ADR-0168, Proposed): thêm `I-14 VisitQueryApi.findPendingFollowUpDate` (FE-1 cài thay BE-1, chờ xác nhận; tự dò Visit `EXAM` mới hơn), `CareReminderService` tính ngoài cache (`VACCINE_OVERDUE`, `FOLLOW_UP_DUE`, `VACCINE_DUE_SOON`, `BIRTHDAY_SOON`), `RecommendationResponse.reminders`, FE `RecommendPage` + `ai.mock.ts`.
> - 2026-12-04 — AI v2 S4: sự kiện phản hồi + thống kê (T97, ADR-0167, Proposed): V70 (`ai_reco_events` LOG + [CFG] `ai.reco.dismiss_days`, `ai.reco.event_retention_days`), `ai-v1` #15/#16, `RecoEventService`, `DISMISSED` ẩn theo thú sau `c_max` + khóa cache, job ST25 (`RecoEventCleanupJob`), FE `RecommendPage`/`AddToCartButton`/`RecoStatsTab` + `ai.mock.ts`; parity 252, ConfigKey 87, ERD 83.
> - 2026-12-04 — AI v2 S9: phiên bản thuật toán + lý do có cấu trúc (T96, ADR-0166, Proposed): `RecommendationResponse` thêm `algorithmVersion` (`reco-v2.0`) và `weights` (`wA/wH/wP/wC`), `RecommendedItem` thêm `reasonCodes` qua `RecoReasonGenerator`, đưa phiên bản + trọng số vào khóa cache.
=======
> Cập nhật: 2026-12-02 (ADR-0165 bỏ cài đặt nhận thông báo; ADR-0164 doanh thu đơn online; ADR-0163 UC65 khớp FSM #14; ADR-0162 bỏ ST14; ADR-0160 giám sát chỉ đọc BE; ADR-0159 thanh toán online VNPay; `dev`; vị trí `origin/*` kiểm bằng `git log`, không ghi cứng ở đây). Trạng thái task: `docs/time.md`.
>
> Nhật ký (mới nhất trước, giữ 5 dòng; cũ hơn: `git log` của file này):
> - 2026-12-06 — Cache Redis cho API công khai + tra phiên (ADR-0173, Proposed): `platform/cache` (`VersionedCache` có phiên bản theo nhóm, ký HMAC, fail-open), facade `Public{Catalog,Branch,Content}Cache`, JPA listener `*CacheInvalidation`, `SessionAuthenticationService` bỏ `@Transactional`; TTL 3 phút, làm mới sau commit; Redis 128 MB; nợ D093.
> - 2026-12-05 — Performance test k6 (ADR-0172, Proposed): `BE/scripts/perf/` — stack `petcare-perf` (BE 8083, Prometheus 9092, Grafana 3002, dashboard `petcare-perf`), `seed_perf.py` (SQL theo lô), kịch bản S1 / S2 / S3 / S5 / S6, `run.ps1` chạy ma trận C1–C3 × VU × lần; không đổi code BE
> - 2026-12-02 — Bỏ cài đặt nhận thông báo (ADR-0165, Accepted): UC88 chỉ còn xem thông báo; care-v1 bỏ #9–10, không đổi code BE (chưa từng cài), cột `accounts.notification_settings` giữ; D025 đóng; FE-1 ẩn `SettingsPage`
>>>>>>> c8f3c643 (fix: đóng công nợ D25 cài đặt thông báo)
> - 2026-11-30 — UC64 nhận hàng + doanh thu online (ADR-0164, Proposed; BE-1 viết cho BE-2): doanh thu ONLINE = tiền hàng lúc `PAID`, phí vận chuyển không vào doanh thu (D092, chấp nhận); `listMyOnlineOrders` kẹp `page` (D075); `SalesReportIT` có ca ONLINE. Không đổi SQL, hợp đồng, migration.
<<<<<<< HEAD
> - 2026-11-30 — Bỏ ST14 đối soát cổng (ADR-0162, Proposed; BE-1 viết cho BE-2): xóa `PaymentReconciliation{Job,Service,Dao,Controller}`, payment-v1 #4–#6, `PaymentGatewayClient.queryTransaction` / báo cáo ngày, `PaymentGatewayException`, `PAYMENT_API_URL`, `PAYMENT_RECONCILIATION_TIME_BUDGET`; V68 gỡ `payment_reconciliations`, `reconciliation_items` (ERD 81 bảng); FE chưa sửa (mã chết #4–#6, việc của FE-1). Tiền về lệch / muộn chỉ log, xử lý tay. E2E 30/11: ST11 đóng 2 giao dịch kẹt, ST10 hủy đơn #1, khách trả lại đơn #5 thành công.
> - 2026-11-29 — ST11 / ST10 / ST14 thanh toán online (ADR-0161, Proposed; BE-1 viết cho BE-2; D089 trả một phần, D090 mới): `PaymentTransactionExpiryJob` (ST11: `PENDING` quá hạn + 10 phút → `EXPIRED`, `tryLockForPayment` SKIP LOCKED, không hỏi cổng từ 30/11); `PaymentOutcomeApplier` tách từ IPN; ST10 chờ giao dịch `PENDING`; ST14 VNPay hỏi từng giao dịch, so "đã thu tiền", giành ngày bằng tx ngắn; mã VNPay `0` = không có mã (bug UNIQUE). Không migration.
=======
> - 2026-11-30 — UC65 khớp 08 §B (ADR-0163, Proposed; BE-1 viết cho BE-2): FSM #14 bỏ cạnh #10 / #13 còn sót, thêm `OnlineOrderTransitionHandlerTest`; `listOnlineOrders` kẹp `page` (D075); đơn hết lượt giao lại đứng ở `DELIVERY_FAILED` (D091, chấp nhận). Không migration, hợp đồng không đổi.
>>>>>>> 12267c4f (test(perf): thêm bộ test tải k6 100/200/500 VU trên stack petcare-perf (ADR-0172))

## 1. Tóm tắt

| Phần | Trạng thái |
|---|---|
<<<<<<< HEAD
| Đặc tả | v16 `docs/01`–`05`; tầng 3 + AI duyệt T54 (5/11) ở `docs/07`–`10`; hợp đồng giữa module `docs/06-module-contracts.md` (tầng 3: §6b); hợp đồng FE↔BE `docs/api/` (pha 1: 12 module, 234 endpoint sau #22/#23 của customer; pha 2: 12 module, 104 endpoint sau ADR-0156/0162/0167, đã cài `ai` #1–#16, `workforce` #1–#17, `shop` #1–#18, `fees` #1–#2; tổng 338 theo yaml; sinh từ `docs/api/generator/`) |
| Backend | 18 thư mục `module/`: 12 module pha 1 + `payment`, `ai`, `fees`, `shop`, `workforce`, `inpatient`. `inpatient-v1` #1–#10 và `payment-v1` #1–#3 đã có controller (UC63, ADR-0159; #4–#6 ST14 bỏ ở ADR-0162) (`returns` bỏ ở ADR-0156, 27/11/2026); `OpenApiContractParityIT` ghim 252 operation (gồm `ai` #15/#16, `customer` #22/#23 và `identity` #40 đăng nhập Google). `workforce` đủ #1–#17, `fees` #1–#2, `shop` #1–#18. Bảng module ở `CLAUDE.md` *Current state*; chi tiết ở mục 3.2. |
| Database | V1 = 55 bảng erd; V2 = 52 [CFG] (nay **87** khóa, `ConfigKey`); từng migration ở mục 4b, **số kế tiếp V71**. Số V chưa xác nhận chéo: ghi ở `docs/06` §6. ADMIN đầu tiên không seed: dev tạo bằng SQL, **gồm cả dòng `staff_profiles`** (thiếu thì `GET /api/me` trả 500): `INSERT INTO accounts (email, phone, password_hash, role, status) VALUES ('<email>', '<sđt>', '<bcrypt>', 'ADMIN', 'ACTIVE') RETURNING id;` rồi `INSERT INTO staff_profiles (account_id, full_name) VALUES (<id>, '<họ tên>');` (`branch_id` NULL — BR-QT-03) |
=======
| Đặc tả | v16 `docs/01`–`05`; tầng 3 + AI duyệt T54 (5/11) ở `docs/07`–`10`; hợp đồng giữa module `docs/06-module-contracts.md` (tầng 3: §6b); hợp đồng FE↔BE `docs/api/` (pha 1: 12 module, 230 endpoint; pha 2: 12 module, 115 endpoint, đã cài `ai` #1–#14, `workforce` #1–#17, `shop` #1–#18, `fees` #1–#2; tổng 347 theo yaml 24/11; sinh từ `docs/api/generator/`) |
| Backend | 18 thư mục `module/`: 12 module pha 1 + `payment`, `ai`, `fees`, `shop`, `workforce`, `inpatient`. `inpatient-v1` #1–#10 và `payment-v1` #1–#3 đã có controller (UC63, ADR-0159; #4–#6 ST14 bỏ ở ADR-0162) (`returns` bỏ ở ADR-0156, 27/11/2026); `OpenApiContractParityIT` ghim 248 operation (gồm identity #40 đăng nhập Google). `workforce` đủ #1–#17, `fees` #1–#2, `shop` #1–#18. Bảng module ở `CLAUDE.md` *Current state*; chi tiết ở mục 3.2. |
| Database | V1 = 55 bảng erd; V2 = 52 [CFG] (nay **85** khóa, `ConfigKey`); từng migration ở mục 4b, **số kế tiếp V69**. Số V chưa xác nhận chéo: ghi ở `docs/06` §6. ADMIN đầu tiên không seed: dev tạo bằng SQL, **gồm cả dòng `staff_profiles`** (thiếu thì `GET /api/me` trả 500): `INSERT INTO accounts (email, phone, password_hash, role, status) VALUES ('<email>', '<sđt>', '<bcrypt>', 'ADMIN', 'ACTIVE') RETURNING id;` rồi `INSERT INTO staff_profiles (account_id, full_name) VALUES (<id>, '<họ tên>');` (`branch_id` NULL — BR-QT-03) |
>>>>>>> c8f3c643 (fix: đóng công nợ D25 cài đặt thông báo)
| Frontend | Dựng theo đặc tả cũ. Auth, hồ sơ, catalog, branch, kho, Order / thu ngân, bàn làm việc nhân viên, báo cáo gọi BE thật hoặc mock theo hợp đồng. Refresh token đã nối (D055, `session.store.ts` / `axios.ts`; chưa chạy với BE thật). T57-fe đã dựng mock + màn hình tầng 3 cho 15 module (chạy trên mock; `ai` (T82), phí vận chuyển của `fees` (T80) và `shop` #1–#18 (T67, T68) đã gọi BE thật; T81a đã gỡ màn khiếu nại và phẫu thuật) — mục 6. Nợ FE còn mở (Nhân sự D062, nội trú D064, D051, D057): `CLAUDE.md` *FE debts* |
| Test | 403 lớp `*Test`, 284 lớp `*IT` (đếm file, 23/11). Nền chạy và các test đỏ đã biết: `CLAUDE.md` *Tests baseline* |

## 2. Thành phần runtime

```
Trình duyệt ──► FE (Vite :5173 khi dev | nginx :3000 trong Docker, /api/ → backend:8080/api/)
                 │ axios, Bearer token
                 ▼
               BE Spring Boot (petcare-api) ──► PostgreSQL 17 + pgvector (petcare)
                                             ├─► Redis 7 (bộ đếm giới hạn tần suất ADR-0100, cache API công khai + tra phiên ADR-0173)
                                             └─► SMTP (worker ST20; dev: Mailpit :1025, UI :8025)
Prometheus (:9090, chỉ localhost) ──► backend:9091/actuator/prometheus (không exporter, ADR-0160)
Grafana (:3001) ──► Prometheus          (1 dashboard "Hệ thống BE"; ADR-0155, 0160, monitoring/README.md)
```

| Môi trường | Cách chạy | BE port | Profile | DB |
|---|---|---|---|---|
| Dev | `docker compose up -d postgres redis mailpit` + `mvn spring-boot:run` (trong `BE/`) | `8081` (`SERVER_PORT`) | default | `${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:petcare}`, `postgres/123456`, Flyway bật, `ddl-auto=validate`. Postgres phải có pgvector (V34) |
| Docker | `docker compose up -d --build` | `8080` | `docker` | `postgres:5432/petcare` (ảnh `pgvector/pgvector:pg17`); log JSON; biến từ `.env` gốc (mẫu `.env.example`). **`JWT_SECRET` không có mặc định**: thiếu `.env` thì mọi lệnh `docker compose` dừng. Cron mỗi job là env (`SESSION_CLEANUP_CRON`, `PENDING_ACCOUNT_CLEANUP_CRON`, `NOTIFICATION_OUTBOX_*_CRON`, `NOTIFICATION_IN_APP_CRON`, `NO_SHOW_CRON`, `VACCINE_REMINDER_CRON`…) |
| Test | `mvn test` / `mvn verify` | — | `test` | Testcontainers `pgvector/pgvector:pg17` (`TestcontainersConfiguration`, `@ServiceConnection`), Flyway thật + `V9000` của test (TTL access token 720), `ddl-auto=validate`. **Cần Docker.** Surefire / Failsafe ép `Asia/Ho_Chi_Minh`; `application-test.yml` đặt cron mọi job `"-"` và tắt rate limit |

Stack: Java 21, Spring Boot 3.5.15, Spring Security, Data JPA, Validation, AOP, Actuator, Mail, Redis, springdoc-openapi, Flyway 11.7.2, jjwt, MapStruct, Lombok, logstash-logback-encoder, jsoup. Test: JUnit 5, Mockito, spring-security-test, Testcontainers 1.21.4, GreenMail (SMTP :3025). Không thêm thư viện Java cho AI: `GeminiClient` dùng `RestClient` của Spring (ADR-0109 D4, 0130); spike Node ở `BE/scripts/spike/` (FE-1).

## 3. Backend — đã có (`BE/src/main/java/com/petcare/`)

### 3.1 Platform (50 lớp, không import `module/*`)

| Thành phần | File | Ghi chú cho agent |
|---|---|---|
| Entry | `PetcareApplication` | Loại `UserDetailsServiceAutoConfiguration`; xác thực do filter JWT + phiên DB |
| Trace | `platform/config/TraceIdFilter`, `TraceContext` | Filter đầu tiên; header `X-Trace-Id` (`[A-Za-z0-9-]{1,64}`), MDC `traceId` |
| Thời gian | `platform/config/TimeConfig` | Bean `Clock` theo `BUSINESS_ZONE`. Không đặt `hibernate.jdbc.time_zone` (cột `TIME` sẽ lệch); không gọi `now()` thiếu clock |
| CORS | `platform/config/CorsConfig`, `CorsProperties` | `app.cors.allowed-origins`; không credentials |
| OpenAPI | `platform/config/{OpenApiConfig, ApiErrorDoc, ApiErrorDocs, ApiErrorDocCustomizer, PublicPathSecurityCustomizer}` | ADR-0040. `/v3/api-docs`, `/swagger-ui.html` public; path public → `security: []`; 401 / 500 tự thêm; 4xx khai bằng `@ApiErrorDoc`. `OpenApiContractParityIT` so 12 module với `docs/api/openapi` (ghim 217 từ 22/11) và ghi `BE/target/openapi.json`; branch / catalog chưa annotation (D026) |
| Exception | `platform/exception/*` | `PlatformException` + lớp con (convention 04, gồm `TooManyRequestsException`); `ErrorCode` gắn HTTP status; `GlobalExceptionHandler` là nơi duy nhất tạo `ErrorResponse` (lỗi DB khóa / ràng buộc → 409 message chung; 4xx khác của Spring giữ status; còn lại 500 + log ERROR) |
| FSM | `platform/fsm/{Transitionable, StateMachineBase}` | `fsmName()` lấy tên lớp thật kể cả khi bị proxy; test kế thừa `FsmTransitionTestBase<S>` (chép bảng 03, sinh mọi cặp from × to) |
| Envelope | `platform/model/{ApiResponse, PageResponse, ErrorResponse}` | `ok`, `created`, `accepted`; `PageResponse.of(Page)`, `page` từ 0 |
| Base entity | `platform/model/{TimestampedEntity, CreatedAtEntity}`, `JpaAuditingConfig` | ROOT / PART / REF → `TimestampedEntity`, LOG → `CreatedAtEntity`; không chứa `id`; `created_at` / `updated_at` từ `Clock` (ADR-0015) |
| Mật khẩu | `platform/security/PasswordConfig` | BCrypt 10 (ADR-0009); `BCRYPT_MAX_BYTES = 72` kiểm trước khi băm (> 72 byte → BR-TK-03) |
| Security | `platform/security/{SecurityConfig, JwtTokenService, JwtAuthenticationFilter, SecurityPrincipal, SessionAuthenticator, …}` | ADR-0003, 0005. Stateless, `@EnableMethodSecurity`; JWT HS256 (`JWT_SECRET` ≥ 32 byte) chỉ `sub`, `sid`, `jti`; mỗi request tra phiên DB. `PUBLIC_REQUESTS`: health, info, API docs, `/api/auth/register[/**]`, `/api/auth/login`, `/api/auth/refresh` (ADR-0091), `/api/auth/password/**`, `/api/public/**` — luôn ẩn danh |
| Cache | `platform/cache/{VersionedCache, RedisVersionedCache, PassThroughVersionedCache, CacheVersions, CacheKeys, CacheProperties}` | ADR-0173. `getOrLoad` ngoài transaction, `bumpAfterCommit(nhóm)` ở mọi đường ghi (JPA listener `*CacheInvalidation` hoặc gọi tay ở câu ghi hàng loạt); `app.cache.enabled` tắt trong `test` |
| Giới hạn tần suất | `platform/security/{RateLimitFilter, RateLimiter, RedisRateLimiter, RateLimitProperties}` | ADR-0100 (D011). Filter không phải bean, `SecurityConfig` gắn sau `CorsFilter`; đếm `POST` login / register / password theo IP (script Lua trên Redis); vượt ngưỡng → 429 + `Retry-After`; Redis lỗi → fail-open + breaker. `app.rate-limit.*`, tắt ở profile `test`. Nhóm AI (ADR-0110, BR-AI-09): filter đã khớp `POST /api/public/ai/chat` + `/api/me/ai/chat` với hai cửa sổ `ai` (10 / 60 s) rồi `ai-hour` (60 / 3600 s); endpoint chat đã có (T77b, T77c) |
| Phạm vi chi nhánh | `platform/security/{BranchScope, AccessScope}` | ADR-0003, 0006. `CHAIN` / `BRANCH` / `OWNER`; `resolve(id)` cho danh sách, `check(id)` cho dòng đã đọc; OWNER luôn 403 (lọc theo chủ) |
| Audit | `platform/audit/{AuditRecorder, AuditEntry, …}` | ADR-0001, 0098. `record()` `MANDATORY`; `recordIndependently()` `REQUIRES_NEW` chỉ cho thất bại, gọi sau rollback. Snapshot là JSON object, cấm khóa nhạy cảm; `audit_logs` chỉ-thêm ở tầng app (trigger đã gỡ ở V31) |
| Mã chứng từ | `platform/sequence/DocumentCodeGenerator` | ADR-0043, 0107. Liên tục theo `(doc_type, period)` trong `document_counters` (V14); trần 999 999 / tháng |
| Job | `platform/config/SchedulingConfig` | ADR-0007. 4 thread, một instance; job ở `module/<m>/job`, cron `app.jobs.<job>.cron`, không `@Transactional`, lỗi log `<JOB>_FAILED`. Job dài chọn phút lệch nhau (ADR-0056 Q11) |
| Sự kiện đồng bộ | `ApplicationEventPublisher` + `@EventListener` | Convention 07 §7.2; `DomainEventTransactionIT`. Đang dùng: `AccountLockedEvent` / `AccountUnlockedEvent` (→ visit), `BranchClinicCancellationEvent`, `PetDeceasedEvent`, `PetOwnerTransferredEvent` (→ appointment, boarding, visit, care). Ngoại lệ có chủ đích: `ai` ST22 kích hoạt nạp chỉ mục `AFTER_COMMIT` trên luồng nền (`AiIndexRequested`, ADR-0130) vì gọi nhúng không được chạy trong transaction. `StaffLeftBranchEvent` (identity → workforce, BR-NS-09, từ 19/11: phát sau mọi guard và `flush`, listener `MANDATORY`, ADR-0149 bước 5). Khai báo cho tầng 3, chưa có listener: `CustomerMergedEvent` (customer) |
| IP client | `server.forward-headers-strategy: native` | ADR-0002 (dải proxy tin cậy gồm cả `172.x` — mục 7) |
| Logging | `resources/logback-spring.xml` | Profile `docker` log JSON; khác: chữ kèm `[traceId]` |

### 3.2 Module (một dòng mỗi feature; chi tiết ở ADR)

Thứ tự khóa từng vùng: `concurrency-locking.md`; quyết định chi tiết: ADR ở cột cuối. Cột cuối chỉ giữ ADR, nợ và bẫy không thấy được từ tên lớp.

| Module · feature | Endpoint / phạm vi | Lớp chính | ADR · nợ · ghi chú |
|---|---|---|---|
| identity · xác thực | mọi request | `SessionAuthenticationService`, `SessionService`, `MustChangePasswordInterceptor`, `fsm/AccountTransitionHandler` | 0003, 0005, 0021, 0091. Một JOIN `sessions`+`accounts`+`staff_profiles` mỗi request, chỉ đọc; BR-TK-17 miễn `GET /me`, `POST /me/password`, logout |
| identity · refresh token, online | #39 (public) | `RefreshTokenService`, `SessionCleanupService`, `StaffPresence` | 0091. Refresh một lần, dùng lại ⇒ hủy phiên; online ⇔ `access_expires_at > now`. FE đã nối, chưa chạy ≥ 25 phút với BE thật (D055) |
| identity · đăng ký, OTP | #1–3 | `RegistrationService`, `OtpService` | 0010, 0011, 0013. `noRollbackFor = OtpRejectedException` giữ bộ đếm |
| identity · đăng nhập ST01 | #4 | `LoginService` (không tx), `LoginAttemptService` | 0019, 0020. BCrypt ngoài connection; audit thất bại `recordIndependently` sau rollback |
| identity · Google (UC01 + UC03) | #40 (public) | `GoogleLoginService` (không tx), `google/NimbusGoogleIdentityVerifier` | 0152 (Proposed). JWKS ngoài tx; khóa theo `sub` rồi email; 503 khi thiếu `GOOGLE_CLIENT_ID` / JWKS lỗi |
| identity · đăng xuất, đổi / quên mật khẩu | #5–7, #9 | `LogoutService`, `ChangePasswordService`, `PasswordResetService` (không tx) | 0021–0023. Forgot luôn 202 cùng body |
| identity · `/me`, hồ sơ, bác sĩ công khai | #8, #10, #37 | `MeService`, `StaffProfileService`, `PublicVetService` | 0026. Nhân viên thiếu `staff_profiles` = 500 |
| identity · liên kết hồ sơ (UC07), UC22 tại quầy | #11–14, #25–27 | `LinkProfileService`, `CustomerAccountService`, `CustomerEmailChangeService`, `CounterLinkService` | 0025, 0027, 0097 (Proposed). `customers.email` không đồng bộ sau #26 |
| identity · quản trị nhân viên, người gán được | #15–24, #38 | `StaffAdminService`, `StaffAccountService`, `StaffHierarchyPolicy`, `AssignableStaffService` | 0029–0031, 0033, 0034, 0089. 403 phân cấp audit sau rollback |
| identity · khóa / mở khóa | #28–30 | `AccountLockService`, `PendingWorkCollector` | 0035. Phát `AccountLockedEvent` / `AccountUnlockedEvent` |
| identity · [CFG], mẫu, audit | #31–36 | `SystemConfigService` (cache, fail-fast), `SystemConfigEditService`, `NotificationTemplateAdminService`, `AuditLogQueryService` | 0004, 0036–0038, 0098. Reload sau commit; IT đổi [CFG] phải khôi phục V2. D018–D020 |
| identity · API, jobs | — | `StaffDirectoryService`, `AccountContactService`; dọn phiên / refresh / OTP, ST02 | 0008, 0013, 0024, 0111, 0114. OTP dài `code().length()` (0096) |
| care · outbox ST20, thông báo của tôi | care-v1 #5–8 | `NotificationService` (`MANDATORY`), `NotificationDispatchService`, `OutboxMailSender`, `PriorityEmailKickListener`, `MyNotificationService` | 0012, 0014, 0016, 0017, 0039, 0112, 0154. SMTP ngoài tx; `enqueue` không kiểm `required_vars`. #9–10 bỏ (ADR-0165); D057 |
| care · Care Task | care-v1 #1–4 | `CareTaskService` (`CareTaskApi`), `CareTaskDeskService`, `CarePetDeceasedListener`, `CarePetOwnerTransferredListener` | 0079, 0080, 0084, 0107. Quá hạn chống trùng `ON CONFLICT DO NOTHING`. D050 |
| customer · hồ sơ, địa chỉ, tại quầy, thú, cân nặng, dị ứng | customer-v1 #1–23 | `MyCustomerProfileService`, `AddressBookService`, `CounterCustomerService`, `PetService`, `PetLifecycleService`, `PetWeightApiService`, `PetAllergyService` | 0028, 0041, 0068, 0104, 0165 (#22/#23 + `findAllergens` FE-1 cài thay BE-2). Phát `PetDeceasedEvent` / `PetOwnerTransferredEvent`; bên chèn dòng trỏ tới thú gọi `findPetForShare` |
| catalog | catalog-v1 #1–22 | `catalog/{service,controller}`, `CatalogAccess`, `PublicCatalogService`, `CatalogQueryService` | 0071, 0073, 0106, 0151. Ghi chỉ SUPER_MANAGER; audit `PRICE_CHANGED`. D026 |
| branch | branch-v1 #1–21 | `BranchService`, `BranchSchedule`, `ScheduleImpactFinder`, `QuotaService`, `PublicBranchService` | 0029, 0045, 0071, 0106. Có ảnh hưởng mà không `cancelAffected` → 400 BR-CN-04; có thì `BranchClinicCancellationEvent` |
| appointment | appointment-v1 #1–9, ST03, ST05 | `AppointmentBookingService`, `AppointmentChangeService`, `BookingRestrictionService`, `AppointmentNoShowService`, `AppointmentReminderService` | 0045–0057, 0092, 0094. Mã `LH-yyMMdd-<seq>`; hủy muộn → `evaluateAfterViolation` |
| visit · tiếp nhận, hàng đợi, gán / gọi / hủy | visit-v1 #1–9, #11 | `VisitCheckInService`, `VisitQueueService`, `VisitDispatchService`, `VisitReassignService`, `AccountLockedListener` | 0058–0063, 0092. Mã `TN-yyMM-nnnnn`. D029, D042 |
| visit · bệnh án, hoàn tất | #10, #12–15 | `MedicalRecordService`, `VisitCompletionService` | 0066–0070. Hai trigger khóa bệnh án (0153) chưa vào repo |
| visit · mũi tiêm, gợi ý | #18–20, `VaccinationQueryApi` | `VaccinationRecordService`, `VaccinationOptionService`, `VaccinationQueryService` | 0072–0075. Mũi cũ `superseded_at`; lô null (D046), D047. #21 chưa (T28b, 0108) |
| visit · đơn thuốc | #16, #17, `PrescriptionApi` | `PrescriptionService`, `PrescriptionApiService` | 0076–0078, 0103. `markExternalPurchaseAtPayment` chạy được trên bệnh án đã khóa |
| visit · ST04, ST18, hủy nhắc tái khám | cron `30 10/40 7-20`, `30 25 7-20` | `VaccineReminderService`, `FollowUpReminderService`, `VaccineOverdueService`, `FollowUpCancellationService`, `ReminderChannels` | 0082–0084, 0088 n5. Link `_APP` `/booking?petId=&branchId=` (D051) |
| sales · Order, bán lẻ, thuốc mua ngoài | sales-v1 #1–11 | `VisitOrderService` (`VisitOrderApi`), `OrderLineService`, `RetailOrderService`, `OrderExternalPurchaseService` | 0044, 0051, 0103, 0132. Khóa `orders` trước khi đọc; `@Version` (V54) chỉ là chốt chặn |
| sales · thu ngân, ST13 | #12–21 | `CashierShiftService`, `PaymentService`, `CashierShiftAutoCloseService`, `PendingOrderDigestService` | 0064, 0103, 0107. Ca ngoài giờ không tự chốt 00:00 |
| inventory | inventory-v1 #1–17, ST08 | `StockReceiptService`, `StockAdjustmentService`, `StockLedger`, `FefoAllocator`, `StockIssueService` | 0042, 0043, 0087, 0088 (inv), 0144, 0145. `StockLedger` là nơi duy nhất đổi `stock_lots.quantity`; khả dụng = lô chưa hết hạn − `HELD` |
| boarding | boarding-v1 #1–22, sales #9, ST05, ST15 | `KennelService`, `BoardingBookingService`, `BoardingCheckInService`, `CareLogService`, `BoardingCheckoutService`, `BoardingOrderService`, `BoardingOverdueService` | 0065, 0085, 0086, 0107. Guard nội trú BR-LT-17 / 18 (inpatient ADR-0149 §37–40). D084, D085 |
| content · trang, bài viết, feedback, ST24 | content-v1 #1–21 | `PageContentService`, `ArticleService` (jsoup), `FeedbackSubmitService`, `FeedbackReviewService`, `FeedbackCleanupJob` | 0071, 0122, 0131. Feedback không trạng thái; ST24 xóa cứng quá `feedback.retention_days` (03:30:31) |
| report | report-v1 #1–7 | `ReportService`, `ReportPeriod`, 5 `*ReportService` ở module chủ | 0087, 0090. Không bảng, không khóa; kỳ nửa mở giờ VN |
| ai · tri thức UC93, nạp file | ai-v1 #5–#11, #14, FSM #13 | `KnowledgeService`, `KnowledgeImportService`, `fsm/AiDocumentTransitionHandler` | 0130, 0134, 0147. `ai_chunks.embedding` ghi bằng native `CAST(? AS vector)` |
| ai · ST22, ST23, ST25, Gemini | cron `45 */5`, `29 0 4`, `43 10 4` | `KnowledgeIndexer` (luồng `ai-index`), `KnowledgeIndexWriter`, `GeminiClient`, `RecoEventCleanupJob` | 0130, 0167. Nhúng ngoài tx, kích hoạt `AFTER_COMMIT`; profile `test` tắt ST22 / ST23 / ST25 |
| ai · chat, lịch tiêm, gợi ý | ai-v1 #1–#4, #12, #13, #15, #16 | `ChatService`, `PersonalService`, `PersonalIntentRouter`, `PiiMasker`, `DoseGuard`, `RecommendationService`, `CareReminderService`, `CoPurchaseScorer`, `RecoSafetyFilter`, `RecoReasonGenerator`, `RecoEventService`, `ItemProfileController`, `RecoStatsController` | 0133, 0135, 0136, 0141, 0142, 0157, 0165–0169. Rate limit `rl:ai`, `rl:ai-hour`; lịch tiêm tất định; lọc dị ứng trước `RecoAttributes`, ẩn `DISMISSED` sau `c_max`, nhắc `reminders[]` ngoài cache, đồng xuất hiện `C` nhóm `PRODUCT` |
| workforce | workforce-v1 #1–#17 | `Shift{Definition,Assignment,Request,Registration,WeeklySummary}Controller`, listener `StaffLeftBranchEvent` | 0123, 0148–0150. FSM #11, #12; V36, V60, V61. D070, D072–D077 |
| fees · phí vận chuyển ST09 | fees-v1 #1, #2 | `ShippingFeeService` (`ShippingFeeApi.quote`) | 0140. Phí cố định toàn chuỗi. #3–4 chưa |
| shop · giỏ, đặt hàng, đơn của tôi | shop-v1 #1–#11 (UC61, 62, 64) | `CartService`, `OnlineOrderService`, `MyOnlineOrderService`, `OnlineOrderTransitionHandler` | 0143–0145, 0164. Đặt đơn giữ hàng `HELD`; khách hủy chỉ khi `PENDING_PAYMENT` và chưa có giao dịch `SUCCEEDED`; doanh thu ONLINE = tiền hàng lúc `PAID`, không gồm phí vận chuyển (D092) |
| shop · xử lý, giao đơn | shop-v1 UC65 | `OnlineOrderFulfillmentService`, `OnlineOrderNotices` | 0146 (V58), 0163. Chỉ RECEPTIONIST chi nhánh chuyển trạng thái; không đụng kho / Order; FSM #14 khớp 08 (#10 / #13 bỏ); hết lượt giao lại 400 `BR-BH-11`, đơn đứng ở `DELIVERY_FAILED` (D091) |
| shop · ST10, ST12 | cron `20 6/15`, `40 12` | `OnlineOrderPaymentExpiryService`, `OnlineOrderAutoConfirmService` | 0146, 0156, 0161. ST10 bỏ qua đơn còn giao dịch `PENDING` (chờ ST11) |
| payment · UC63 | payment-v1 #1–#3 | `OnlinePaymentService`, `PaymentCallbackFacade` (ngoài tx) → `PaymentCallbackService` → `PaymentOutcomeApplier`; shop `OnlineOrderPaymentService` (`OnlineOrderApi`) | 0159, 0161. IPN luôn 200 `{RspCode}`; mã VNPay `0` = null. D089 |
| payment · ST11 | cron `35 1/5` | `PaymentTransactionExpiryService` (`findDue`, `expire`), `gateway/{Vnpay,Fake}GatewayClient` (chỉ tạo phiên + kiểm IPN) | 0161, 0162. ST11 không hỏi cổng, grace 10 phút; ST14 / `querydr` bỏ (0162), tiền về lệch / muộn chỉ log. IT `shop/PaymentTransactionExpiryIT` (1978). D090 |
| inpatient | inpatient-v1 #1–#10, FSM #24 / #25 | `Admission{Admit,Read,Discharge,Order,Observation}Service`, `AdmissionAssignees`, `api/AdmissionQueryApi`; Visit#7 qua `VisitApi` | 0148 / 0149 (file inpatient, §1–42). V38, V63. D064, D078–D082 |

### 3.3 Interface chéo tầng 3 chưa cài (placeholder, T55b / T55c)

Quy ước (CLAUDE.md *Backend architecture*): ném `UnsupportedOperationException`, không trả giá trị giả. Dạng `default` ở interface cũ (không phá stand-in `new Xxx() {…}` của bên kia); dạng lớp `@Component` ở interface mới. Mỗi cái có `*Tier3PlaceholderTest` (`PlaceholderAssert`); `Tier3Be2ContractWiringIT` kiểm nối bean. Chữ ký là đề xuất, chỉ đổi qua ADR của task cài. Nguồn: `docs/06` §6b, ADR-0113, 0117.

| Interface (bên cung cấp) | Method placeholder | Bản thật trước (06 §6b) |
|---|---|---|
| `StaffDirectoryApi` · `AppointmentQueryApi` · `VisitQueryApi` · `CareTaskApi` · `BoardingQueryApi` · `CashierShiftQueryApi` · `OrderQueryApi` · `StockQueryApi` | `countActiveByBranch` · `countBookedByBranch` · `countOpenByBranch` (cả `VisitQueryApi` lẫn `OrderQueryApi`) · `reassignBranch(from, to)` · `countActiveStaysByBranch` · `hasOpenShift` · `sumQuantityByBranch` — số đếm tồn đọng khi tạm ngừng / đóng chi nhánh (#13) | 7/12 (T75) |
| `AppointmentQueryApi` · `VaccinationQueryApi` · `PetQueryApi` · `CatalogQueryApi` · `BranchQueryApi` (AI nhóm 1, #15) | `findUpcomingBookedOfCustomer` · `findDoseHistory` · `findPetProfile`, `findLivingPetsOfCustomer` · `listActiveProtocols` · `findEmergencyBranches`, `findServiceIdsEnabledAnywhere` | đã cài thật 9/11 (AI-0, ADR-0129) |
| `CatalogQueryApi` · `StockQueryApi` · `VisitQueryApi` · `BoardingQueryApi` · `OrderQueryApi` (AI nhóm 2, #16) | `listRecommendable` · `findProductIdsInStockAnywhere` · `findLastServiceDates`, `countCompletedByService` · `findStaysOfPet`, `countStaysByKennelType` · `findLastPurchaseDates`, `sumSoldUnitsByProduct` | đã cài thật 9/11 (AI-0, ADR-0129) |
| `StockApi` · `StockQueryApi` · `CustomerQueryApi` (thương mại điện tử, #3) | `consumeReservation`, `restock` | 17/11 (T63) |
| ~~`OnlineOrderApi` (shop, #4)~~ | bản thật `OnlineOrderPaymentService` từ UC63 (ADR-0159, 28/11): `OnlineOrderApiPlaceholder` đã xóa | — |
| `PaymentGatewayClient` (payment, **mới**) | cổng thanh toán trung lập (BR-TG-11) — lớp `PaymentGatewayClientPlaceholder`; bản cài VNPay sandbox hoặc `FakeGatewayClient` | T65 (`refund` bỏ ở ADR-0156) |
| ~~`StockApi` · `OrderQueryApi` · `CashierShiftApi` (trả hàng, #8)~~ | bỏ ở ADR-0156: đã xóa cùng `CashierShiftApiPlaceholder` | — |
| `StockApi` · `StockQueryApi` · `VaccinationQueryApi` (chuyển kho, #12) | `transferOut`, `transferIn`, `transferCancel` · `findMovementsOfLot` · `findByStockLot` | 3/12 (T74) |
| Sự kiện (không placeholder) | `CustomerMergedEvent` (#14, T75): đã khai báo, chưa có bên phát / nhận. `StaffLeftBranchEvent` (#1) đã phát và đã nhận từ 19/11 (T58 bước 5) | |

Còn thiếu hẳn (chưa khai báo ở T55, `docs/06` §6b #2, #5, #6, #9–11): `CatalogQueryApi.findMaterialNorms`, `VisitOrderApi.addServiceLine`, `KennelApi.occupyForTreatment`, `AdmissionQueryApi`, `VisitApi.startTreatmentVisit`, `StockApi.issueMaterials`.

## 4. Backend — chưa có

| Hạng mục | Nguồn | Ghi chú |
|---|---|---|
| visit #21 hồ sơ sức khỏe thú (T28b) | BR-KH-07, ADR-0108 | D045 (khóa Order trước khi đọc) |
| Tầng 3 BE-1: Nhân sự (T58–T59), nội trú (T69), feedback không trạng thái + ST24 (T70), trừ vật tư ST07 (T71) | `docs/09`, ADR-0113 | Nhân sự: `workforce-v1` 17 / 17 (ADR-0123, 0148–0150). Nội trú: N0–N8 xong, phần `boarding` / `catalog` chờ BE-2 duyệt (D079, D082, FE D064). Phẫu thuật bỏ (ADR-0125). ST07 chưa có Java |
| Tầng 3 BE-2: phí / định mức vật tư, thương mại điện tử, thanh toán online, kho mở rộng (trả hàng – hoàn tiền bỏ ở ADR-0156), vòng đời chi nhánh, gộp khách, bình luận bài viết | `docs/08`, ADR-0116, 0117 | Schema đã có (V42–V48), interface ở mục 3.3. T62 phí / định mức, T63–T64 đơn online, T65 thanh toán, T74 kho mở rộng, T75 chi nhánh / khách / bài viết |
| Phân hệ AI (chatbot RAG, gợi ý) | `docs/07`, ADR-0109, 0110 | Có V34–V35 (4 bảng, 18 khóa `ai.*`); đã cài ai-v1 #1–#14: nền T77a (UC93, FSM #13, ST22–23, `GeminiClient`), chat công khai #1 (T77b), chat cá nhân #2 và lịch tiêm tất định #3 (T77c), gợi ý #4 và hồ sơ gợi ý #12–13 (T78), nạp file #14 (T89); ADR-0129…0133 Accepted 12/11. Còn lại là AI v2 (T88–T93, ADR-0134…0136 Proposed; V52, V53 của AI) và Q2 (người rà soát KB demo) |
| Gọi `AuditRecorder` ở module còn lại | BR-QT-15 | Snapshot JSON object |
| Công thức báo cáo G11 | BR-BC | Chờ PO (ADR-0090 chỉ thêm `pendingCount`) |

## 4b. Database — migration (`BE/src/main/resources/db/migration/`)

Không bao giờ sửa migration đã chạy (checksum). Số V dùng chung với BE-2; **kế tiếp V71**; V49 để trống cho BE-2; migration hai trigger khóa bệnh án (ADR-0153, viết với số V65) chưa vào repo, khi vào phải lấy số trống kế tiếp. "Chưa xác nhận" = bên kia chưa đồng ý số (note ở `docs/06` §6).

| V | Nội dung (ADR) | Chủ |
|---|---|---|
| 1 | `V1__init_schema.sql` — 55 bảng erd, sắp theo FK. Lệch erd có chủ đích (§13): enum `VARCHAR(30)`, `btree_gist` cho EXCLUDE lưu trú, `audit_logs.actor_account_id` không FK, `payments.amount >= 0` (trigger chỉ-thêm của `audit_logs` đã gỡ ở V31) | |
| 2 | 52 [CFG] khớp `ConfigKey` (0004) | |
| 3–12 | Mẫu `OTP_REGISTER` (V3), index ST20 HIGH (V4, 0012), `pending_expires_at` (V5, 0013), index IN_APP (V6, 0014), 38 index FK → `accounts` (V7, 0018), mẫu đăng nhập / mật khẩu (V8, 0019), `OTP_PROFILE_LINK` + `ix_otp_tokens_customer_id` (V9, 0025), `ix_addresses_customer_id` (V10, 0028), mẫu quản trị nhân viên (V11, 0029), mẫu khóa tài khoản (V12, 0035) | BE-1 |
| 13–15 | Index FK `pets` / `customers` (V13, 0041); `document_counters` + index kho (V14, 0042–0043); `ix_order_lines_order_id` (V15, 0044) | BE-2 |
| 16–18 | `appointment_code_seq` (V16, 0045; **checksum đổi ở `571e0fe`** — cách sửa DB cũ ở `CLAUDE.md` *Persistence*); mẫu hủy do phòng khám (V17, 0052), nhắc lịch (V18, 0056) | BE-1 |
| 19–21 | Thu ngân (V19, 0064); ST05 lưu trú (V20, 0065); seed `page_contents` (V21, 0071) | BE-2 |
| 22 | Mẫu `VACCINE_REMINDER`, `FOLLOW_UP_REMINDER` (+`_APP`); index `care_tasks (vaccination_id)`, `(medical_record_id)`; 3 CHECK trạng thái ↔ cột xử lý (0081, D049). Chưa xác nhận | BE-1 |
| 23 | `vaccinations.overdue_handled_at` (không backfill) + partial index `ix_vaccinations_overdue_scan (next_due_date, id)` (0083). Chưa xác nhận | BE-1 |
| 24–26 | Mẫu `CARE_LOG_ABNORMAL`, `BOARDING_NO_KENNEL_APP` + 2 index (V24, 0085); 3 index boarding / orders + mẫu `BOARDING_OVERDUE*`, `BOARDING_CAPACITY_WARNING_APP` (V25, 0086); mẫu `STOCK_ALERT_DIGEST_APP` (V26, 0087). Chưa xác nhận | BE-2 |
| 27 | Bảng `refresh_tokens` (+ UNIQUE partial một token còn dùng mỗi phiên), `sessions.access_expires_at`, bỏ `accounts.last_seen_at`, [CFG] `session.access_ttl_minutes` (10, 5–720) thay `staff.online_window_minutes` (0091, D024). Profile test thêm `V9000` (`src/test/resources/db/test-migration`, TTL 720) | BE-1 |
| 28 | 4 index FK (`medical_record_addenda.medical_record_id`, `prescription_items.medical_record_id`, `vaccinations.visit_id`, `.vaccine_type_id`) + CHECK `ck_prescription_items_external_reason_tied` (0093, D043). Hai trigger chặn sửa bệnh án khóa: 0093 chấp nhận không làm, 0153 làm ở V65 | BE-1 |
| 29, 30 | `ix_appointments_branch_slot (branch_id, slot_date, slot_start)` (0094, D032); `ix_visits_branch_checked_in_at (branch_id, checked_in_at)` (0095, D041) | BE-1 |
| 31, 32 | `ix_audit_logs_action_created_at` + gỡ 2 trigger chỉ-thêm của `audit_logs` và `forbid_audit_log_change()` (0098, D021); `ix_notifications_account_created (account_id, created_at DESC, id DESC)` (0099, D022) | BE-1 |
| 33 | `unaccent` + `pg_trgm`, `f_unaccent` IMMUTABLE, GIN `ix_customers_full_name_unaccent_trgm`, `ix_pets_name_unaccent_trgm` (0104) | BE-2 |
| 34, 35 | Extension `vector` (cần superuser → ảnh `pgvector/pgvector:pg17`) + `ai_documents`, `ai_chunks`, `ai_chat_logs`, `ai_item_profiles`; 18 khóa [CFG] `ai.*` (DECIMAL đầu tiên, khóa ba đoạn) (0110, T55a) | FE-1 |
| 36–39 | Nhân sự: `shift_definitions`, `shift_assignments`, `shift_requests` (V36); khám tại nhà: cột `is_home_visit`, `home_address`, `home_contact_phone`, `home_fee` của `appointments` (3 CHECK) + `visits.is_home_visit`, `surgeries`, `visit_material_usages` (V37); nội trú: `admissions`, `admission_orders`, `admission_observations` (V38); khiếu nại: `complaints`, `complaint_messages` (V39) (0113, T55b) | BE-1 |
| 40, 41 | 8 khóa [CFG] (`complaint.*` 6, `workforce.*` 2 ⇒ 78) + 40 mẫu thông báo tầng 3 (tên mã / biến là giả định) (V40); `services.medical_type` thêm `SURGERY`, `INPATIENT`, `order_lines.line_type` thêm `HOME_FEE` (V41; bảng của BE-2, chưa xác nhận) (0113) | BE-1 |
| 42 | 4 CHECK của `orders` cho nguồn `ONLINE` (không Visit / lưu trú, `payment_id` luôn NULL, `cancel_type` thêm `ONLINE_CUSTOMER`, `ONLINE_EXPIRED`); tiền online ở `payment_transactions`; Java `OrderSource` chưa có ONLINE (T63) (0116) | BE-2 (BE-1 làm thay) |
| 43–48 | Phí / định mức vật tư (V43), đơn online + giỏ + giữ hàng (V44), `payment_transactions` (V45), trả hàng – hoàn tiền (V46; gỡ ở V66, ADR-0156), chuyển kho + kiểm kê (V47), vòng đời chi nhánh + gộp khách + bình luận bài viết (V48); 7 khóa [CFG] ⇒ 85 (V44–V46, V48) (0117, T55c). V49 để dành cho TBD-1 / TBD-2 | BE-2 |
| 50 | Index `refresh_tokens (expires_at, id)` cho job dọn refresh token (0114, trả D054); V49 bỏ trống cho BE-2 | BE-1 |
| 51 | Gỡ khiếu nại (ADR-0122, 0131): `DROP` `complaint_messages`, `complaints` (V39); xóa 6 khóa `complaint.*` và 7 mẫu `COMPLAINT_*` (V40) ⇒ 80 khóa, 63 mẫu; thêm khóa `feedback.retention_days` (30, 7–365) và index `feedbacks (created_at)`, `(branch_id, created_at)`; không đụng cột `feedbacks` | BE-1 |
| 52 | `ai_general_knowledge_switch`: [CFG] `ai.chat.general_knowledge_enabled` (BOOL, mặc định `false`) cho công tắc kiến thức chung (ADR-0136, T92). | FE-1 |
| 53 (AI) | `ai_business_intent_and_article_sync`: `ai_documents.external_id` (+ UNIQUE một phần `uq_ai_documents_external_id`, đồng bộ bài viết ST22); `ai_chat_logs.source_type` (CHECK 5 giá trị `DATABASE`, `KNOWLEDGE_BASE`, `GENERAL_KNOWLEDGE`, `KNOWLEDGE_BASE_AND_GENERAL`, `SAFETY`); [CFG] `ai.chat.business_intent_enabled` (BOOL, mặc định `false`) (ADR-0134, 0136; T90). V53 từng giữ cho D062, nay AI đã lấy | FE-1 |
| 54 | `orders.version BIGINT NOT NULL DEFAULT 0` cho `@Version` của `SalesOrder`: lưới an toàn chống ghi đè bản cũ, trả D045 (0132). Bảng của BE-2, BE-1 làm thay; chờ BE-2 xác nhận số | BE-2 (BE-1 làm thay) |
| 55 | Feedback không trạng thái (ADR-0122, 0131): bỏ `feedbacks.status`, `seen_at`, `resolved_by`, `resolved_at`, `resolution_note` (kèm CHECK, FK, index dính cột); đi cùng code content. **Trước là V52**, đổi số 15/11 vì trùng V52 của AI; đã áp lên DB demo 5433 (V56 `drop_feedback…` của `dev`, cùng DDL, đã xóa 23/11/2026) | BE-1 |
| 56 | `ai_pet_context`: `ai_chat_logs.used_pet_context` (cờ, NOT NULL, mặc định `false`) + khóa [CFG] `ai.chat.pet_context_enabled` (BOOL, `false`; BR-AI-32, ADR-0135, T91) | FE-1 |
| 57 | `ai_open_domain_and_chat_intent`: `ai_chat_logs.intent` (nhãn ý định, nullable) + khóa [CFG] `ai.chat.open_domain_enabled` (BOOL, `false`; BR-AI-33, ADR-0136, T92 phần 2) | FE-1 |
| 58 | `online_orders.delivery_failure_reason VARCHAR(500)` (lý do giao thất bại gần nhất; task 126, ADR-0137 D2, ADR-0146) | BE-2 |
| 59 | `ai_ingest_limits_and_document_risk`: khóa [CFG] `ai.ingest.max_file_kb` (INT, 2048, 256–10240), `ai_documents.risk_level` (LOW / MODERATE / HIGH, nullable), `topic` thêm `SAFETY` / `LIFESTYLE` (BR-AI-29, BR-AI-30, ADR-0147, T89) | FE-1 |
| 60 | Nhân sự (T59 N3-S5b, ADR-0150): `shift_requests.current_shift_definition_id` (ca lúc gửi, NOT NULL FK, backfill từ phân ca) + CHECK `ck_shift_requests_swap_differs`; trả D074-b. Lấy V60 vì `origin/dev` đã có V55–V59 (V55 / V56 của nhánh này trùng số, D069; đã sửa 23/11/2026: V55 Nhân sự thành V61, V56 feedback bỏ) | BE-1 |
| 61 | Nhân sự (T58, ADR-0123; đánh số lại từ V55 ngày 23/11/2026): `shift_assignments.source` (`SELF` / `MANAGER`, NOT NULL CHECK, bỏ DEFAULT sau khi thêm cột) + khóa [CFG] `workforce.weekly_required_shifts` (INT, 10, 1–30; BR-NS-12) ⇒ 86 khóa. Java của `workforce`: xem mục 3.2 | BE-1 |
| 62 | Gallery ảnh sản phẩm (ADR-0151, Proposed; FE-1 làm thay BE-2 theo yêu cầu của Hiến 24/11/2026): `products.gallery_urls` JSONB `NOT NULL DEFAULT '[]'` + CHECK `chk_products_gallery_urls` (mảng, tối đa 8 phần tử). Chi tiết ở ADR-0151 | BE-2 |
| 63 | Nội trú (T69 N1, `docs/adr/0149-inpatient-foundation-entities-fsm.md`): `ck_admissions_source` (đúng một trong `boarding_booking_id` / `kennel_id`; bảng rỗng nên không dọn dữ liệu) + seed `INPATIENT_OBSERVATION_ABNORMAL` (EMAIL) / `_APP` (IN_APP). Đánh số lại từ V62; đã kiểm `origin/dev`, `origin/dung`, `origin/Hien` (22/11); không dùng V49 | BE-1 |
| 64 | Đăng nhập / đăng ký bằng Google (T94, ADR-0152, Proposed; FE-1 làm thay BE-1): `accounts.google_sub VARCHAR(255)` + `uq_accounts_google_sub` UNIQUE + `ck_accounts_google_customer_only` CHECK (`google_sub IS NULL OR role = 'CUSTOMER'`). Java: mục 3.2 (identity · đăng nhập / đăng ký bằng Google) | BE-1 |
| 65 | Hai trigger khóa bệnh án (ADR-0153, Proposed; Hiến chốt 25/11/2026, làm thay BE-1): `trg_medical_records_locked_guard` (`BEFORE UPDATE` trên `medical_records`: khi `locked_at IS NOT NULL` chặn đổi `examination`, `diagnosis`, `treatment_plan`, `internal_note`, `follow_up_date`, `visit_id`, `locked_at`; cho ST04, `last_edited_by`, `updated_at`), `trg_medical_record_addenda_no_update_delete` và `trg_medical_record_addenda_no_truncate` (bản bổ sung chỉ INSERT); SQLSTATE 23514 → 409 `CONCURRENCY_CONFLICT`. Không đổi Java | BE-1 |
| 66 | Bỏ trả hàng và hoàn tiền (ADR-0156, Proposed, BE-2 27/11/2026): `DROP TABLE refunds`, `return_request_lines`, `return_requests`; xóa [CFG] `payment.refund_max_attempts`, `returns.window_days` (86 → 84); xóa 6 mẫu `RETURN_*` / `REFUND_*`; `ck_stock_adjustments_reason` bỏ `RETURN_DISCARD`. V65 (ADR-0153) phải vào repo trước khi áp V66 lên DB dùng chung | BE-2 |
| 67 | Công tắc `ai.chat.intent_llm_enabled` (ADR-0157, Proposed, FE-1 27/11/2026): thêm [CFG] BOOL mặc định `true` (84 → 85); viết là V66, đổi số vì V66 của BE-2 vào `origin/dev` trước; chưa áp DB demo | FE-1 |
| 68 | Bỏ ST14 đối soát cổng (ADR-0162, Proposed, 30/11/2026): `DROP TABLE reconciliation_items`, `payment_reconciliations` (V45); ERD 83 → 81 bảng, FK tới `accounts` 70 → 69 | BE-1 cho BE-2 |
| 69 | AI v2 S3 (T95, ADR-0165, Proposed, 4/12/2026): tạo bảng `pet_allergies` (CHECK `ck_pet_allergies_allergen` 10 dị nguyên, `ck_pet_allergies_removed`, partial unique `(pet_id, allergen) WHERE removed_at IS NULL`, FK `pets`/`accounts`); `ai_item_profiles` thêm `edible`, `ingredients_verified`, `ingredient_tags` + 2 CHECK. ERD 81 → 82 bảng, FK tới `accounts` 69 → 71 | FE-1 (cài `pet_allergies` thay BE-2, chờ xác nhận) |
| 70 | AI v2 S4 (T97, ADR-0167, Proposed, 4/12/2026): tạo bảng LOG `ai_reco_events` (`ux_ai_reco_events_shown_daily`, `ix_ai_reco_events_pet_dismissed`, `ix_ai_reco_events_created_at`, không FK tới `customers`/`pets`); thêm 2 [CFG] `ai.reco.dismiss_days` (90), `ai.reco.event_retention_days` (365). ERD 82 → 83 bảng, 85 → 87 [CFG] | FE-1 |
| 71 | AI v2 S6 (T99, ADR-0169, Proposed, 4/12/2026): thêm 2 [CFG] đồng xuất hiện `ai.reco.copurchase_min_support` (`INT`, `3`, `1..50`) và `ai.reco.weight_copurchase` (`DECIMAL`, `0.2`, `0..0.5`). 87 → 89 [CFG] | FE-1 |
| 72 | Công tắc `ai.chat.guard_llm_check_enabled` (ADR-0171, Proposed, 5/12/2026): [CFG] BOOL mặc định `true`, cho LLM xác nhận từ khóa cấp cứu / y khoa; lỗi giữ chặn như cũ | FE-1 |

- **PK đặc biệt (9 bảng):** 1–1 (`staff_profiles`, `kennel_types`, `medical_records`, `boarding_check_ins`), ghép (`branch_services`, `branch_quota_defaults`), chuỗi (`system_configs`, `notification_templates`, `page_contents`). Bảng LOG chỉ `created_at`. Tên ràng buộc `ck_ / uq_ / ix_ / ex_`.
- **Thứ tự xóa cứng** (app xóa con trước, cùng tx): BR-TK-08 `otp_tokens` → hồ sơ online → `accounts`; BR-TK-19 `addresses` → hồ sơ online → gán `account_id` (flush trước, `uq_customers_account_id` không deferrable); BR-KH-06 `weight_records`, `pet_allergies` → `pets`; BR-KB-04 hoàn kho + `stock_movements` → `vaccinations` → `order_lines`; BR-KB-03 `prescription_items` → `order_lines` (dòng `DRUG`, bệnh án giữ).
- **TBD còn mở:** Care Task `VACCINE_*` đã hủy lúc ghi mũi không mở lại khi xóa mũi — PO chưa xác nhận (ADR-0075, visit-v1 Q4); hủy nhắc tái khám không khôi phục khi lịch bị hủy / `NO_SHOW` và không xét bệnh án chưa khóa (D052, ADR-0084).
- **DB cũ:** `baseline-on-migrate` tắt; volume còn lịch sử Flyway lạ → không khởi động → `docker compose down -v` (hỏi trước, mất dữ liệu). Volume do `postgres:17` tạo cần xử lý collation khi đổi sang ảnh pgvector (`CLAUDE.md` *Gotchas*).

## 5. Luồng request

```
TraceIdFilter → [RateLimitFilter cho POST login/register/password] → SecurityFilterChain (JwtAuthenticationFilter: verify JWT → SessionAuthenticator tra phiên → principal)
  → MustChangePasswordInterceptor (BR-TK-17, /api/**)
  → Controller (@Valid, @PreAuthorize; ApiResponse<…>)
  → Service (@Transactional; BranchScope; guard → BusinessRuleViolationException) → [TransitionHandler] → Repository
Lỗi → GlobalExceptionHandler → ErrorResponse{success,errorCode,message,statusCode,timestamp,traceId}
Job: Scheduler (4 thread) → {Việc}Job.run() (không tx, MDC traceId) → Service (tx theo bản ghi / lô); lỗi log <JOB>_FAILED
```

## 6. Frontend (`FE/`)

- **Stack:** React 18, Vite, TypeScript, React Router 6, React Query 5, Zustand, react-hook-form + zod, Tailwind 4 + Radix, Vitest, Playwright. Chi tiết, bẫy và quy ước mock: `docs/architecture/frontend-notes.md`.
- **Routes** (`src/app/App.tsx`): công khai; mọi role đã đăng nhập; khách A02 (`/booking`, `/pets`, `/review`, `/boarding-bookings…` sau `RequireLinkDecision`); bàn làm việc `/staff/*` và back office `/admin/*` trong `StaffShell`. Chặn route: `RequireRole`. Nhiều route thuộc phạm vi cũ / tầng 3 (shop, membership, vouchers…) — đối chiếu `docs/INDEX.md` trước khi nối API.
- **API:** một client `shared/api/axios.ts` (`VITE_API_URL`, mặc định 8081), lỗi `ApiError` + `ruleId`. Mock theo hợp đồng `shared/api/mock/` bật ở `npm run dev` (`VITE_API_MOCK=false` để gọi BE thật). Đã chạy với BE thật: bàn làm việc, thu tiền, báo cáo, Care Task, content (T49, 27/10 – 1/11); mock lưu trú #13–22 chưa chạy với BE thật. Trang quản trị nội dung (`/admin/page-contents`, `/admin/articles`), góp ý (`/admin/feedbacks`, `/review`) và Care Task (`/admin/care-tasks`) chạy mock. `clinic.api.ts` / `clinic-db.ts` / `useClinic.ts` là mã chết (xóa ở T57). `mock-api.test.ts` cố ý assert mock trả 404 cho path chưa có mock (`/api/visits/1/not-yet-built`).
- **Chạy với BE thật (T49):** BE `SERVER_PORT=8082`, `VITE_API_MOCK=false VITE_API_URL=http://localhost:8082 npx vite`; BE **không trả `branchId` ở `POST /auth/login`** (dùng `useStaffBranch()`). Cách dựng lại và màn bị BE chặn: `docs/testcases/T49-fe.md` §D, §F.
- **Khuyết tật:** 2 `QueryClient` (`main.tsx`, `App.tsx` thắng); Vite proxy 8080 ≠ axios 8081; refresh token đã nối (D055) nhưng chưa chạy với BE thật.

## 7. Nợ cấu hình & tài liệu (đừng tin, hãy kiểm tra)

| Chỗ | Vấn đề |
|---|---|
| `application*.yml` | `open-in-view: false` (ADR-0020); `accept-float-as-int: false` (ADR-0032); access token 10 phút + refresh (ADR-0091, [CFG] `session.access_ttl_minutes`); mail health bật → chạy BE ngoài Docker cần `mailpit`. Tham số job `app.jobs.*` và `app.rate-limit.*` là vận hành, không phải [CFG] |
| `.github/workflows/ci.yml` | Trigger `main, dev`; PR chạy kiểm conflict marker + compile + unit + FE; `integration-tests` chỉ push `main` / chạy tay; lint còn `\|\| true` (ADR-0121, trả D060; chưa chạy thật trên Actions) |
| `.gitignore` `docs/dept` | Sổ nợ chỉ có trên máy BE-1; điều BE-2 cần ghi ở `06-module-contracts.md` §6 |
| `docs/convention/backend/` | TBD còn mở: tên command, cách trả cảnh báo không chặn, khóa sức chứa chuồng |
| `server.forward-headers-strategy: native` | Dải proxy tin cậy gồm gateway Docker `172.x`: ở dev client giả được `X-Forwarded-For`. Môi trường thật: không publish 8080 hoặc thu hẹp `internal-proxies` (ADR-0002) |
| Redis | Cổng publish, không mật khẩu (D056, chấp nhận — ADR-0115) |
| ADR trùng số | `0088` (BE-2 `inventory-expiring-soon-flag` vs BE-1 `n5-unlock-flag-…`), `0123` (FE refresh token vs Nhân sự), `0124` (`bo-kham-tai-nha` vs nội trú); số 0126–0128 chừa để đổi số. ADR-0110/0113/0116/0117/0129/0130 còn Proposed Từ 13–14/11 trùng thêm `0131` (AI chat công khai vs T70 gỡ khiếu nại) và `0132` (AI chat cá nhân vs `orders.version`); đã xử lý 16/11: ADR AI đổi sang `0141` và `0142`, ADR T70 / D045 giữ `0131` / `0132` (đổi số bên đó buộc sửa chú thích của migration V51 / V54 / V55). `0122` (spike AI vs bỏ khiếu nại) vẫn trùng. Từ 23/11/2026 hết trùng `0137`–`0139`: ADR Nhân sự của BE-1 đổi thành `0148`–`0150` (số kế tiếp 0151). |
| Flyway trùng số | **Đã sửa 23/11/2026 (D069, sửa merge PR #33):** V55 = `drop_feedback_status_columns` và V56 = `ai_pet_context` giữ như đã áp lên DB demo 5433; `V56__drop_feedback_status_columns` (bản đánh số lại của BE-1, cùng DDL) đã xóa; V55 Nhân sự đổi thành **V61**; V60 giữ. Số tự do kế tiếp **V64**. DB cục bộ đã áp bản cũ (V55 Nhân sự hoặc V56 feedback) phải dựng lại |
| Era IT trùng | **Mở (D069):** IT của `dev` dùng era 2042–2051 (`ChatIT` 2042 … `OnlineOrderFulfillmentIT` 2051) trùng IT workforce cùng năm (`ShiftAssignmentFsmIT` 2042, `ShiftAssignmentLockIT` 2051 …); một bên đổi sang era từ 2093 trở đi (`docs/architecture/testing-notes.md`) |
| Dấu conflict | Đã gỡ khỏi 4 file test BE và 8 file tài liệu (23/11/2026). Marker có thể dài 8 ký tự: sau mỗi rebase / merge chạy `git grep -nE '^(<{7,}|={7,}[[:space:]]*$|>{7,})'` trên cả repo, kể cả `BE/src/test` |
