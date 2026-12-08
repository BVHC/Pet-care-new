# Đăng nhập / đăng ký bằng Google — thiết kế

Ngày: 24/11/2026 · Người quyết: Hiến (FE-1, nhóm trưởng) · Module chạm tới: identity (BE-1, Mạnh), FE auth.
Số dự kiến: **ADR-0152**, **Flyway V63**, **identity-v1 #40** (đã kiểm `origin/dev`, `origin/manh`, `origin/dung` ngày 24/11: còn trống; kiểm lại ngay trước khi tạo file). Dời từ V62 / ADR-0151 ngày 24/11 vì gallery ảnh sản phẩm đã dùng hai số đó.

## 1. Mục đích

Nút "Tiếp tục với Google" (`LoginPage`) và "Đăng ký với Google" (`RegisterPage`) đang là nút trang trí (`GoogleButton` trong `FE/src/pages/auth/AuthField.tsx`, không có `onClick`); BE không có endpoint nào. Hiến muốn tính năng **chạy thật** (không phải mock cho demo): khách bấm nút, chọn tài khoản Google, vào hệ thống — lần đầu thì tạo tài khoản, lần sau thì đăng nhập.

## 2. Mục tiêu, không làm, phản mục tiêu

**Mục tiêu**
- Khách (CUSTOMER) đăng nhập bằng Google; lần đầu tạo tài khoản + hồ sơ khách online, bỏ bước OTP vì Google đã xác minh email.
- Email Google trùng tài khoản khách đã có → đăng nhập vào đúng tài khoản đó (giữ thú cưng, lịch sử).
- Giữ nguyên mọi luật khác của đăng nhập: khóa tạm BR-TK-09, khóa BR-TK-11, phiên + refresh token (ADR-0091), cờ liên kết BR-TK-19.

**Không làm**
- Nhân viên (A03–A08) đăng nhập bằng Google.
- One Tap / tự đăng nhập, gỡ liên kết Google, màn "gắn Google" trong hồ sơ, đăng nhập bằng nhà cung cấp khác.
- Đổi mật khẩu (UC05) cho tài khoản chỉ có Google: dùng "Quên mật khẩu" để đặt mật khẩu.

**Phản mục tiêu** (chạy được nhưng vẫn coi là hỏng)
- Ai đó chiếm được tài khoản qua đường Google (đặc biệt: đăng ký trước bằng email nạn nhân rồi chờ).
- IT hoặc unit test gọi Google thật.
- Gọi HTTP ra Google trong transaction DB.
- Đăng nhập bằng mật khẩu và đăng ký bằng OTP thay đổi hành vi; đặt lại mật khẩu (quên mật khẩu) có tác dụng phụ nào ngoài việc gỡ `google_sub` (tác dụng phụ duy nhất được chấp nhận, xem 6.5).

## 3. Ràng buộc

- Google chỉ chấp nhận origin `http` với `localhost`. Demo cuối chạy **localhost trên máy demo** (Hiến chốt 24/11) ⇒ đăng ký origin `http://localhost:5173` (Vite) và `http://localhost:3000` (FE Docker, T85).
- Consent screen để chế độ Testing ⇒ chỉ email trong danh sách "Test users" đăng nhập được (tối đa 100). Muốn ai cũng đăng nhập được thì Publish app; scope `openid email profile` không cần Google duyệt.
- Quy ước dự án: không gọi nhà cung cấp ngoài trong transaction; BCrypt ngoài transaction; mỗi use case một `@Transactional`; module chỉ gọi `api/` của module khác; không 422; Flyway không sửa migration đã chạy; ADR bất biến khi Accepted.
- Module identity là của BE-1 (Mạnh): phải báo Mạnh trước khi gộp.

## 4. Các phương án (Hiến chọn A)

| | Cách | Đánh đổi |
|---|---|---|
| **A (chọn)** | Google Identity Services (GIS) với nút do Google vẽ → FE nhận ID token (`credential`) → BE kiểm chữ ký qua JWKS của Google | Ít mã nhất, không có bí mật nào phải giữ. Nút trông theo mẫu Google (chỉnh được theme, shape, cỡ, chữ) thay vì nút tự vẽ hiện tại. |
| B | GIS luồng popup "code" giữ nút tự vẽ → BE đổi code lấy token bằng client secret | Giữ được giao diện, nhưng thêm `GOOGLE_CLIENT_SECRET` phải bảo quản và thêm một lệnh gọi Google có thể lỗi. |
| C | Spring `oauth2-client` chuyển hướng phía server | Dựa trên session cookie, không khớp JWT không trạng thái hiện tại; FE và BE khác cổng. Loại. |

## 5. Quyết định của Hiến (24/11)

