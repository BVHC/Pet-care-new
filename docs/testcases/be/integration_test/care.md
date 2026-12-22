# Integration test — module care (BE-1)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 17 | 160 | 160 | 0 | 0 | 76 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 71.4% · line toàn module 92.4% | **89.1%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 98.7% · bảng có ca phá ràng buộc DB 0.0% | **79.6%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 90.5% · đồng thời (vùng khóa 100.0%, endpoint ghi 100.0%) · endpoint ghi có ca tiêm lỗi / rollback 0.0% | **66.2%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 100.0% · endpoint có ca 400/404/409 75.0% · endpoint có `@Operation` 100.0% | **92.5%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 70.6% | **94.1%** |
| **Điểm tổng hợp** | | 0.20×89.1 + 0.20×100.0 + 0.20×79.6 + 0.15×66.2 + 0.15×92.5 + 0.10×94.1 | **87.0%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 8/8 (100.0%).
- Điểm nối liên module: implementation `*Api` 7/10 (70.0%) method public; listener 3/4 (75.0%).
  - Chưa chạy: `CareTaskService.countOpenByBranch`, `CareTaskService.reassignBranch`, `CareTaskService.cancelOpenByBranch`, `CareCustomerMergedListener.on`.
- Line toàn module khi chạy IT: 92.4% (786/851 dòng); branch 233/298 (78.2%).

| Tầng | Line | Branch |
|---|---|---|
| api | 0/3 (0.0%) | n/a |
| controller | 16/16 (100.0%) | n/a |
| dto | 5/5 (100.0%) | n/a |
| entity | 77/78 (98.7%) | 10/14 (71.4%) |
| fsm | 4/4 (100.0%) | n/a |
| job | 221/231 (95.7%) | 52/61 (85.2%) |
| listener | 19/24 (79.2%) | n/a |
| mapper | — | n/a |
| repository | 1/1 (100.0%) | n/a |
| service | 443/489 (90.6%) | 171/223 (76.7%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| NotificationDispatchService | service | 89.0% | 72 | 31/44 |
| InAppNotificationDeliveryService | service | 83.0% | 59 | 21/30 |
| CareTaskService | service | 80.2% | 38 | 8/9 |
| NotificationOutboxRunner | job | 94.6% | 36 | 39/43 |
| NotificationService | service | 78.1% | 30 | 22/30 |
| SmtpFailures | service | 81.8% | 24 | 16/28 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC87 | 100% |
| UC88 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| InAppNotificationJob | ST20 | có |
| NotificationCleanupJob | — | có |
| NotificationOutboxCleanupJob | — | có |
| NotificationOutboxJob | ST20 | có |
| PriorityNotificationJob | ST20 | có |

FSM: `CareTask` → `CareTaskFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `care_tasks` | có | có | — |
| `notification_outbox` | có | có | — |
| `notifications` | có | có | — |

Tầng entity + repository + mapper: 78/79 (98.7%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 19/21 (90.5%).
  - Chưa chạy: `CareTaskService.reassignBranch`, `CareTaskService.cancelOpenByBranch`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Care Task → có IT đa luồng; Notification outbox ST20 → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 4/4 (100.0%).
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 0/4 (0.0%).
- Lớp IT đa luồng của module: `CareTaskApiIT`, `CareTaskDeskIT`, `InAppNotificationIT`, `MyNotificationIT`, `NotificationCleanupIT`, `NotificationOutboxCleanupIT`, `NotificationOutboxIT`, `PriorityEmailKickIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 8/8 (100.0%) (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 6/8 (75.0%).
  - Chưa có: `GET /api/me/notifications`, `GET /api/me/notifications/unread-count`.
- Endpoint có `@Operation` (Swagger, convention 10): 8/8 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 160/160 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `CareTaskApiIT`, `CareTaskDeskIT`, `MyNotificationIT`, `NotificationOutboxIT`, `PriorityEmailKickIT`.
- Test chậm nhất: `PriorityEmailKickIT.kickAndPriorityJobSendOnce` 7.0 s; `NotificationOutboxIT.normalLaneSendsBatchOverOneConnection` 5.7 s; `PriorityEmailKickIT.otpIsSentRightAfterCommitWithoutAnyJob` 5.1 s.

## 9. Nhận xét và việc nên làm

- `CareTaskService.reassignBranch`, `cancelOpenByBranch`, `countOpenByBranch` (gọi từ vòng đời chi nhánh) và `CareCustomerMergedListener` chưa chạy trong IT.
- Không endpoint ghi nào có IT tiêm lỗi; nên thêm cho complete / cancel care task (hiện chỉ có IT đa luồng).
- Outbox ST20 và mail ưu tiên (ADR-0154) đã có IT đa luồng; giữ nguyên.
- 5/17 lớp IT có chờ thời gian thực (worker mail, `@Async`).
