# Đăng nhập / đăng ký bằng Google — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Khách bấm nút Google ở trang đăng nhập / đăng ký, chọn tài khoản Google và vào hệ thống. Lần đầu thì tạo tài khoản qua hộp thoại xác nhận 18+ / điều khoản. Email Gmail / Workspace trùng tài khoản khách có sẵn thì gắn vào tài khoản đó.

**Architecture:** FE dùng Google Identity Services (nút do Google vẽ) để lấy ID token, rồi gọi `POST /api/auth/google` (identity-v1 #40). BE kiểm token **ngoài** transaction bằng `NimbusJwtDecoder` qua JWKS của Google (facade `GoogleLoginService`). Sau đó `LoginAttemptService.loginWithGoogle` khóa dòng `accounts` theo `google_sub` rồi theo email, xét guard, tạo hoặc gắn tài khoản, và mở phiên bằng đúng `succeed(...)` của đăng nhập mật khẩu. Response là `LoginResponse` y hệt `/auth/login`.

**Tech Stack:** Java 21, Spring Boot 3.5.15, Spring Security 6.5.11 + `spring-security-oauth2-jose` (Nimbus), PostgreSQL 17 + Flyway, JUnit 5 + Mockito + Testcontainers; React 18 + Vite + TS, Vitest, contract mock `shared/api/mock`.

**Spec:** `docs/superpowers/specs/2026-11-24-google-login-design.md` (đã duyệt 24/11). Mọi "§x.y" dưới đây là mục của spec. Bảng quyết định §6.3 và thứ tự lỗi §6.2 là nguồn chuẩn: plan không chép lại, task trỏ tới.

## Global Constraints

- Số dùng: **Flyway V63**, **ADR-0152**, **identity-v1 #40**, era IT **2093**. V62 / ADR-0151 đã thuộc gallery ảnh sản phẩm. Cả ba số đã được ghi giữ chỗ (24/11) ở `CLAUDE.md` (dòng Flyway, ADR, era) và `docs/architecture/testing-notes.md` L5.
- Ngay trước khi tạo file V63 / ADR-0152, kiểm cả code đã commit lẫn **cây làm việc**:
  - `git fetch origin && git ls-tree --name-only origin/dev BE/src/main/resources/db/migration/ docs/adr/ | grep -E 'V63__|/0152-'`
  - `ls BE/src/main/resources/db/migration | grep '^V6'`
  - `ls docs/adr | grep '^015'`

  Gallery đã lấy V62 khi chưa commit, nên chỉ kiểm `origin` là không đủ. Nếu số bị lấy thì dời số và sửa spec, plan cùng CLAUDE.md.
- Chỉ CUSTOMER dùng Google; email "có thẩm quyền" = kết thúc bằng `@gmail.com` **hoặc** token có claim `hd` không trống (§5.5).
- Message cố định:
  - 401 Google: `Đăng nhập Google không thành công. Vui lòng thử lại`
  - BR-TK-17: `Tài khoản nhân viên đăng nhập bằng email và mật khẩu`
  - BR-TK-01: `Email này đã có tài khoản. Vui lòng đăng nhập bằng email và mật khẩu`
  - BR-TK-02: dùng lại đúng chuỗi của `RegistrationService`: `Bạn cần xác nhận đủ 18 tuổi và đồng ý điều khoản sử dụng`
  - 503: `Đăng nhập Google tạm thời không khả dụng. Vui lòng đăng nhập bằng email và mật khẩu`
  - Toast token hết hạn: `Phiên đăng nhập Google đã hết hạn. Vui lòng bấm đăng nhập lại`
- JWKS: `https://www.googleapis.com/oauth2/v3/certs`. Timeout connect 5 s và read 5 s. Lệch giờ 60 s. `iss` ∈ {`accounts.google.com`, `https://accounts.google.com`}.
- Không gọi mạng trong transaction. Không BCrypt trong transaction: hash không dùng được tính **một lần** trong constructor của facade.
- Không `@Bean JwtDecoder`, không `spring-boot-starter-oauth2-resource-server`, không thêm thư viện FE (`jwt-decode`, `@react-oauth/google`, `@types/google.*`).
- Giao diện: không emoji; icon dùng lucide-react; toast dùng `sonner`; lỗi hiển thị bằng `plainMessage(toApiError(e))`.
- Không chạy `mvn` khi BE demo đang dùng `BE/target`: chạy trong bản sao tách biệt. Docker Desktop phải bật cho `*IT`.
- **Không `git add` / `git commit`**: index git dùng chung giữa các phiên. Bước "Checkpoint" của mỗi task chỉ ghi file đã đổi vào danh sách của Task 7. Hiến chạy script commit ở cuối: **một** commit, không dòng `Co-Authored-By`.
- Client ID thật chỉ nằm trong `.env` gốc và `FE/.env` (gitignored). Client secret không dùng ở bất kỳ đâu.

## Review Focus

1. **Email Google viết hoa hoặc có khoảng trắng**, ví dụ `Lan@Gmail.com ` so với tài khoản `lan@gmail.com`: phải khớp. Test ở Task 2 (`emailIsNormalized`).
2. **Callback GIS gọi hai lần, hoặc khách bấm liên tục** khi request trước chưa xong: chỉ đúng một `POST /api/auth/google` được gửi. Test ở Task 6 (`ignoresSecondCredentialWhileBusy`).
3. **Khách đóng hộp thoại xác nhận** rồi bấm Google lại: hộp thoại mở lại với credential mới, không gửi credential cũ. Test ở Task 6 (`closingDialogDropsCredential`).
4. **Khách mới có SĐT trùng hồ sơ tại quầy (BR-TK-19)**: sau Google phải về `/account/link`, không về `/`. Test ở Task 4 (IT `phoneMatchingCounterProfileSetsLinkDecision`) và Task 6 (`linkDecisionGoesToAccountLink`).
5. **Script GIS không tải được** (offline, bị chặn): trang vẫn đăng nhập mật khẩu được, không crash, không hiện nút Google. Test ở Task 6 (`scriptLoadFailureHidesButton`).

---

### Task 1: Schema V63 + `Account.googleSub`

**Files:**
- Create: `BE/src/main/resources/db/migration/V63__accounts_google_sub.sql`
- Modify: `BE/src/main/java/com/petcare/module/identity/entity/Account.java` (field gần `pendingExpiresAt` L93; `changeEmail` L321-329)
- Modify: `BE/src/main/java/com/petcare/module/identity/repository/AccountRepository.java` (cạnh `findByEmailForUpdate` L33-35)
- Modify: `BE/src/main/java/com/petcare/module/identity/service/CustomerEmailChangeService.java` (quanh L141, audit của thao tác)
- Test: `BE/src/test/java/com/petcare/module/identity/entity/AccountTest.java`, `.../service/CustomerEmailChangeServiceTest.java`, `BE/src/test/java/com/petcare/SchemaMigrationIT.java`

**Interfaces:**
- Produces:
  - `Account.getGoogleSub(): String`
  - `Account.bindGoogle(String sub): void`
  - `Account.changeEmail(String)`, nay đặt `googleSub = null`
  - `AccountRepository.findByGoogleSubForUpdate(String sub): Optional<Account>`

- [ ] **Step 1: Viết test hỏng**
  - `AccountTest`:
    - `bindGoogleSetsSubOnce`: khách ACTIVE, `bindGoogle("g-1")` hai lần ⇒ `getGoogleSub()` = `"g-1"`, lần 2 không ném.
    - `bindGoogleRejectsDifferentSub`: đã gắn `"g-1"`, gọi `bindGoogle("g-2")` ⇒ `IllegalStateException`.
    - `bindGoogleRejectsStaff`: `Account.createStaff(...)` rồi `bindGoogle("g-1")` ⇒ `IllegalStateException`.
    - `bindGoogleRejectsBlank`: `bindGoogle(" ")` ⇒ `IllegalArgumentException`.
    - `changeEmailClearsGoogleSub`: ACTIVE đã gắn, `changeEmail("moi@petcare.test")` ⇒ `getGoogleSub()` null.
  - `CustomerEmailChangeServiceTest`:
    - `emailChangeOfGoogleBoundAccountAuditsUnlink`: tài khoản có `googleSub` ⇒ `after` của audit `CUSTOMER_EMAIL_CHANGED` có `googleUnlinked` = `true`.
    - `emailChangeOfUnboundAccountHasNoUnlinkKey`: không có khóa `googleUnlinked`.
  - `SchemaMigrationIT`:
    - `accountsGoogleSubIsUniqueAndCustomerOnly`: `column("accounts.google_sub").dataType()` = `"character varying"`.
    - Cùng test đó: INSERT nhân viên có `google_sub` ⇒ SQLState `23514`.
    - Cùng test đó: hai khách cùng `google_sub` ⇒ `23505`.

- [ ] **Step 2: Chạy, xác nhận đỏ**
  - Run: `mvn test -Dtest=AccountTest,CustomerEmailChangeServiceTest`
  - Expected: FAIL vì `bindGoogle` không tồn tại (lỗi biên dịch).

- [ ] **Step 3: Cài đặt**
  - Migration: đúng 3 câu SQL của §6.5, kèm comment đầu file `-- ADR-0152: đăng nhập Google (identity-v1 #40). Chỉ khách gắn Google (BR-TK-17).`
  - Entity: `@Column(name = "google_sub") private String googleSub;`.
  - `bindGoogle` kiểm theo thứ tự: blank ⇒ IAE; role ≠ CUSTOMER ⇒ ISE; đã gắn sub khác ⇒ ISE; còn lại thì gán.
  - `changeEmail` thêm `this.googleSub = null;` sau khi gán email.
  - Repository:
    - `@Lock(LockModeType.PESSIMISTIC_WRITE)`
    - `@Query("SELECT a FROM Account a WHERE a.googleSub = :sub")`
    - Javadoc ghi: "khóa trước `findByEmailForUpdate` (ADR-0152); mỗi request khóa một dòng".
  - `CustomerEmailChangeService`: đọc `account.getGoogleSub() != null` **trước** `changeEmail`. Nếu true thì thêm `googleUnlinked: true` vào map `after` của audit sẵn có.

- [ ] **Step 4: Chạy, xác nhận xanh**
  - Run: `mvn test -Dtest=AccountTest,CustomerEmailChangeServiceTest`
  - Run: `mvn verify -Dit.test=SchemaMigrationIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
  - Expected: PASS, kể cả các luật chung của SchemaMigrationIT (CHECK chỉ ASCII).

- [ ] **Step 5: Checkpoint**: ghi 7 file trên vào danh sách của Task 7.

---

### Task 2: Kiểm ID token (`identity.google`) + 503 dùng chung

**Files:**
- Modify: `BE/pom.xml`. Thêm block mới sau block `<!-- JWT -->` (L94-111):

  ```xml
  <!-- Đăng nhập Google: kiểm ID token qua JWKS (docs/adr/0152). Không dùng resource-server starter. -->
  <dependency>
      <groupId>org.springframework.security</groupId>
      <artifactId>spring-security-oauth2-jose</artifactId>
  </dependency>
  ```
- Modify: `BE/src/main/java/com/petcare/platform/exception/ErrorCode.java`. Thêm `SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE)` sau `TOO_MANY_REQUESTS`.
- Modify: `docs/api/generator/lib.py:395`. Thêm `"SERVICE_UNAVAILABLE"` vào enum `errorCode` (sau `"TOO_MANY_REQUESTS"`).
- Modify: `BE/src/main/java/com/petcare/module/identity/exception/InvalidCredentialsException.java`. Thêm:
  - `public static final String GOOGLE_MESSAGE = "Đăng nhập Google không thành công. Vui lòng thử lại";`
  - `public InvalidCredentialsException(String message)`
- Create (`identity/exception/`): `GoogleSignInUnavailableException.java`. Extends `PlatformException(ErrorCode.SERVICE_UNAVAILABLE, <message 503>)`.
- Create (`BE/src/main/java/com/petcare/module/identity/google/`):
  - `GoogleIdentity.java`
  - `GoogleProperties.java`
  - `GoogleIdentityVerifier.java`
  - `NimbusGoogleIdentityVerifier.java`
- Modify config:
  - `BE/src/main/resources/application.yml`: sau block `ai:` (L108-119) thêm `google:` / `client-id: ${GOOGLE_CLIENT_ID:}`, kèm comment `# Đăng nhập Google (docs/adr/0152): OAuth client ID loại Web. Trống thì BE vẫn chạy, /api/auth/google trả 503.`
  - `.env.example`: block mới sau L136, cùng giọng block AI. Ghi `GOOGLE_CLIENT_ID=` để trống, kèm chú thích lấy ở Google Cloud Console → Credentials.
  - `docker-compose.yml`: `GOOGLE_CLIENT_ID: ${GOOGLE_CLIENT_ID:-}` sau L139.