1. Nút: **nút chuẩn của Google** (phương án A).
2. Email trùng tài khoản khách đã kích hoạt: **tự gắn vào tài khoản đó**; mật khẩu cũ vẫn dùng song song.
3. Khách mới đăng ký bằng Google: **hộp thoại xác nhận** gồm 2 ô tích BR-TK-02 (đủ 18 tuổi, đồng ý điều khoản) + **SĐT không bắt buộc** (để cờ liên kết BR-TK-19 vẫn bật được khi SĐT trùng hồ sơ tại quầy).
4. Demo chạy localhost.
5. (Sau builder check) **Chỉ tự gắn / thay tài khoản `PENDING` khi Google là bên có thẩm quyền về email**: email `@gmail.com` hoặc token có claim `hd` (Google Workspace). Email khác (ví dụ `abc@yahoo.com` gắn vào tài khoản Google) có thể đã đổi chủ sau khi Google xác minh (hướng dẫn "Verify the Google ID token" của Google): chưa có tài khoản thì vẫn tạo mới; đã có tài khoản (`ACTIVE` hoặc `PENDING`) thì từ chối, mời đăng nhập bằng mật khẩu.

## 6. Thiết kế

### 6.1 Luồng người dùng

```
LoginPage / RegisterPage
  └─ nút Google (GIS renderButton) ──popup Google──► credential (ID token)
       └─ POST /api/auth/google {credential}
            ├─ 200 LoginResponse ──► giống đăng nhập mật khẩu: lưu phiên,
            │                         linkDecisionPending ? /account/link : (from ?? homePathFor(role))
            ├─ 400 BR-TK-02 (chưa có tài khoản, chưa đồng ý)
            │     └─ mở GoogleConsentDialog: [ ] Tôi đủ 18 tuổi  [ ] Tôi đồng ý điều khoản  SĐT (tùy chọn)
            │          └─ POST /api/auth/google {credential, isAdult, termsAccepted, phone} ──► 200 như trên
            └─ lỗi khác ──► toast plainMessage(err)
```

Cùng một endpoint cho cả hai trang: BE tự biết là đăng nhập hay tạo mới. Hộp thoại giữ `credential` trong bộ nhớ và gửi lại (ID token sống ~1 giờ).

### 6.2 Contract `POST /api/auth/google` (identity-v1 #40, UC01 + UC03, public)

Request `GoogleLoginRequest`:

| Trường | Kiểu | Ràng buộc |
|---|---|---|
| `credential` | string | bắt buộc, `@NotBlank`, `@Size(max = 4096)` |
| `isAdult` | boolean | không bắt buộc; chỉ dùng khi tạo tài khoản |
| `termsAccepted` | boolean | như trên |
| `phone` | string | không bắt buộc; cùng định dạng với `phone` của `RegisterAccountRequest`; chỉ dùng khi tạo tài khoản |

Response 200: `LoginResponse` **y hệt** `POST /auth/login` (không thêm trường).

Thứ tự lỗi (cố định, viết vào ADR và contract):

| # | Điều kiện | Kết quả |
|---|---|---|
| 1 | Vượt hạn mức IP nhóm login | 429 (RateLimitFilter) |
| 2 | Body sai JSON / sai kiểu | 400 `MALFORMED_REQUEST` |
| 3 | Vi phạm ràng buộc trường | 400 `VALIDATION_FAILED` |
| 4 | `GOOGLE_CLIENT_ID` trống, hoặc không lấy được JWKS của Google (mạng, hết giờ) | **503** `SERVICE_UNAVAILABLE` (xem 6.4) |
| 5 | Token không hợp lệ: chữ ký, `iss`, `aud`, `exp`, thiếu `sub`/`email`, `email_verified` ≠ true | 401, message chung "Đăng nhập Google không thành công. Vui lòng thử lại" |
| 6 | Tài khoản tìm được (6.3) là nhân viên | 400 `BR-TK-17` "Tài khoản nhân viên đăng nhập bằng email và mật khẩu" |
| 7 | Tài khoản khách tìm theo email đã gắn `google_sub` khác `sub` của token | 401, message chung như #5 (dùng `InvalidCredentialsException(String message)`: constructor mới, giữ nguyên class để `noRollbackFor` vẫn commit audit, đúng như §6.3 và mã thật; message mặc định cũ "Email hoặc mật khẩu không đúng" không dùng được cho đường Google) |
| 7b | Tài khoản khách theo email (`ACTIVE` chưa gắn, hoặc `PENDING`) mà email **không** có thẩm quyền (không `@gmail.com`, không `hd`) | 400 `BR-TK-01` "Email này đã có tài khoản. Vui lòng đăng nhập bằng email và mật khẩu" |
| 8 | Tài khoản khách `ACTIVE` đang khóa tạm do sai mật khẩu | 400 `BR-TK-09` (cùng message với đăng nhập mật khẩu) |
| 9 | Tài khoản khách `ACTIVE` có `is_locked` | 400 `BR-TK-11` |
| 10 | Chưa có tài khoản ACTIVE (không có, hoặc chỉ có `PENDING`) mà `isAdult` hoặc `termsAccepted` không phải `true` | 400 `BR-TK-02` |
| 11 | Hai request tạo cùng email / cùng `sub` chạy song song | 409 (ràng buộc unique, convention 06) |

