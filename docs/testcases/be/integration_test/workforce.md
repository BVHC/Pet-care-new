# Integration test — module workforce (BE-1)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 51 | 577 | 577 | 0 | 0 | 122 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 100.0% · line toàn module 97.0% | **99.1%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST — · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 94.4% · bảng có ca phá ràng buộc DB 33.3% | **85.0%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 100.0%) · endpoint ghi có ca tiêm lỗi / rollback 100.0% | **100.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 100.0% · endpoint có ca 400/404/409 100.0% · endpoint có `@Operation` 100.0% | **100.0%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 82.4% | **96.5%** |
| **Điểm tổng hợp** | | 0.20×99.1 + 0.20×100.0 + 0.20×85.0 + 0.15×100.0 + 0.15×100.0 + 0.10×96.5 | **96.5%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 17/17 (100.0%).
- Điểm nối liên module: implementation `*Api` — method public; listener 1/1 (100.0%).
- Line toàn module khi chạy IT: 97.0% (885/912 dòng); branch 277/302 (91.7%).

| Tầng | Line | Branch |
|---|---|---|
| controller | 32/32 (100.0%) | n/a |
| dto | 19/19 (100.0%) | 12/12 (100.0%) |
| entity | 119/126 (94.4%) | 9/16 (56.2%) |
| fsm | 8/8 (100.0%) | n/a |
| listener | 5/5 (100.0%) | n/a |
| mapper | — | n/a |
| repository | — | n/a |
| service | 702/722 (97.2%) | 256/274 (93.4%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| ShiftRequestService | service | 91.2% | 122 | 61/66 |
| ShiftAssignmentService | service | 95.1% | 45 | 34/36 |
| StaffLeftBranchService | service | 86.8% | 21 | 5/6 |
| ShiftDefinitionService | service | 96.7% | 12 | 58/60 |
| ShiftRegistrationService | service | 98.8% | 9 | 80/82 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC34 | 100% |
| UC35 | 100% |
| UC36 | 100% |
| UC37 | 100% |
| UC38 | 100% |

FSM: `ShiftAssignment` → `ShiftAssignmentFsmIT`, `ShiftRequest` → `ShiftRequestFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `shift_assignments` | có | có | — |
| `shift_definitions` | có | có | — |
| `shift_requests` | có | có | có |

Tầng entity + repository + mapper: 119/126 (94.4%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 11/11 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Workforce → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 10/10 (100.0%).
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 10/10 (100.0%).
- Lớp IT đa luồng của module: `ShiftAssignmentAbsenceLockIT`, `ShiftAssignmentAbsenceSecurityIT`, `ShiftAssignmentCancelLockIT`, `ShiftAssignmentCancelSecurityIT`, `ShiftAssignmentLockIT`, `ShiftAssignmentSecurityIT`, `ShiftDefinitionLockIT`, `ShiftRegistrationPutLockIT`, `ShiftRegistrationReadTxIT`, `ShiftRequestApproveLockIT`, `ShiftRequestBranchListIT`, `ShiftRequestBranchListSnapshotIT`, `ShiftRequestLockIT`, `ShiftRequestRejectLockIT`, `ShiftRequestSecurityIT`, `ShiftWeeklySummaryTxIT`, `StaffLeftBranchLockIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 17/17 (100.0%) (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 17/17 (100.0%).
- Endpoint có `@Operation` (Swagger, convention 10): 17/17 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 577/577 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `ShiftAssignmentAbsenceLockIT`, `ShiftAssignmentCancelLockIT`, `ShiftAssignmentLockIT`, `ShiftDefinitionLockIT`, `ShiftRegistrationPutLockIT`, `ShiftRequestApproveLockIT`, `ShiftRequestLockIT`, `ShiftRequestRejectLockIT`, `StaffLeftBranchLockIT`.
- Test chậm nhất: `ShiftAssignmentLockIT.transferStyleAndSharedLocksOnTheSameAccountWaitForTheAssignmentAndThenProceed` 1.8 s; `ShiftAssignmentAbsenceIT.aMissingBlankOrTooLongReasonIs400ValidationFailedAndLeavesNoTrace` 1.6 s; `ShiftDefinitionLockIT.patchHoldsALockThatBlocksForShareButNotTheForeignKeyCheckAndAWriterReadsTheCommittedFlag` 0.9 s.

## 9. Nhận xét và việc nên làm

- Module mạnh: 577 IT, mỗi thao tác ghi có bộ `*IT`, `*LockIT`, `*RollbackIT`, `*SecurityIT` riêng.
- `GET /api/shift-weekly-summaries` chưa có ca lỗi; `ShiftRequestService` còn 122 lệnh chưa chạy.