- Test: `BE/src/test/java/com/petcare/module/identity/google/NimbusGoogleIdentityVerifierTest.java`

**Interfaces:**
- Produces:
  - `record GoogleIdentity(String sub, String email, String name, boolean emailAuthoritative)`:
    - `email` đã `strip().toLowerCase(Locale.ROOT)`.
    - `name` lấy claim `name`; trống thì `given_name + " " + family_name` đã strip; trống nữa thì `null`.
  - `@ConfigurationProperties("app.google") record GoogleProperties(String clientId)`: compact ctor đổi null thành `""`.
  - `interface GoogleIdentityVerifier { GoogleIdentity verify(String credential); }`. Ném `InvalidCredentialsException(GOOGLE_MESSAGE)` (401) hoặc `GoogleSignInUnavailableException` (503).
  - `@Component @EnableConfigurationProperties(GoogleProperties.class) class NimbusGoogleIdentityVerifier implements GoogleIdentityVerifier`:
    - public ctor `(GoogleProperties properties, Clock clock)`
    - package-private ctor `(String clientId, Clock clock, NimbusJwtDecoder decoder)`
    - package-private `static OAuth2TokenValidator<Jwt> validator(String clientId, Clock clock)`

- [ ] **Step 1: Viết test hỏng.** `NimbusGoogleIdentityVerifierTest` ký token bằng khóa RSA sinh trong test (`new RSAKeyGenerator(2048).generate()`, `SignedJWT` + `RSASSASigner`). Decoder là `NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build()`, đưa qua ctor package-private với `Clock.fixed(NOW, UTC)` và `CLIENT = "test-client.apps.googleusercontent.com"`. Claim mặc định:
  - `iss` = `https://accounts.google.com`
  - `aud` = CLIENT
  - `sub` = `"1001"`
  - `email` = `"lan@gmail.com"`
  - `email_verified` = `true`
  - `name` = `"Nguyễn Lan"`
  - `iat` = NOW
  - `exp` = NOW + 1h

  Các ca:
  - `validTokenReturnsIdentity` ⇒ `new GoogleIdentity("1001", "lan@gmail.com", "Nguyễn Lan", true)`
  - `emailIsNormalized`: email `" Lan@Gmail.com "` ⇒ `"lan@gmail.com"`, `emailAuthoritative` true
  - `acceptsBareIssuer`: `iss` = `accounts.google.com` ⇒ OK
  - `hdMakesOtherDomainAuthoritative`: email `a@corp.vn` + `hd` `corp.vn` ⇒ true; cùng email không `hd` ⇒ false
  - `emailVerifiedStringTrueAccepted`: `"true"` ⇒ OK
  - `nameFallsBackToGivenAndFamily`: không `name`, có `given_name` "Lan" + `family_name` "Nguyễn" ⇒ `"Lan Nguyễn"`; không có cả ba ⇒ `null`
  - `withinClockSkewAccepted`: `exp` = NOW − 30 s ⇒ OK
  - `rejectsAs401` (parameterized, mỗi ca ⇒ `InvalidCredentialsException`, `getMessage()` = `GOOGLE_MESSAGE`):
    - `aud` lạ
    - `iss` = `https://evil.example`
    - `exp` = NOW − 61 s
    - `email_verified` false
    - thiếu `email_verified`
    - thiếu `email`
    - thiếu `sub`
    - ký bằng khóa khác
    - chuỗi `"abc"`
  - `blankClientIdIs503`: ctor public với `new GoogleProperties("")` **không ném**; `verify(anyToken)` ⇒ `GoogleSignInUnavailableException`, `errorCode()` = `SERVICE_UNAVAILABLE`
  - `unreachableJwksIs503`: decoder `NimbusJwtDecoder.withJwkSetUri("http://127.0.0.1:1/certs").build()`, token ký hợp lệ ⇒ `GoogleSignInUnavailableException`