Ghi chú BR-TK-10: #6 và #10 cho biết email có tài khoản hay chưa, nhưng chỉ với người **đã chứng minh sở hữu email đó qua Google**, nên không trái mục đích của BR-TK-10. Ghi rõ trong ADR để khỏi bị bắt lỗi sau.

### 6.3 BE: cấu trúc và transaction

Mô phỏng đúng cặp `LoginService` (không transaction) / `LoginAttemptService` (transaction) hiện có:

- **`GoogleLoginService`** (facade, không `@Transactional`):
  1. `GoogleIdentityVerifier.verify(credential)` → `GoogleIdentity(sub, email, name)` — gọi mạng, ngoài transaction.
  2. Chuẩn hóa email `strip().toLowerCase(Locale.ROOT)` như các luồng khác.
  3. Gọi phần có transaction; bắt `LoginRejectedException` → `audit.recordIndependently(...)` rồi ném lại (giống `LoginService`).
  - Giữ một **hash BCrypt không dùng được**, tính một lần lúc khởi động: `passwordEncoder.encode(UUID.randomUUID().toString())`, không lưu chuỗi gốc (cùng ý tưởng `dummyHash` của `LoginService`). Tài khoản tạo qua Google lưu hash này: không ai biết mật khẩu, so mật khẩu vẫn chạy đủ một lần BCrypt (giữ thời gian phản hồi), và không phải đổi `password_hash` sang NULL (tránh sửa `LoginAttemptService:131` và mọi luồng mật khẩu).
- **Phần có transaction**: method mới **`LoginAttemptService.loginWithGoogle(GoogleIdentity identity, GoogleLoginRequest request, String unusableHash, String ipAddress, String userAgent)`** với `@Transactional(noRollbackFor = InvalidCredentialsException.class)` — đặt trong `LoginAttemptService` vì class này đã có đủ phụ thuộc (`accounts`, `sessions`, `audit`, `clock`, ...) và các helper `succeed`, `failedEntry`, `MSG_*`; thêm phụ thuộc `CustomerApi`, `OtpTokenRepository`, `AccountTransitionHandler`, `EntityManager` vào constructor (cập nhật mọi chỗ `new LoginAttemptService(...)` trong test).
  - Tìm và khóa (quyết định của Claude, theo hướng dẫn của Google "định danh người dùng bằng `sub`, email có thể đổi"): **trước** `findByGoogleSubForUpdate(sub)` (repository method mới, `@Lock(PESSIMISTIC_WRITE)` giống `findByEmailForUpdate`; mệnh đề SQL do Hibernate sinh: `javap` trên `PostgreSQLSqlAstTranslator.getForUpdate()` của Hibernate 6.6.45 / 6.6.53 trả ` for no key update`, javadoc của `AccountRepository` ghi `FOR UPDATE`; chưa xác minh bằng log SQL lúc chạy, nên không dựa vào mệnh đề cụ thể); không thấy **mới** `findByEmailForUpdate(email)`. Mỗi request chỉ khóa **một** dòng `accounts` (thấy theo `sub` thì không khóa thêm dòng theo email, kể cả khi email của token đang thuộc tài khoản khác — `sub` thắng, tài khoản kia không bị đụng). Đọc dưới khóa, không đọc trước khi khóa. Thứ tự khóa `accounts → customers` như ADR-0025 mục 8.
  - Thấy theo `sub`: là khách `ACTIVE` (cột chỉ có ở khách, xem V63) → guard #8, #9 → `succeed(...)`. Email tài khoản giữ nguyên, không đồng bộ theo email Google.
  - Không thấy theo `sub`, quyết định theo tài khoản của email:

