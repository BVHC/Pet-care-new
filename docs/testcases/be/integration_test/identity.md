# Integration test — module identity (BE-1)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 40 | 941 | 940 | 1 | 0 | 221 s |

Test đỏ do lỗi trong test, lặp lại khi chạy lại: `SessionAuthCacheIT` (thêm 06/12, commit `3f26f282`) đọc phản hồi `/auth/refresh` thành `Map<String, Map<…>>`, nhưng envelope có `message` là chuỗi nên Jackson không đọc được (API trả 200 đúng). Sửa kiểu thành `Map<String, Object>`.

Test đỏ:

- `SessionAuthCacheIT.refreshAcceptsTheNewTokenAndRejectsTheOldOneImmediately`: Error while extracting response for type [java.util.Map<java.lang.String, java.util.Map<java.lang.String, java.lang.Object>>] and content type [application/json]

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 95.2% · điểm nối liên module (`*Api` impl + listener) 94.7% · line toàn module 94.4% | **94.8%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 90.5% · bảng có ca phá ràng buộc DB 14.3% | **80.0%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 97.9% · đồng thời (vùng khóa 100.0%, endpoint ghi 90.3%) · endpoint ghi có ca tiêm lỗi / rollback 87.1% | **93.8%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 90.9% · endpoint có ca 400/404/409 95.2% · endpoint có `@Operation` 95.2% | **93.1%** |
| Test Reliability | 10 % | test pass lần đầu 99.9% · lớp IT không chờ thời gian thực 45.0% | **88.9%** |
| **Điểm tổng hợp** | | 0.20×94.8 + 0.20×100.0 + 0.20×80.0 + 0.15×93.8 + 0.15×93.1 + 0.10×88.9 | **91.9%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 40/42 (95.2%).
  - Chưa IT nào chạy tới: `GET /api/me/notification-settings`, `PUT /api/me/notification-settings`.
- Điểm nối liên module: implementation `*Api` 18/19 (94.7%) method public; listener —.
  - Chưa chạy: `StaffDirectoryService.countActiveByBranch`.
- Line toàn module khi chạy IT: 94.4% (2649/2807 dòng); branch 832/1022 (81.4%).