- [ ] **Step 2: Chạy, xác nhận đỏ**
  - Run: `mvn test -Dtest=NimbusGoogleIdentityVerifierTest`
  - Expected: FAIL (lỗi biên dịch: chưa có class).

- [ ] **Step 3: Cài đặt** theo §6.4:
  - Ctor public dựng decoder: `withJwkSetUri(JWKS_URI).restOperations(new RestTemplate(factory))`, với `SimpleClientHttpRequestFactory` đặt connect 5 s và read 5 s. **Không** `.cache(...)`.
  - Ctor package-private gọi `decoder.setJwtValidator(validator(clientId, clock))`.
  - `validator` gộp bằng `DelegatingOAuth2TokenValidator`:
    - `JwtTimestampValidator(Duration.ofSeconds(60))` + `setClock(clock)`
    - `JwtClaimValidator<Object>("iss", v -> ISSUERS.contains(String.valueOf(v)))`
    - `JwtClaimValidator<List<String>>("aud", a -> a != null && a.contains(clientId))`
    - `JwtClaimValidator<Object>("email_verified", v -> Boolean.TRUE.equals(v) || "true".equals(v))`
    - `sub` và `email` không blank (predicate phải chịu được `null`)
  - `verify`:
    - clientId blank ⇒ 503
    - `decoder.decode`: `BadJwtException` ⇒ 401; `JwtException` khác ⇒ log WARN `GOOGLE_JWKS_UNAVAILABLE` (không log token) rồi 503
  - `emailAuthoritative` = `email.endsWith("@gmail.com") || hd != null && !hd.isBlank()`.

- [ ] **Step 4: Chạy, xác nhận xanh**
  - Run: `mvn test -Dtest=NimbusGoogleIdentityVerifierTest`, rồi `mvn clean compile -DskipTests`
  - Trước khi sinh lại contract, chạy `git status --porcelain docs/api`. Nếu có file trong `docs/api` mà phiên khác đang sửa dở (ví dụ gallery sửa `m_catalog.py` / `catalog-v1.*`), **dừng lại**: chờ Hiến commit phần đó (`final2/gallery-commit.sh`) rồi mới sinh lại. Lý do: một file chứa thay đổi của hai phiên thì không tách commit được.
  - Run: `python docs/api/generator/generate.py && node docs/api/check-contracts.mjs`
  - Expected: PASS. Mọi `docs/api/openapi/*.yaml` chỉ đổi đúng một dòng enum `errorCode`.
  - Nếu `unreachableJwksIs503` trả 401 thay vì 503 thì Spring 6.5.11 xếp lỗi JWKS vào `BadJwtException`. Khi đó **dừng lại và báo**, không đổi kỳ vọng của test.

- [ ] **Step 5: Checkpoint**: ghi file vào danh sách Task 7, gồm mọi `docs/api/openapi/*.yaml` và `docs/api/*-v1.md` bị sinh lại.

---

### Task 3: Luồng nghiệp vụ `loginWithGoogle` + facade

**Files:**
- Create: `BE/src/main/java/com/petcare/module/identity/dto/GoogleLoginRequest.java`
- Create: `BE/src/main/java/com/petcare/module/identity/service/GoogleLoginService.java`
- Modify: `BE/src/main/java/com/petcare/module/identity/service/LoginAttemptService.java`:
  - ctor L84-86: **thêm vào cuối** `CustomerApi customerProfiles, OtpTokenRepository otpTokens, AccountTransitionHandler transitions, EntityManager entityManager`
  - `succeed` L199-220: thêm tham số `Map<String, Object> extraAfter`
- Modify: `BE/src/main/java/com/petcare/module/identity/service/IdentityAuditActions.java`. Thêm:
  - `REASON_GOOGLE_STAFF = "GOOGLE_STAFF"`
  - `REASON_GOOGLE_SUB_MISMATCH = "GOOGLE_SUB_MISMATCH"`
  - `REASON_GOOGLE_EMAIL_NOT_AUTHORITATIVE = "GOOGLE_EMAIL_NOT_AUTHORITATIVE"`
  - `METHOD_GOOGLE = "GOOGLE"`

  Mỗi hằng có một dòng javadoc theo mẫu sẵn có.
- Modify: `BE/src/main/java/com/petcare/module/identity/service/RegistrationService.java`. Tách chuỗi BR-TK-02 thành `static final String MSG_CONSENT_REQUIRED` (package-private) và dùng lại nó.
- Test: `BE/src/test/java/com/petcare/module/identity/service/LoginAttemptServiceTest.java` (dòng `new LoginAttemptService(` L72 thêm 4 mock), `.../service/GoogleLoginServiceTest.java`

**Interfaces:**
- Consumes: `GoogleIdentity`, `GoogleIdentityVerifier` (Task 2); `Account.bindGoogle`, `findByGoogleSubForUpdate` (Task 1).
- Produces:
  - `record GoogleLoginRequest(String credential, Boolean isAdult, Boolean termsAccepted, String phone)`:
    - `credential`: `@NotBlank`, `@Size(max = 4096)`
    - `phone`: `@Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải có dạng 0xxxxxxxxx")`
    - Mọi trường có `@Schema(description, example)`
    - `toString` che `credential=***`
  - `LoginAttemptService.loginWithGoogle(GoogleIdentity identity, GoogleLoginRequest request, String unusableHash, String ipAddress, String userAgent): LoginResponse`, khai báo `@Transactional(noRollbackFor = InvalidCredentialsException.class)`.
  - `GoogleLoginService.login(GoogleLoginRequest request, String ipAddress, String userAgent): LoginResponse`. Ctor `(GoogleIdentityVerifier verifier, LoginAttemptService attempts, PasswordEncoder passwordEncoder, AuditRecorder audit)`.