| Tài khoản theo email | Xử lý |
|---|---|
| Role ≠ CUSTOMER (mọi trạng thái) | #6 `BR-TK-17`; audit `LOGIN_FAILED` lý do mới `GOOGLE_STAFF` |
| CUSTOMER `ACTIVE`, `google_sub` khác | #7: ghi audit `LOGIN_FAILED` lý do `GOOGLE_SUB_MISMATCH` rồi ném `new InvalidCredentialsException(GOOGLE_FAILED_MESSAGE)` (constructor mới nhận message; giữ nguyên class để `noRollbackFor` vẫn commit audit) |
| CUSTOMER `ACTIVE`, `google_sub` NULL, email không có thẩm quyền | #7b `BR-TK-01`; audit `LOGIN_FAILED` lý do `GOOGLE_EMAIL_NOT_AUTHORITATIVE` |
| CUSTOMER `ACTIVE`, `google_sub` NULL, email có thẩm quyền | guard #8 (`isTemporarilyLocked(now)`), #9 (`isLocked()`) → gắn `sub` → `succeed(...)` (mở phiên, reset bộ đếm, cờ BR-TK-19, audit `LOGIN_SUCCEEDED`) |
| CUSTOMER `PENDING`, email không có thẩm quyền | #7b `BR-TK-01` (không xóa gì) |
| CUSTOMER `PENDING`, email có thẩm quyền | **Không kích hoạt tại chỗ** (chống chiếm tài khoản đăng ký trước: mật khẩu `PENDING` có thể của người khác). Guard #10, rồi xóa đúng như ST02: `otpTokens.deleteByAccountId`, `customers.deleteOnlineProfileOfUnverifiedAccount` (tự `flush()`), `accounts.deletePendingById` (== 1), rồi đi tiếp như "không có". **Không** áp #8, #9 cho dòng `PENDING` (quyết định của Claude): ST02 vốn xóa cả dòng `PENDING` đang bị khóa (`AccountRepository.lockExpiredPending` không lọc khóa), và nếu khóa thắng thì kẻ đăng ký trước chỉ cần gõ sai mật khẩu 5 lần (`LoginAttemptService:136-148` đếm sai trước khi xét `PENDING`) là chặn được chủ thật của email. Ngay sau `deletePendingById` **bắt buộc** `entityManager.detach(pending)` trước `Account.registerCustomer(...)`: entity `PENDING` đã nạp vẫn nằm trong persistence context sau lệnh xóa native, không để nó dính vào flush của tài khoản mới cùng email |
| Không có | Guard #10 → tạo mới (dưới đây) |

  - **Tạo mới** (dùng lại cạnh FSM có sẵn, không thêm cạnh): `transitions.validateInitial(PENDING)` → `Account.registerCustomer(email, unusableHash, pendingExpiresAt)` (`pendingExpiresAt` theo [CFG] như `RegistrationService`) → `transitions.validateTransition(PENDING, ACTIVE)` → `account.verify()` → gắn `google_sub` → `save` → `customers.createOnlineProfile(accountId, fullName, phone)` → nếu có `phone` thì `customers.flagLinkDecisionIfPhoneMatches(accountId)` → `succeed(...)`.
  - `fullName`: claim `name`; trống thì `given_name` + `family_name`; vẫn trống thì phần trước `@` của email; `strip()`, rồi cắt tối đa **100 code point** (`customers.full_name VARCHAR(100)`; cắt theo code point bằng `s.substring(0, s.offsetByCodePoints(0, 100))` khi `s.codePointCount(0, s.length()) > 100`, không `substring(0, 100)` vì có thể cắt đôi cặp surrogate).
  - `phone`: request không có trường này hoặc `null` ⇒ không SĐT. FE không bao giờ gửi chuỗi rỗng (6.8); BE giữ đúng `@Pattern(regexp = "^0\\d{9}$")` như `RegisterAccountRequest` (null hợp lệ, `""` → 400 `VALIDATION_FAILED`), không thêm bước chuẩn hóa.
  - Không gửi email OTP, không gửi email nào khác.
  - Audit `LOGIN_SUCCEEDED` thêm `"method": "GOOGLE"` vào `afterData` (và `"accountCreated": true` khi tạo mới) — cần thêm tham số cho `succeed`, giữ nguyên hành vi đăng nhập mật khẩu.
- **Controller**: thêm handler vào `AuthController` (`POST /api/auth/google`), lấy IP / user agent đúng cách handler login đang lấy; `@Operation` chép từ yaml sinh ra; `@ApiErrorDoc` cho 400/401/409/429/503.

### 6.4 Kiểm ID token