| Tầng | Line | Branch |
|---|---|---|
| api | 102/103 (99.0%) | n/a |
| controller | 107/109 (98.2%) | 19/20 (95.0%) |
| dto | 70/83 (84.3%) | 19/20 (95.0%) |
| entity | 170/192 (88.5%) | 64/103 (62.1%) |
| exception | 26/26 (100.0%) | n/a |
| fsm | 7/7 (100.0%) | n/a |
| google | 22/49 (44.9%) | 1/30 (3.3%) |
| job | 144/155 (92.9%) | 16/20 (80.0%) |
| mapper | 1/1 (100.0%) | 1/2 (50.0%) |
| repository | 66/69 (95.7%) | 20/22 (90.9%) |
| service | 1934/2013 (96.1%) | 692/805 (86.0%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| MyNotificationSettingsService | service | 5.3% | 162 | 0/6 |
| PendingAccountCleanupJob | job | 83.1% | 49 | 8/10 |
| StaffAccountService | service | 96.1% | 48 | 86/88 |
| SystemConfigService | service | 79.4% | 44 | 11/16 |
| LoginAttemptService | service | 94.5% | 42 | 56/64 |
| ConfigValues | service | 87.5% | 39 | 55/73 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC01 | 100% |
| UC02 | 100% |
| UC03 | 100% |
| UC04 | 100% |
| UC05 | 100% |
| UC06 | 100% |
| UC07 | 100% |
| UC08 | 100% |
| UC09 | 100% |
| UC10 | 100% |
| UC11 | 100% |
| UC15 | 100% |
| UC22 | 100% |
| UC45 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| OtpTokenCleanupJob | — | có |
| PendingAccountCleanupJob | ST02 | có |
| RefreshTokenCleanupJob | — | có |
| SessionCleanupJob | — | có |

FSM: `Account` → `AccountFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `accounts` | có | có | có |
| `notification_templates` | có | — | — |
| `otp_tokens` | có | có | — |
| `refresh_tokens` | có | có | — |
| `sessions` | có | có | — |
| `staff_profiles` | có | có | — |
| `system_configs` | có | có | — |

Tầng entity + repository + mapper: 237/262 (90.5%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 47/48 (97.9%).
  - Chưa chạy: `MyNotificationSettingsService.updateMySettings`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Sessions → có IT đa luồng; OTP → có IT đa luồng; Staff admin → có IT đa luồng; [CFG] edit → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 28/31 (90.3%).
  - Chưa có: `POST /api/customers/{}/account-email-change`, `POST /api/customers/{}/account-email-change/confirm`, `PUT /api/me/notification-settings`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 27/31 (87.1%).
- Lớp IT đa luồng của module: `AccountLockIT`, `AuthenticationIT`, `ChangePasswordIT`, `CustomerAccountLinkIT`, `GoogleLoginIT`, `LinkProfileIT`, `LoginIT`, `LogoutIT`, `NotificationTemplateAdminIT`, `OtpLinkProfileIT`, `OtpTokenCleanupIT`, `PasswordResetIT`, `PendingAccountCleanupIT`, `RefreshTokenCleanupIT`, `RefreshTokenIT`, `RegistrationIT`, `RegistrationResendIT`, `RegistrationVerificationIT`, `SessionCleanupIT`, `StaffAdminIT`, `StaffDisableReactivateIT`, `StaffEmailChangeIT`, `StaffProfileIT`, `StaffRoleTransferIT`, `SystemConfigAdminIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 30/33 (90.9%) (endpoint công khai không tính).
  - Chưa có: `POST /api/customers/{}/account-email-change/confirm`, `GET /api/me/notification-settings`, `PUT /api/me/notification-settings`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 40/42 (95.2%).
  - Chưa có: `GET /api/me/notification-settings`, `PUT /api/me/notification-settings`.
- Endpoint có `@Operation` (Swagger, convention 10): 40/42 (95.2%).
  - Thiếu: `GET /api/me/notification-settings`, `PUT /api/me/notification-settings`.

## 8. Test Reliability

- Pass lần đầu: 940/941 (99.9%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `AccountLockIT`, `ChangePasswordIT`, `CustomerAccountLinkIT`, `GoogleLoginIT`, `LinkProfileIT`, `LoginIT`, `LogoutIT`, `NotificationTemplateAdminIT`, `OtpLinkProfileIT`, `PasswordResetIT`, `PendingAccountCleanupIT`, `RefreshTokenCleanupIT`, `RefreshTokenIT`, `RegistrationIT`, `RegistrationResendIT`, `RegistrationVerificationIT`, `StaffAdminIT`, `StaffDisableReactivateIT`, `StaffEmailChangeIT`, `StaffProfileIT`, `StaffRoleTransferIT`, `SystemConfigAdminIT`.
- Test chậm nhất: `SystemConfigAdminIT.pairEditedConcurrentlyNeverBreaksTheConstraint` 3.2 s; `SystemConfigAdminIT.reminderPairEditedConcurrentlyNeverBreaksTheConstraint` 3.2 s; `AuditLogViewIT.queriesUseExpectedIndex` 3.1 s.

## 9. Nhận xét và việc nên làm

- Sửa `SessionAuthCacheIT.refreshAcceptsTheNewTokenAndRejectsTheOldOneImmediately` (kiểu phản hồi).
- `/api/me/notification-settings` (GET / PUT, `MyNotificationSettingsController`) có lại trong mã từ commit `d964e916` (10/12) dù ADR-0165 đã bỏ cài đặt thông báo; không có IT, `MyNotificationSettingsService` 0 %. Cần chốt: xóa hoặc viết ADR mới + IT.
- 22/40 lớp IT có `Thread.sleep` ngắn trong vòng chờ khóa: rủi ro chậm / đỏ giả khi máy tải nặng.
- Điểm mạnh: 941 IT, 40/42 endpoint, 47/48 method ghi; 4/4 vùng khóa (sessions, OTP, staff admin, [CFG]) có IT đa luồng; 87 % endpoint ghi có IT tiêm lỗi.