- [ ] **Step 1: Viết test hỏng.**

  **`LoginAttemptServiceTest`**: thêm mock `CustomerApi customerProfiles`, `OtpTokenRepository otpTokens`, `EntityManager entityManager`; dùng `AccountTransitionHandler` thật; hằng `UNUSABLE = "$2a$04$unusable..."`. Mỗi ca dưới đây đặt tên `google...`:
  - `googleNewCustomerCreatesActiveAccountProfileAndSession`:
    - Đầu vào: cả hai lần tìm đều rỗng; consent true / true; phone `"0901234567"`.
    - Tài khoản lưu (bắt qua `ArgumentCaptor`): `email` `"lan@gmail.com"`, `status` ACTIVE, `googleSub` `"g-1"`, `passwordHash` = UNUSABLE.
    - Gọi `customerProfiles.createOnlineProfile(id, "Nguyễn Lan", "0901234567")`, rồi `flagLinkDecisionIfPhoneMatches(id)`.
    - Audit `LOGIN_SUCCEEDED` có `after` chứa `method=GOOGLE`, `accountCreated=true`.
    - `InOrder`: `findByGoogleSubForUpdate` → `findByEmailForUpdate` → `save` → `createOnlineProfile` → `sessions.open`.
  - `googleNewCustomerWithoutPhoneSkipsLinkFlag`: `flagLinkDecisionIfPhoneMatches` never.
  - `googleNewCustomerWithoutConsentThrowsBrTk02`: chạy 3 biến thể (`isAdult` null; `termsAccepted` false; cả hai null). Mỗi biến thể: `BusinessRuleViolationException` có `ruleId` `"BR-TK-02"`; `accounts.save` never; `verifyNoInteractions(sessions, customerProfiles, otpTokens)`.
  - `googleBoundSubLogsInWithoutEmailLookup`: `findByEmailForUpdate` never; `save` never; `sessions.open` once.
  - `googleLinksExistingActiveGmailCustomer`: tài khoản ACTIVE chưa gắn ⇒ `getGoogleSub()` = `"g-1"`; `createOnlineProfile` never.
  - `googleNonAuthoritativeExistingAccountRejected`: chạy với ACTIVE và với PENDING. Mỗi lần: `LoginRejectedException` `"BR-TK-01"`; audit reason `GOOGLE_EMAIL_NOT_AUTHORITATIVE`; `googleSub` vẫn null; `deletePendingById` never.
  - `googleNonAuthoritativeNewEmailCreatesAccount`: email `a@yahoo.test`, authoritative false, không có tài khoản ⇒ tạo mới.
  - `googleSubMismatchRecordsAuditAndThrows401`: `googleSub` = `"other"` ⇒ `InvalidCredentialsException` có message = `GOOGLE_MESSAGE`; `audit.record` với reason `GOOGLE_SUB_MISMATCH`; `sessions` không bị gọi.
  - `googleStaffEmailRejectedBrTk17`: role VET ⇒ `LoginRejectedException` `"BR-TK-17"`, reason `GOOGLE_STAFF`.
  - `googleTemporarilyLockedCustomerRejectedBrTk09`: `lockedUntil` = NOW + 5 phút ⇒ `"BR-TK-09"`; message = `MSG_TEMPORARILY_LOCKED.formatted(formatUnlockTime(...))`.
  - `googleLockedCustomerRejectedBrTk11`.
  - `googlePendingAuthoritativeIsDeletedThenRecreated`:
    - `InOrder`: `otpTokens.deleteByAccountId(7L)` → `customerProfiles.deleteOnlineProfileOfUnverifiedAccount(7L)` → `accounts.deletePendingById(7L)` → `entityManager.detach(pending)` → `accounts.save(other than pending)`.
    - Tài khoản lưu có `passwordHash` = UNUSABLE.
  - `googlePendingWithoutConsentDeletesNothing`.
  - `googlePendingTemporarilyLockedIsStillReplaced`: không ném BR-TK-09.
  - `googlePendingDeleteMismatchThrows`: `deletePendingById` trả 0 ⇒ `IllegalStateException`.
  - `googleFullNameFallsBackAndTruncatesByCodePoint`:
    - `name` null ⇒ `createOnlineProfile(..., "lan.nguyen", ...)` với email `lan.nguyen@gmail.com`.
    - `name` = 99 × `"a"` + `"😀"` + `"bbb"` ⇒ chuỗi lưu có `codePointCount` = 100, kết thúc bằng `"😀"`.
  - Chạy lại các ca đăng nhập mật khẩu sẵn có để giữ hành vi cũ. Thêm 1 assert vào một ca thành công: `after` **không** có khóa `method`.

  **`GoogleLoginServiceTest`**:
  - `verifiesBeforeTransactionalPart`: `InOrder(verifier, attempts)`.
  - `verifierFailureNeverTouchesAttempts`: verifier ném 401 rồi 503 ⇒ `verifyNoInteractions(attempts)`.
  - `rejectedLoginIsAuditedIndependentlyAndRethrown`: `attempts` ném `LoginRejectedException(entry)` ⇒ `audit.recordIndependently(entry)` rồi ném lại đúng exception đó.
  - `unusableHashComputedOnceAndIsBcrypt`: `encoder.encode` gọi đúng 1 lần trong ctor qua 2 lần `login`; hash truyền cho `attempts` bắt đầu bằng `"$2"`.

- [ ] **Step 2: Chạy, xác nhận đỏ**
  - Run: `mvn test -Dtest='LoginAttemptServiceTest,GoogleLoginServiceTest'`
  - Expected: FAIL (lỗi biên dịch).

- [ ] **Step 3: Cài đặt**
  - Thứ tự trong `loginWithGoogle` theo đúng §6.3:
    1. Sub, rồi email; rẽ nhánh theo bảng.
    2. Từ chối: `LoginRejectedException` dùng `failedEntry(account, reason)` cho BR-TK-17 / 01 / 09 / 11; `BusinessRuleViolationException("BR-TK-02", RegistrationService.MSG_CONSENT_REQUIRED)` cho consent.
    3. Xóa PENDING bằng 3 lệnh của ST02; kiểm `== 1`; rồi `entityManager.detach(pending)`.
    4. Tạo mới: `validateInitial(PENDING)` → `registerCustomer(email, unusableHash, now + [CFG] ACCOUNT_PENDING_TTL_HOURS)` → `validateTransition(PENDING, ACTIVE)` → `verify()` → `bindGoogle` → `save` → `createOnlineProfile` → (phone ≠ null) `flagLinkDecisionIfPhoneMatches`.
    5. `succeed(account, now, ip, ua, Map.of("method", METHOD_GOOGLE[, "accountCreated", true]))`. Đăng nhập mật khẩu truyền `Map.of()`; `succeed` chỉ `putAll` khi map không rỗng.
  - Facade theo đúng mẫu `LoginService`. `unusableHash = passwordEncoder.encode(UUID.randomUUID().toString())` trong ctor; không giữ chuỗi gốc.

- [ ] **Step 4: Chạy, xác nhận xanh**
  - Run: `mvn test -Dtest='com.petcare.module.identity.**.*Test'`
  - Expected: PASS toàn bộ unit identity.

- [ ] **Step 5: Checkpoint.**

---

### Task 4: Endpoint HTTP #40, public path, rate limit, contract, IT