- Thêm dependency `org.springframework.security:spring-security-oauth2-jose` (Spring Boot quản lý version; kéo theo `nimbus-jose-jwt`). **Không** thêm `spring-boot-starter-oauth2-resource-server`: auto-config của nó có thể giành xử lý Bearer với `JwtAuthenticationFilter`.
- `GoogleIdentity` trả thêm `boolean emailAuthoritative` = email (đã chuẩn hóa) kết thúc bằng `@gmail.com` **hoặc** token có claim `hd` không trống.
- Package `com.petcare.module.identity.google`: `GoogleIdentityVerifier` (interface), `GoogleIdentity` (record), `NimbusGoogleIdentityVerifier` (`@Component`, bản thật), `GoogleProperties` (`@ConfigurationProperties("app.google")`, record `clientId`). Facade `GoogleLoginService` nằm ở `com.petcare.module.identity.service`.
- `NimbusGoogleIdentityVerifier` tự dựng decoder trong constructor, **không** khai báo `@Bean JwtDecoder` (tránh bean `JwtDecoder` bị nơi khác tiêm nhầm hoặc kích hoạt auto-config có điều kiện): `NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs")` với:
  - `.restOperations(new RestTemplate(factory))`, `factory` = `SimpleClientHttpRequestFactory` có connect timeout 5 s, read timeout 5 s. **Bắt buộc**: đã kiểm `spring-security-oauth2-jose` 6.5.11 (`javap`): mặc định là `new RestTemplate()` **không có timeout**.
  - **Không** truyền `.cache(...)`: cùng bản 6.5.11 bật cache JWKS trong bộ nhớ của Nimbus (`JWKSourceBuilder.cache(cache instanceof NoOpCache)` = true khi không truyền Spring `Cache`).
  - Sau `build()`: `decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(...))` với các validator dưới đây — không có bước này thì decoder chỉ kiểm chữ ký + thời hạn, token của app khác cũng qua.
  - Validator gộp: `JwtTimestampValidator` (lệch giờ 60 s, `setClock(clock)` dùng `Clock` của dự án), `iss` ∈ {`accounts.google.com`, `https://accounts.google.com`} (validator mặc định chỉ nhận một giá trị nên tự viết `JwtClaimValidator`), `aud` chứa `GOOGLE_CLIENT_ID`, `email_verified` là `true` (chấp nhận cả boolean và chuỗi `"true"`), `exp` không null (`JwtTimestampValidator` bỏ qua kiểm thời hạn khi thiếu `exp`, nên cần `JwtClaimValidator` riêng), có `sub` và `email`.
  - Phân loại lỗi: `BadJwtException` → 401 (#5); `JwtException` khác (không lấy được JWKS) → 503 (#4).
- `GOOGLE_CLIENT_ID` trống: BE vẫn khởi động (giống `GEMINI_API_KEY`); `verify` ném ngay lỗi 503.
- **503 là status mới** của dự án: thêm hằng dùng chung `ErrorCode.SERVICE_UNAVAILABLE` (status 503; danh sách `errorCode` của OpenAPI sinh từ enum nên cũng thêm vào `docs/api/generator/lib.py` và union `ErrorCode` của `FE/src/shared/api/api-error.ts`) và `GoogleSignInUnavailableException` (identity) mang nó — `GlobalExceptionHandler.handlePlatform` (`:50-54`) đã tự lấy status từ `errorCode().status()`, không thêm handler.
- Test: IT dùng `@MockitoBean GoogleIdentityVerifier` (ít mã hơn một class giả riêng); unit test bản thật bằng JWKS tự sinh (khóa RSA tạo trong test, decoder trỏ vào JWKS tĩnh) — không bao giờ gọi Google.
- Không dùng `nonce`: token đến từ popup GIS qua HTTPS; ai cầm được token thì vốn đã đăng nhập được tới khi token hết hạn. Ghi là đánh đổi đã chấp nhận trong ADR.

### 6.5 Schema — V63

```sql
ALTER TABLE accounts ADD COLUMN google_sub VARCHAR(255);
ALTER TABLE accounts ADD CONSTRAINT uq_accounts_google_sub UNIQUE (google_sub);
-- chỉ tài khoản khách gắn Google (BR-TK-17)
ALTER TABLE accounts ADD CONSTRAINT ck_accounts_google_customer_only CHECK (google_sub IS NULL OR role = 'CUSTOMER');
```

Entity `Account`: trường `googleSub` + method `bindGoogle(String sub)` (chỉ gán khi đang NULL; khác thì `IllegalStateException` — service đã kiểm trước). Không có `unbindGoogle()` (gỡ liên kết nằm ngoài phạm vi; `changeEmail` và `resetPassword` tự gỡ, xem dưới). ERD (`docs/05-erd.md`) thêm cột. `SchemaMigrationIT` nếu có kiểm cột/ràng buộc thì cập nhật.

**Sửa email hộ khách (UC22, BR-TK-16) gỡ `google_sub`** (quyết định của Claude): gỡ ngay trong `Account.changeEmail` (gọi từ `CustomerEmailChangeService:141` và `StaffEmailChangeService:163`; nhân viên không bao giờ có `google_sub` nên vô hại), cùng transaction; `CustomerEmailChangeService` ghi thêm `googleUnlinked: true` vào audit sẵn có khi trước đó có gắn. Lý do: đây là đường khôi phục khi khách mất quyền vào email cũ, nên phải cắt mọi cách đăng nhập gắn với danh tính cũ; khách đăng nhập Google bằng email mới sẽ gắn lại từ đầu.

**Đặt lại mật khẩu (UC04) cũng gỡ `google_sub`** (đổi quyết định so với bản spec đầu, chốt sau review toàn nhánh): `Account.resetPassword` đặt `googleSub = null` (nơi gọi duy nhất là `PasswordResetAttemptService`, cùng transaction; không thêm khóa audit). Bản đầu để UC04 **không** gỡ với lý do "đặt lại mật khẩu chứng minh sở hữu đúng email đang gắn". Lập luận đó chỉ đúng với email có thẩm quyền (Gmail / Workspace); với email không có thẩm quyền, kẻ từng gắn Google trước (khi email còn thuộc người khác hoặc đã đổi chủ) vẫn giữ được liên kết sau khi chủ thật đặt lại mật khẩu. Chi phí: người dùng hợp lệ chỉ phải bấm Google lại một lần (Gmail / Workspace tự gắn lại theo 6.3; email không có thẩm quyền dùng mật khẩu vừa đặt). Cần Mạnh (chủ module identity) biết vì chạm `PasswordResetAttemptService` → `Account.resetPassword`.

### 6.6 Cấu hình

- BE: `app.google.client-id: ${GOOGLE_CLIENT_ID:}` trong `application.yml` (record `@ConfigurationProperties` như `CorsProperties`); `GOOGLE_CLIENT_ID=` trong `.env.example` (có chú thích cách lấy); `GOOGLE_CLIENT_ID: ${GOOGLE_CLIENT_ID:-}` trong `docker-compose.yml` service backend. Client ID không phải bí mật nhưng vẫn để env, không hard-code.
- FE: `VITE_GOOGLE_CLIENT_ID` trong `FE/.env.example`; đưa vào bản build Docker của FE theo cách các biến `VITE_*` khác đang được đưa vào (builder kiểm Dockerfile/compose). Trống ⇒ FE **ẩn** nút Google và dòng "hoặc" (không hiện nút chết).

### 6.7 Public path, rate limit

- `SecurityConfig.PUBLIC_PATHS` thêm `/api/auth/google`.
- `RateLimitFilter`: matcher `LOGIN` đổi thành `post("/api/auth/login")` **hoặc** `post("/api/auth/google")` — dùng chung cửa sổ `login` (không thêm nhóm, không đổi `RateLimitProperties`).
- `OpenApiContractParityIT`: tăng pin số operation có tài liệu thêm 1 (đo số hiện tại trước; CLAUDE.md ghi lẫn 237 và 217).

### 6.8 FE

- **`useGoogleIdentity`** (hook mới, `shared/hooks/`): nạp `https://accounts.google.com/gsi/client` một lần cho cả app (promise cấp module, chịu được StrictMode render 2 lần), gọi `google.accounts.id.initialize({ client_id, callback })` **một lần**, callback đi qua ref để trang đang mở nhận `credential`. Khai báo kiểu tối thiểu cho `window.google` (không thêm package `@types`).
- **`GoogleButton`** (`AuthField.tsx`): bỏ nút tự vẽ, thay bằng `div` (ref) mà `renderButton` vẽ vào; **luôn** `containerRef.current.innerHTML = ''` ngay trước `renderButton` (StrictMode chạy effect 2 lần ⇒ không bị 2 nút); `theme: 'outline'`, `size: 'large'`, `shape: 'pill'`, `text: 'continue_with'` (login) / `'signup_with'` (register), `locale: 'vi'`, `width` theo bề rộng form (GIS giới hạn 400 px). Không emoji; icon nếu cần dùng lucide-react.
- **`authApi.google(body)`** + **`useSession` thêm `loginWithGoogle`** dùng chung đoạn lưu phiên với `login` (không chép).
- `FE/src/shared/api/mock/mock-api.ts:101` (regex `PUBLIC_PATH` riêng của mock) thêm `google` như axios.
- `FE/src/shared/api/axios.ts`, hai chỗ:
  - `:80` regex `PUBLIC_PATH` thành `/^\/api\/(auth\/(register|login|refresh|password|google)|public)(\/|$)/` — nếu không, 401 của endpoint này đi vào nhánh refresh-rồi-thử-lại.
  - `:108` điều kiện BR-TK-17 thêm `config && !PUBLIC_PATH.test(config.url ?? '')`: endpoint Google trả 400 `BR-TK-17` cho email nhân viên (người chưa đăng nhập), không được bật cờ bắt đổi mật khẩu. Path public hiện có không bao giờ trả BR-TK-17 (BE chỉ trả mã này từ `MustChangePasswordInterceptor` cho request đã đăng nhập) nên không đổi hành vi cũ. Thêm 1 ca Vitest cho điều kiện này.
- **`GoogleConsentDialog`** (dựng trên `components/ui/dialog.tsx`, không emoji, icon lucide-react): 2 checkbox + ô SĐT, nút "Tiếp tục"; gửi lại `credential` cũ.
  - SĐT: validate **y như** `RegisterPage` (dùng chung `PHONE_RE` / hàm kiểm của trang đó — tách ra nếu đang là biến cục bộ); payload `phone: input.replace(/[\s-]/g, '') || undefined` (không bao giờ gửi chuỗi rỗng).
  - Nút "Tiếp tục" chỉ bật khi tích đủ 2 ô (BE vẫn kiểm BR-TK-02).
  - Lỗi 401 khi gửi từ hộp thoại (ID token đã hết hạn, ~1 giờ): đóng hộp thoại, xóa `credential` khỏi state, toast "Phiên đăng nhập Google đã hết hạn. Vui lòng bấm đăng nhập lại". Lỗi khác: giữ hộp thoại, toast `plainMessage(err)`.
- Điều hướng sau thành công: **dùng lại** logic của `LoginPage.handleSubmit` (BR-TK-19 → `/account/link`, còn lại `from ?? homePathFor(role)`); tách thành hàm dùng chung nếu cần để `RegisterPage` dùng được.
- **Mock** (`shared/api/mock/`, `/auth/google`): giải mã payload JWT (không kiểm chữ ký — mock không có khóa), áp **đúng thứ tự lỗi 6.2** trên dữ liệu mock (email nhân viên → BR-TK-17, `sub` khác → 401, email không có thẩm quyền + có tài khoản → BR-TK-01, chưa có + chưa đồng ý → BR-TK-02, ...), trả `LoginResponse` như mock login. Không lỏng hơn BE. Không thêm thư viện (`jwt-decode`, ...); giải mã bằng:

  ```ts
  /** Payload của ID token Google; mock không kiểm chữ ký. */
  export function decodeGoogleCredential(token: string): Record<string, unknown> | null {
    try {
      const b64 = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
      return JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(b64), (c) => c.charCodeAt(0))));
    } catch {
      return null;
    }
  }
  ```

  (`TextDecoder` thay cho `escape()` đã bị khai tử; cùng cách `ai.mock.ts:458` đọc base64.) Payload `null`, hoặc `aud` khác `VITE_GOOGLE_CLIENT_ID`, hoặc `email_verified !== true`, hoặc `exp` đã qua ⇒ 401 như BE #5.
- `VITE_API_MOCK_ONLY` không cần dòng mới (BE thật có endpoint).

## 7. Tài liệu phải sửa

- `docs/02-business-rules.md`: BR-TK-01 (đăng nhập Google là một cách định danh bằng email đã xác minh), BR-TK-02 (hộp thoại xác nhận áp dụng cho đăng ký bằng Google), BR-TK-08 (xác thực email bằng Google thay cho OTP; tài khoản `PENDING` cùng email bị xóa và tạo lại), BR-TK-10 (ghi chú ngoại lệ ở 6.2), BR-TK-13 (đặt lại mật khẩu gỡ liên kết Google), BR-TK-17 (nhân viên không dùng Google).
- `docs/01-business-operations.md`: UC01, UC03 thêm luồng thay thế "bằng Google".
- `docs/03-state-machines.md` bảng Tài khoản: #1/#2 ghi thêm tác nhân "đăng nhập Google lần đầu (cùng giao dịch)".
- `docs/05-erd.md`: `accounts.google_sub`.
- `docs/api/generator/m_identity.py` → chạy `generate.py` + `check-contracts.mjs` (không sửa tay `identity-v1.*`).
- `docs/adr/0152-google-sign-in.md` (Proposed) + `docs/adr/INDEX.md` + dòng trong `docs/INDEX.md` §5.
- `docs/architecture/system-overview.md` §3.2 + §4b (V63); `docs/be-fe-integration.md` (endpoint #40 đã ghép); `docs/time.md` (task mới, số T kế tiếp — kiểm số đang dùng); `CLAUDE.md` các số hệ thống (V kế tiếp V64, ADR kế tiếp 0153, pin parity, số handler mapping).
- `docs/testcases/`: ca kiểm thử tay cho Google (Hiến tự tick trong ma trận).

## 8. Kiểm thử

- **Unit** (`*Test`, Mockito): mọi dòng của bảng 6.3 và thứ tự lỗi 6.2; `InOrder` khóa → guard → ghi; nhánh lỗi không ghi gì (trừ audit được phép); verifier bản thật với JWKS tự sinh: chữ ký sai, `iss` lạ, `aud` lạ, hết hạn (qua `Clock`), `email_verified` false/thiếu, mỗi `iss` hợp lệ; JWKS lỗi → 503.
- **IT** (`GoogleLoginIT`, Testcontainers, `@MockitoBean GoogleIdentityVerifier`, era tương lai kế tiếp theo `docs/architecture/testing-notes.md`): tạo mới + hồ sơ khách + phiên; đăng nhập lại cùng `sub`; gắn vào tài khoản mật khẩu có sẵn (mật khẩu cũ vẫn đăng nhập được); `PENDING` của người khác bị xóa và mật khẩu cũ **không** đăng nhập được; `sub` khác → 401; email không có thẩm quyền + tài khoản có sẵn (`ACTIVE` và `PENDING`) → BR-TK-01, không gắn, không xóa; email không có thẩm quyền + chưa có tài khoản → tạo mới; tìm theo `sub` sau khi lễ tân đổi email (UC22) → không còn gắn; tìm theo `sub` khi email Google đã đổi → vẫn vào đúng tài khoản; nhân viên → BR-TK-17; khóa → BR-TK-11; SĐT trùng hồ sơ tại quầy → `linkDecisionPending = true`; đăng nhập mật khẩu vào tài khoản Google-only → 401.
- **Đột biến** (CLAUDE.md yêu cầu với bảo đảm giao dịch/bảo mật), ghi vào ADR: bỏ nhánh xóa `PENDING` (kích hoạt tại chỗ), bỏ kiểm `aud`, bỏ kiểm `email_verified`, bỏ so `sub`, bỏ kiểm thẩm quyền email (gmail / `hd`), bỏ tìm theo `sub` trước, bỏ gỡ `google_sub` trong `changeEmail`, chuyển verify vào trong transaction, bỏ validator `exp` không null, bỏ `googleSub = null` trong `Account.resetPassword` — mỗi đột biến phải làm đỏ ít nhất một test.
- **FE Vitest**: stub `window.google` (gọi callback với credential giả): thành công → điều hướng; BR-TK-02 → hộp thoại → gửi lại kèm consent; `VITE_GOOGLE_CLIENT_ID` trống → không có nút; StrictMode không nạp script hai lần. Chạy `npx vitest run <file> --maxWorkers=2`, bộ đầy đủ vài lần ở bước QA.
- **Kiểm tay trên BE thật** với client ID thật: đăng nhập tài khoản mới, đăng nhập lại, tài khoản có sẵn, `PENDING` có sẵn.
- Unit + IT nhóm identity + `OpenApiContractParityIT` xanh trước khi bàn giao (Docker bật). Không chạy `mvn` khi BE demo đang chạy trên cùng `BE/target`.

## 9. Việc Hiến làm ngoài code (Google Cloud Console)

1. Tạo project → APIs & Services → OAuth consent screen: External, tên app, email hỗ trợ, scope `openid`, `email`, `profile`; thêm Test users (hoặc Publish).
2. Credentials → OAuth client ID → Web application; Authorized JavaScript origins: `http://localhost`, `http://localhost:5173`, `http://localhost:3000`. Hướng dẫn của Google yêu cầu thêm **cả** `http://localhost` không cổng khi thử trên localhost. Mở app bằng `127.0.0.1` sẽ **không** chạy; luôn dùng `localhost`. Chạy http thì đặt Referrer-Policy `no-referrer-when-downgrade` (thẻ meta trong `FE/index.html`, plan Task 6). Không cần redirect URI, không dùng client secret.
3. Đặt `GOOGLE_CLIENT_ID` (BE, `.env` gốc) và `VITE_GOOGLE_CLIENT_ID` (`FE/.env`) cùng giá trị.

## 10. Phối hợp nhóm

- Báo Mạnh (BE-1, chủ identity) trước khi gộp: endpoint mới, V63, ADR-0152, thay đổi `LoginAttemptService.succeed` và `RateLimitFilter`, `Account.resetPassword` (UC04 gỡ `google_sub`) và `PasswordResetAttemptService`.
- Lấy V63 / ADR-0152 xong thì ghi ngay vào CLAUDE.md để người khác không lấy trùng.
- Kết thúc bằng script commit cho Hiến chạy (Claude không tự `git add`/`commit`; không để file ở trạng thái staged vì index dùng chung giữa các phiên).

## 11. Quyết định kỹ thuật đã chốt (không còn mục để builder tự quyết)

- Transaction: `LoginAttemptService.loginWithGoogle(...)` (6.3). Facade: `identity.service.GoogleLoginService`.
- Package `identity.google`: `GoogleIdentityVerifier`, `GoogleIdentity`, `NimbusGoogleIdentityVerifier`, `GoogleProperties` (6.4).
- JWKS: timeout 5 s / 5 s qua `SimpleClientHttpRequestFactory`; cache = cache mặc định của Nimbus (đã kiểm trên jar 6.5.11); không `@Bean JwtDecoder`.
- 401 #7: constructor mới `InvalidCredentialsException(String message)`, không tạo class mới.
- `PENDING`: `entityManager.detach(pending)` ngay sau `deletePendingById`.
- Hộp thoại: `components/ui/dialog.tsx`, 2 checkbox + SĐT tùy chọn, xử lý 401 như 6.8.
- FE axios: `PUBLIC_PATH` thêm `google`; BR-TK-17 chỉ xét path không public.

Đã cân nhắc và **không** theo (review 24/11): khai báo `@Bean JwtDecoder` không có validator (thiếu `aud` / `iss` / `email_verified` ⇒ token của app khác cũng qua); tin timeout mặc định 5 s (sai với 6.5.11); chuẩn hóa `phone` rỗng ở service (vô tác dụng: `@Pattern` chặn `""` trước khi vào service).

## 12. Đánh đổi đã chấp nhận

- Nút Google theo mẫu của Google, không còn y hệt thiết kế cũ.
- Mọi tài khoản tạo qua Google dùng chung một hash BCrypt không dùng được (mỗi lần khởi động BE một giá trị mới; chuỗi gốc không lưu).
- Không `nonce`; token phát lại được tới khi hết hạn (~1 giờ) bởi chính người đang cầm token.
- 400 `BR-TK-02` / `BR-TK-17` cho chủ email biết trạng thái tài khoản của email đó (6.2).
- Tài khoản Google-only không tự đổi mật khẩu được (UC05 cần mật khẩu hiện tại); dùng "Quên mật khẩu", việc này gỡ liên kết Google (6.5), nên khách bấm Google lại một lần.
- Hai request tạo cùng lúc cùng email: request thua nhận 409, bấm lại là đăng nhập được.