**Files:**
- Modify: `BE/src/main/java/com/petcare/module/identity/controller/AuthController.java`. Ctor L58-65 thêm `GoogleLoginService googleLogins`; handler đặt sau `login` (L130).
- Modify: `BE/src/main/java/com/petcare/platform/security/SecurityConfig.java:42`. Thêm `"/api/auth/google"`.
- Modify: `BE/src/main/java/com/petcare/platform/security/RateLimitFilter.java:53`. `LOGIN = new OrRequestMatcher(post("/api/auth/login"), post("/api/auth/google"))`.
- Modify: `docs/api/generator/m_identity.py`. Thêm schema `GoogleLoginRequest` sau `RefreshRequest` (L100); thêm op **cuối file** (sau #39, L434), kèm comment `# Số 40 = thứ tự khai báo: đăng nhập Google (ADR-0152), thêm sau refresh #39.`
- Modify: `BE/src/test/java/com/petcare/OpenApiContractParityIT.java` L139-141. `hasSize(N)` thành `hasSize(N + 1)`, trong đó N là giá trị **đọc lúc làm** (24/11 là 237; phiên khác có thể đã tăng). Thêm dòng sổ cộng `// + 1 identity #40 (google, docs/adr/0152)`.
- Test: `BE/src/test/java/com/petcare/platform/security/RateLimitFilterTest.java`, `SecurityConfigTest.java`; Create `BE/src/test/java/com/petcare/module/identity/GoogleLoginIT.java`

**Interfaces:**
- Consumes: `GoogleLoginService.login(...)`, `GoogleLoginRequest` (Task 3), `GoogleIdentityVerifier` (Task 2).
- Produces: `POST /api/auth/google` → `ApiResponse<LoginResponse>`, message `"Đăng nhập thành công"`, operationId `loginWithGoogle`.

- [ ] **Step 1: Contract.** Trong `m_identity.py`:
  - Gọi `m.op("post", "/auth/google", "loginWithGoogle", "Đăng nhập bằng Google", "Auth", "UC01, UC03", "BR-TK-01, 02, 08, 09, 10, 11, 17, 19, BR-QT-15", "A01–A02", "Public", "—", body="GoogleLoginRequest", resp="LoginResponse", public=True, errors=(400, 401, 409, 429, 503), err_desc={...}, notes=...)`.
  - `err_desc`:
    - 400: liệt kê `VALIDATION_FAILED` / `MALFORMED_REQUEST` và các BR theo thứ tự §6.2 (#6, #7b, #8, #9, #10)
    - 401: token không hợp lệ hoặc đã gắn với tài khoản Google khác
    - 409: hai request tạo cùng email / `sub` song song
    - 429: `RATE_ERR`
    - 503: `` `SERVICE_UNAVAILABLE` `` BE chưa cấu hình `GOOGLE_CLIENT_ID` hoặc không lấy được khóa của Google
  - `notes`: thứ tự lỗi §6.2, ghi chú BR-TK-10 (§6.2), không gửi email, không OTP.
  - Schema `GoogleLoginRequest` theo §6.2.
  - Run: `python docs/api/generator/generate.py && node docs/api/check-contracts.mjs`
  - Expected: `identity-v1.yaml` / `.md` có #40; check đạt.

- [ ] **Step 2: Viết test hỏng.**
  - `RateLimitFilterTest`: `googleLoginSharesLoginWindow`. `POST /api/auth/google` thuộc nhóm LOGIN (cùng key `rl:login`); `GET /api/auth/google` không bị đếm.
  - `SecurityConfigTest`: `/api/auth/google` nằm trong `publicPaths()`.
  - `GoogleLoginIT`:
    - Khung lớp:
      - `@SpringBootTest(webEnvironment = RANDOM_PORT) @ActiveProfiles("test") @Import({TestcontainersConfiguration.class, GoogleLoginIT.TestBeans.class})`
      - `@MockitoBean GoogleIdentityVerifier verifier`
      - `MutableClock` T0 = `2093-03-02T02:00:00Z` (era tương lai 2093)
      - Email `"google-it-" + UUID + "@gmail.com"`; `TestRestTemplate`; insert dữ liệu bằng `JdbcTemplate` theo mẫu `LoginIT` L667-682. Khách ACTIVE kèm `customers (account_id, full_name, created_channel) VALUES (?, 'Khách IT', 'ONLINE')`.
    - Các ca:
      - `newGmailCustomerGets200AndRows`: 200; `accounts` ACTIVE + `google_sub`; `customers` ONLINE với `full_name`; `GET /api/me` bằng `accessToken` trả 200.
      - `secondLoginWithSameSubReturnsSameAccount`.
      - `existingPasswordAccountIsLinkedAndPasswordStillWorks`: sau Google, `POST /api/auth/login` bằng mật khẩu cũ trả 200.
      - `pendingRegisteredByOtherIsReplaced`: PENDING có mật khẩu `"Attacker123"` + hồ sơ online + OTP ⇒ có consent thì 200 với id mới ≠ id cũ; dòng cũ hết; `/auth/login` bằng `"Attacker123"` trả 401.
      - `subMismatchIs401`.
      - `nonAuthoritativeExistingAccountIs400BrTk01`: verifier trả `emailAuthoritative=false`.
      - `staffEmailIs400BrTk17`.
      - `missingConsentIs400BrTk02ThenConsentGives200`.
      - `phoneMatchingCounterProfileSetsLinkDecision`: insert hồ sơ COUNTER có SĐT `0907777777` ⇒ `linkDecisionPending` = `true`.
      - `googleOnlyAccountCannotPasswordLogin`: 401.
      - `verifierUnavailableIs503`: `errorCode` = `"SERVICE_UNAVAILABLE"`.
      - `blankCredentialIs400ValidationFailed`.
      - `emptyPhoneIs400ValidationFailed`: `"phone": ""`.

- [ ] **Step 3: Chạy, xác nhận đỏ**
  - Run: `mvn verify -Dit.test=GoogleLoginIT -Dtest=RateLimitFilterTest,SecurityConfigTest -Dsurefire.failIfNoSpecifiedTests=false`
  - Expected: FAIL (404 / không có path).

- [ ] **Step 4: Cài đặt** handler:
  - `@PostMapping("/google") public ApiResponse<LoginResponse> loginWithGoogle(@Valid @RequestBody GoogleLoginRequest request, HttpServletRequest httpRequest)`
  - IP / UA lấy y như `login` (L125-129).
  - `@Operation` chép **nguyên văn** summary / description của op #40 trong `identity-v1.yaml` vừa sinh.
  - `@ApiErrorDoc` cho 400, 401, 409, 503 với description = `err_desc`; 429 dùng `TOO_MANY_REQUESTS` sẵn có.

- [ ] **Step 5: Chạy, xác nhận xanh**
  - Run: `mvn verify -Dit.test='GoogleLoginIT,LoginIT,OpenApiContractParityIT,SchemaMigrationIT,RateLimitIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
  - Run: `mvn test -Dtest='RateLimitFilterTest,SecurityConfigTest'`
  - Expected: PASS; parity = N + 1.

- [ ] **Step 6: Checkpoint.**

---

### Task 5: FE — API, store, axios, mock `/auth/google`

**Files:**
- Modify: `FE/src/shared/types/auth.ts`. Thêm `export interface GoogleLoginRequest { credential: string; isAdult?: boolean; termsAccepted?: boolean; phone?: string }`.
- Modify: `FE/src/shared/api/auth.api.ts` (cạnh `login` L30-31). Thêm `google: async (payload: GoogleLoginRequest): Promise<LoginResponse> => (await apiClient.post('/api/auth/google', payload)).data.data`.
- Modify: `FE/src/shared/stores/session.store.ts`:
  - Tách thân `login` L53-74 thành `async function startSession(res: LoginResponse, set: ...): Promise<AccountSummary>` (cùng file, không export).
  - `login` và `loginWithGoogle` cùng gọi nó.
  - Thêm `loginWithGoogle: (req: GoogleLoginRequest) => Promise<AccountSummary>` vào interface L29.
- Modify: `FE/src/shared/api/axios.ts`:
  - L80 regex thành `/^\/api\/(auth\/(register|login|refresh|password|google)|public)(\/|$)/`
  - L108 thêm điều kiện `config && !PUBLIC_PATH.test(config.url ?? '') &&`
- Modify: `FE/src/shared/api/mock/mock-api.ts:101`. Thêm `|google` vào nhóm `auth/(...)`.
- Modify: `FE/src/shared/api/api-error.ts`. Union `ErrorCode` thêm `| 'SERVICE_UNAVAILABLE'`, kèm doc `/** Phụ thuộc ngoài (Google) chưa sẵn sàng (503, ADR-0152). */`.
- Modify: `FE/src/shared/api/mock/identity.mock.ts`:
  - `export function decodeGoogleCredential` (nguyên văn §6.8).
  - `State` (L147-173) thêm `googleLinks: { accountId: number; sub: string }[]`, mặc định `[]`. Kiểm `load()` gộp mặc định cho state cũ trong localStorage.
  - Handler `loginWithGoogle` đăng ký `'POST /api/auth/google'` trong `identityRoutes` (L831-850).
- Create: `FE/src/test/google.ts`. Helper test `fakeGoogleCredential(claims: Record<string, unknown>): string` (header + payload base64url + `".sig"`). Claim mặc định: `aud: 'test-client'`, `iss: 'https://accounts.google.com'`, `email_verified: true`, `exp` = now + 3600, `sub` / `email` / `name` truyền vào.
- Test: `FE/src/shared/store/session.store.test.ts`, `FE/src/shared/api/mock/identity.mock.test.ts` (tạo mới nếu chưa có)

**Interfaces:**
- Produces:
  - `authApi.google(payload: GoogleLoginRequest): Promise<LoginResponse>`
  - `useSession.getState().loginWithGoogle(req: GoogleLoginRequest): Promise<AccountSummary>`
  - `decodeGoogleCredential(token: string): Record<string, unknown> | null`
  - `fakeGoogleCredential(claims): string`

- [ ] **Step 1: Viết test hỏng.** Mỗi test gọi `vi.stubEnv('VITE_GOOGLE_CLIENT_ID', 'test-client')` và `afterEach(() => vi.unstubAllEnvs())`. Mock đọc env **lúc gọi handler**, không đọc ở cấp module.
  - Mock, theo thứ tự lỗi §6.2:
    - `googleBlankClientIdIs503`: stub `''` ⇒ status 503, `SERVICE_UNAVAILABLE`.
    - `googleBadTokenIs401`: `'abc'`, `aud` sai, `exp` đã qua, `email_verified` false ⇒ 401.
    - `googleStaffEmailIsBrTk17`: `doctor@store1.vn`.
    - `googleNonGmailExistingIsBrTk01`: `khach@petcare.vn`.
    - `googleNewGmailNeedsConsentThenCreates`: lần đầu BR-TK-02; có consent ⇒ 200; gọi lại cùng `sub` ⇒ cùng `account.id`.
    - `googleLinksRegisteredGmailAccount`: seed `registered` active gmail qua `load()` / `save()`.
    - `googleSubMismatchIs401`.
    - `googleReplacesPendingGmail`: sau đó `/auth/login` bằng mật khẩu cũ ⇒ 401.
  - `session.store.test.ts`:
    - `loginWithGoogleStoresSessionLikeLogin`: `token` và `account` được set.
    - `googleBrTk17DoesNotFlagMustChangePassword`: đăng nhập `khach@petcare.vn` bằng mật khẩu; `authApi.google` với credential email `doctor@store1.vn` ⇒ reject 400; `account.mustChangePassword` vẫn `false`.
    - `google401DoesNotEndExistingSession`: đang đăng nhập, `authApi.google` với token hỏng ⇒ 401; `account` vẫn còn.
  - Run: `npx vitest run src/shared/store/session.store.test.ts src/shared/api/mock/identity.mock.test.ts --maxWorkers=2`
  - Expected: FAIL.

- [ ] **Step 2: Cài đặt** theo Files.
  - Handler mock làm theo đúng §6.3 trên dữ liệu mock: tìm `googleLinks` theo `sub` trước, rồi `byEmail`.
  - Tài khoản mới:
    - Push vào `registered` với `active: true`, `password: crypto.randomUUID()`, `fullName` theo quy tắc fallback của §6.3.
    - Thêm dòng `googleLinks`.
    - `linkDecisionPending` tính bằng **đúng hàm** mà handler xác thực OTP đăng ký đang dùng (đọc handler `POST /api/auth/register/verify` trong `identityRoutes` và gọi lại hàm đó, không viết lại).
  - Trả `ok({...issueTokens(...), account: summaryOf(account), linkDecisionPending})` như `login` L408-432.

- [ ] **Step 3: Chạy, xác nhận xanh**
  - Run: lệnh vitest của Step 1, rồi `npx tsc --noEmit`
  - Expected: PASS.

- [ ] **Step 4: Checkpoint.**

---

### Task 6: FE — nút Google, hộp thoại xác nhận, ghép trang

**Files:**
- Modify: `FE/src/vite-env.d.ts`. Thêm `readonly VITE_GOOGLE_CLIENT_ID?: string`.
- Modify: `FE/index.html`. Trong `<head>` thêm `<meta name="referrer" content="no-referrer-when-downgrade" />`, kèm comment HTML: `Google Identity Services yêu cầu khi chạy http://localhost (developers.google.com/identity/gsi/web/guides/get-google-api-clientid). Khi triển khai HTTPS thì đổi về strict-origin-when-cross-origin.` Một dòng meta có hiệu lực cho cả Vite :5173 lẫn nginx :3000.
- Modify: `FE/.env.example`. Thêm `VITE_GOOGLE_CLIENT_ID=`, kèm chú thích: cùng giá trị với `GOOGLE_CLIENT_ID` của BE; trống thì ẩn nút; Docker build đọc `FE/.env` qua `COPY . .`.
- Create: `FE/src/shared/hooks/useGoogleIdentity.ts`
- Create: `FE/src/pages/auth/phone.ts`. Chuyển `PHONE_RE` từ `RegisterPage.tsx:39` và logic phone của `validateField` (L52-54) sang đây. `RegisterPage` import lại, hành vi giữ nguyên.
- Create: `FE/src/pages/auth/afterLogin.ts`. Tách từ `LoginPage.tsx:36`.
- Create: `FE/src/pages/auth/GoogleConsentDialog.tsx`, `FE/src/pages/auth/useGoogleLogin.tsx`
- Modify: `FE/src/pages/auth/AuthField.tsx`. `GoogleButton` (L81-96) viết lại.
- Modify: `FE/src/pages/auth/LoginPage.tsx` (L36, L109-112) và `FE/src/pages/auth/RegisterPage.tsx` (L290-293).
- Modify: `FE/src/test/google.ts` (Task 5). Thêm `stubGoogle(): { click(credential: string): void; options(): Record<string, unknown>[]; scriptCount(): number }`. Hàm này cài `window.google` giả; `renderButton` thêm vào container một `<button>Google</button>` và nút đó gọi callback đã `initialize`.
- Test: `FE/src/shared/hooks/useGoogleIdentity.test.tsx`, `FE/src/pages/auth/LoginPage.test.tsx`, `FE/src/pages/auth/RegisterPage.test.tsx`

**Interfaces:**
- Consumes: `useSession.getState().loginWithGoogle` (Task 5), `fakeGoogleCredential` (Task 5).
- Produces:
  - `useGoogleIdentity.ts`:
    - `googleClientId(): string`: đọc `import.meta.env.VITE_GOOGLE_CLIENT_ID ?? ''` lúc gọi.
    - `loadGoogleIdentity(): Promise<void>`: promise cấp module; chèn `<script src="https://accounts.google.com/gsi/client" async>` đúng một lần; reject khi `onerror`.
    - `setGoogleCredentialHandler(fn: ((credential: string) => void) | null): void`
    - `ensureGoogleInitialized(): void`: gọi `google.accounts.id.initialize({ client_id, callback })` một lần; callback chuyển cho handler hiện tại.
    - Kiểu tối thiểu `declare global { interface Window { google?: ... } }` trong file này.
  - `phone.ts`: `PHONE_RE`, `phoneError(raw: string): string | undefined`, `normalizePhone(raw: string): string | undefined`.
  - `afterLogin.ts`: `afterLoginPath(account: AccountSummary, from?: string): string`.
  - `useGoogleLogin(from?: string): { onCredential: (credential: string) => void; dialog: ReactNode }`
  - `GoogleConsentDialog({ open, busy, onSubmit, onClose }: { open: boolean; busy: boolean; onSubmit: (v: { phone?: string }) => void; onClose: () => void })`
  - `GoogleButton({ text, onCredential }: { text: 'continue_with' | 'signup_with'; onCredential: (credential: string) => void })`

- [ ] **Step 1: Viết test hỏng.** Mọi test dùng `stubGoogle()` và `vi.stubEnv('VITE_GOOGLE_CLIENT_ID', 'test-client')`.
  - `useGoogleIdentity.test.tsx`:
    - `loadsScriptOnce`: 2 lần `loadGoogleIdentity()` ⇒ 1 thẻ script.
    - `initializeOnceAcrossTwoButtons`: render 2 `GoogleButton` trong `<StrictMode>` ⇒ `initialize` gọi 1 lần; mỗi container có đúng 1 nút.
    - `scriptLoadFailureHidesButton`: script `onerror` ⇒ `GoogleButton` không render gì, không ném.
  - `LoginPage.test.tsx` (routes thêm `/` → `<p>Trang chủ</p>` và `/account/link` → `<p>Liên kết hồ sơ</p>`):
    - `hidesGoogleWhenNoClientId`: stub `''` ⇒ không có chữ `hoặc`, không có nút Google.
    - `existingGmailAccountGoesHome`: seed gmail active ⇒ click ⇒ thấy `Trang chủ`.
    - `newGmailOpensConsentThenGoesHome`:
      - Click ⇒ dialog có tiêu đề `Hoàn tất đăng ký bằng Google`.
      - Nút `Tiếp tục` disabled tới khi tích cả 2 ô.
      - Submit ⇒ `Trang chủ`.
    - `linkDecisionGoesToAccountLink`: gmail mới với SĐT trùng hồ sơ tại quầy trong seed của mock. Lấy SĐT của hồ sơ COUNTER mà `khachmoi@petcare.vn` khớp, đọc từ seed khách của mock (`customerOfAccount` của `identity.mock.ts` dẫn tới file đó) ⇒ `Liên kết hồ sơ`.
    - `expiredTokenInDialogClosesAndToasts`:
      - `vi.spyOn(authApi, 'google')` trả `.mockRejectedValueOnce(new ApiError('BUSINESS_RULE_VIOLATION', 'Bạn cần xác nhận đủ 18 tuổi và đồng ý điều khoản sử dụng (BR-TK-02)', 400))`, rồi `.mockRejectedValueOnce(new ApiError('UNAUTHENTICATED', 'Đăng nhập Google không thành công. Vui lòng thử lại', 401))`.
      - Click ⇒ dialog mở; tích 2 ô ⇒ `Tiếp tục`.
      - Kết quả: dialog đóng; `toast.error` nhận đúng chuỗi token hết hạn.
      - Trước khi viết test, kiểm chữ ký constructor `ApiError` trong `api-error.ts` và cách nó tách `ruleId` từ message.
    - `ignoresSecondCredentialWhileBusy`: `vi.spyOn(authApi, 'google')` với promise chưa resolve; click 2 lần ⇒ gọi 1 lần.
    - `closingDialogDropsCredential`: mở dialog, đóng bằng nút X, click Google với credential mới ⇒ request gửi đi mang credential mới (spy kiểm `credential`).
    - `staffEmailShowsBrTk17WithoutCode`: toast có `Tài khoản nhân viên đăng nhập bằng email và mật khẩu`, không chứa `BR-TK-17`.
  - `RegisterPage.test.tsx`:
    - `googleButtonUsesSignupText`: `options()[0].text` = `'signup_with'`.
    - `phoneValidationUnchanged`: các test SĐT cũ vẫn xanh sau khi tách `phone.ts`.
  - Run: `npx vitest run src/shared/hooks/useGoogleIdentity.test.tsx src/pages/auth --maxWorkers=2`
  - Expected: FAIL.

- [ ] **Step 2: Cài đặt**
  - `GoogleButton`:
    - `googleClientId()` trống hoặc load lỗi ⇒ `null`.
    - Effect: `loadGoogleIdentity()` → `ensureGoogleInitialized()` → `setGoogleCredentialHandler(onCredential)` → `container.innerHTML = ''` → `google.accounts.id.renderButton(container, { theme: 'outline', size: 'large', shape: 'pill', text, locale: 'vi', width: Math.min(container.offsetWidth || 400, 400) })`.
    - Cleanup: `setGoogleCredentialHandler(null)`.
  - Trang: `{googleClientId() && (<><OrDivider /><GoogleButton ... /></>)}`; `{dialog}` đặt cuối form.
  - `useGoogleLogin`:
    - Giữ `busy` bằng ref để bỏ qua credential tới khi request trước xong.
    - Thành công ⇒ `toast.success('Đăng nhập thành công!')` + `navigate(afterLoginPath(account, from))`.
    - `ruleId === 'BR-TK-02'` ⇒ lưu credential, mở dialog.
    - Gửi lại từ dialog lỗi 401 ⇒ đóng dialog, xóa credential, toast chuỗi hết hạn.
    - Lỗi khác ⇒ `toast.error(plainMessage(err))` và giữ dialog nếu đang mở.
    - Đóng dialog ⇒ xóa credential.
  - Dialog dựng trên `Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription` của `@/components/ui/dialog`, theo mẫu `CancelOrderDialog.tsx`.
    - 2 checkbox: dùng đúng chữ của 2 ô xác nhận trên `RegisterPage`.
    - Ô SĐT: `phoneError` khi blur.
    - `onSubmit({ phone: normalizePhone(raw) })`.
    - Description: `Xác nhận để tạo tài khoản Pet Care bằng email Google của bạn.`

- [ ] **Step 3: Chạy, xác nhận xanh**
  - Run: lệnh vitest Step 1, `npx tsc --noEmit`, `npm run lint`
  - Expected: PASS; lint 0 warning.

- [ ] **Step 4: Checkpoint.**

---

### Task 7: Tài liệu, đột biến, kiểm tổng, script commit

**Files:**
- Create: `docs/adr/0152-google-sign-in.md`. Status Proposed. Gồm:
  - Bối cảnh; quyết định (§4, §5, §11)
  - Thứ tự lỗi §6.2; ghi chú BR-TK-10
  - Đánh đổi §12
  - Bảng đột biến (Step 2); dòng "Không theo review 24/11" (§11)
- Modify:
  - `docs/adr/INDEX.md`, `docs/INDEX.md` §5
  - `docs/02-business-rules.md`: BR-TK-01, 02, 08, 10, 17 theo §7
  - `docs/01-business-operations.md`: UC01, UC03
  - `docs/03-state-machines.md`: bảng Tài khoản #1 / #2
  - `docs/05-erd.md`: `accounts.google_sub`
  - `docs/architecture/system-overview.md`: §3.2, §4b V63
  - `docs/be-fe-integration.md`
  - `docs/time.md`: dòng **T94** theo mẫu L222, owner `Hiến (FE-1)`, status `DONE` khi xong
- Modify: `CLAUDE.md`. Số kế tiếp V64 / 0153 / era 2094 **đã ghi** từ 24/11 kèm chữ "reserved". Nay đổi chữ "reserved" thành mô tả thật:
  - Flyway: "V63 = `accounts.google_sub` (T94, ADR-0152)"
  - ADR: "0152 = Google sign-in"
  - Era: "2093 = `GoogleLoginIT`"; `testing-notes.md` L5 đổi tương tự
  - Pin parity N + 1; handler mappings tăng 1
  - Bảng error envelope thêm dòng `GoogleSignInUnavailableException` → 503 `SERVICE_UNAVAILABLE`
  - Dòng identity trong bảng module thêm `#40 Google (ADR-0152)`
- Create: `docs/testcases/T94-google-login.md`. Ca tay: tạo mới, đăng nhập lại, gắn tài khoản có sẵn, PENDING có sẵn, email nhân viên, client ID trống, token hết hạn trong hộp thoại.
- Create: `.c2-tmp/final2/google-login-commit.sh`, `.c2-tmp/final2/msg-be1-manh-google.md`, `.c2-tmp/final2/msg-be2-dung-google.md`
- Update memory: `C:/Users/Window 11/.claude/projects/d--Do-an/memory/petcare-google-login-24-11.md` + dòng `MEMORY.md`.

- [ ] **Step 1: Docs.** Viết đủ các file trên. Rồi chạy `git grep -nE '^(<{7,}|={7,}[[:space:]]*$|>{7,})'`. Expected: rỗng.

- [ ] **Step 2: Đột biến** (theo §8). Mỗi đột biến làm **một** thay đổi, chạy test sở hữu, xác nhận **đỏ**, rồi hoàn tác. Dùng mẹo javac + JUnit launcher nếu có (~4 s/ca), không thì `mvn test -Dtest=...`. Ghi kết quả vào bảng của ADR-0152.

  | Đột biến | Test phải đỏ |
  |---|---|
  | Kích hoạt PENDING tại chỗ thay vì xóa | `googlePendingAuthoritativeIsDeletedThenRecreated`, IT `pendingRegisteredByOtherIsReplaced` |
  | Bỏ validator `aud` | `rejectsAs401[aud lạ]` |
  | Bỏ validator `email_verified` | `rejectsAs401[email_verified false]` |
  | Bỏ so `google_sub` | `googleSubMismatchRecordsAuditAndThrows401` |
  | Bỏ kiểm thẩm quyền email | `googleNonAuthoritativeExistingAccountRejected` |
  | Bỏ tìm theo `sub` trước | `googleBoundSubLogsInWithoutEmailLookup` |
  | Bỏ `googleSub = null` trong `changeEmail` | `changeEmailClearsGoogleSub` |
  | Gọi verifier bên trong `loginWithGoogle` | `verifiesBeforeTransactionalPart` |
  | Bỏ `entityManager.detach` | `googlePendingAuthoritativeIsDeletedThenRecreated` |
  | FE: bỏ điều kiện `PUBLIC_PATH` ở BR-TK-17 | `googleBrTk17DoesNotFlagMustChangePassword` |

- [ ] **Step 3: Kiểm tổng** (bản sao tách biệt, Docker bật). Expected: tất cả 0 đỏ. Ghi số ca vào ADR và `time.md`.
  - BE: `mvn clean compile -DskipTests`
  - BE: `mvn test` (toàn bộ unit)
  - BE: `mvn verify -Dit.test='com/petcare/module/identity/**/*IT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
  - BE: `mvn verify -Dit.test='OpenApiContractParityIT,SchemaMigrationIT,RateLimitIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
  - FE: `npx tsc --noEmit`, `npm run lint`
  - FE: `npx vitest run` toàn bộ **2 lần** (bộ đầy đủ có ca chập chờn do GSAP; chỉ coi là đạt khi cả 2 lần exit 0)

- [ ] **Step 4: Kiểm tay trên BE thật** (cần Hiến):
  1. Đặt client ID vào `.env` gốc và `FE/.env`. Kiểm OAuth client có đủ origin `http://localhost`, `http://localhost:5173`, `http://localhost:3000`, và email thử có trong Test users. Mở app bằng `localhost`, không dùng `127.0.0.1`.
  2. Chạy BE trên cổng 8082, đặt `VITE_API_URL` tương ứng, `VITE_API_MOCK=false`.
  3. Đi qua 4 ca của `T94-google-login.md`: tài khoản mới, đăng nhập lại, tài khoản có sẵn, `PENDING` có sẵn.
  4. Ghi kết quả vào file đó.

  Ca 4 ghi vào DB demo 5433. Phải hỏi Hiến trước khi dùng DB đó.

- [ ] **Step 5: Script commit.** `.c2-tmp/final2/google-login-commit.sh`:
  - **Chặn đầu script**: `git log --oneline -1 -- BE/src/main/resources/db/migration/V62__product_gallery_urls.sql` phải trả về một commit. Không có thì in "Commit gallery trước (final2/gallery-commit.sh)" và `exit 1`. Lý do: các file dùng chung sẽ chứa thay đổi của cả hai phiên, gồm CLAUDE.md, `docs/INDEX.md`, `docs/adr/INDEX.md`, `system-overview.md`, `05-erd.md`, `time.md`, `testing-notes.md`, `lib.py` và các yaml sinh lại.
  - `git add` **từng file** có trong danh sách checkpoint của Task 1–7, không dùng `-A`. Không có `.env`, `FE/.env`, file gallery (`V62__product_gallery_urls.sql`, `0151-product-gallery-urls.md`).
  - Với mỗi file dùng chung kể trên, in `git diff --cached -- <file>` để Hiến đọc trước khi commit. Sau đó in `git diff --cached --stat`.
  - **Một** `git commit -m "T94: đăng nhập / đăng ký bằng Google (identity-v1 #40, V63, ADR-0152)"`, không `Co-Authored-By`.
  - Có cờ `--dry-run` chỉ in danh sách.
  - Viết `msg-be1-manh-google.md` cho Mạnh: endpoint #40, V63, ADR-0152, thay đổi `LoginAttemptService` (ctor + `succeed`), `Account.changeEmail`, `RateLimitFilter`, `ErrorCode.SERVICE_UNAVAILABLE`.
  - Viết `msg-be2-dung-google.md` cho Dũng: `ErrorCode.SERVICE_UNAVAILABLE` mới; `lib.py` thêm giá trị đó vào enum `errorCode` nên **mọi** `docs/api/openapi/*.yaml` của BE-2 đổi một dòng; nhắc sinh lại contract sau khi gộp.

- [ ] **Step 6:** Hiến chạy script. Nhắc Hiến xóa hoặc xoay client secret đã lộ (`GOCSPX-…`).
