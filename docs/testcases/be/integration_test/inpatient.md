# Integration test — module inpatient (BE-1)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 19 | 218 | 218 | 0 | 0 | 87 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 100.0% · line toàn module 95.8% | **98.7%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST — · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 90.6% · bảng có ca phá ràng buộc DB 66.7% | **90.5%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 100.0%) · endpoint ghi có ca tiêm lỗi / rollback 100.0% | **100.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 100.0% · endpoint có ca 400/404/409 100.0% · endpoint có `@Operation` 100.0% | **100.0%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 100.0% | **100.0%** |
| **Điểm tổng hợp** | | 0.20×98.7 + 0.20×100.0 + 0.20×90.5 + 0.15×100.0 + 0.15×100.0 + 0.10×100.0 | **97.8%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 10/10 (100.0%).
- Điểm nối liên module: implementation `*Api` 2/2 (100.0%) method public; listener —.
- Line toàn module khi chạy IT: 95.8% (523/546 dòng); branch 170/190 (89.5%).

| Tầng | Line | Branch |
|---|---|---|
| api | — | n/a |
| controller | 23/23 (100.0%) | n/a |
| dto | 10/10 (100.0%) | n/a |
| entity | 125/138 (90.6%) | 73/86 (84.9%) |
| fsm | 8/8 (100.0%) | n/a |
| mapper | — | n/a |
| repository | — | n/a |
| service | 357/367 (97.3%) | 97/104 (93.3%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| AdmissionObservationNotices | service | 87.8% | 36 | 16/20 |
| AdmissionAdmitService | service | 94.4% | 28 | 38/38 |
| AdmissionReadService | service | 94.9% | 20 | 7/8 |
| AdmissionDischargeService | service | 92.0% | 16 | 6/6 |
| AdmissionQueryService | service | 66.7% | 10 | 2/4 |
| AdmissionAssignees | service | 78.6% | 9 | 2/2 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC55 | 100% |
| UC56 | 100% |

FSM: `AdmissionOrder` → `AdmissionOrderFsmIT`, `Admission` → `AdmissionFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `admission_observations` | có | có | — |
| `admission_orders` | có | có | có |
| `admissions` | có | có | có |

Tầng entity + repository + mapper: 125/138 (90.6%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 8/8 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Inpatient → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 6/6 (100.0%).
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 6/6 (100.0%).
- Lớp IT đa luồng của module: `AdmissionBoardingLockIT`, `AdmissionLockIT`, `AdmissionObservationLockIT`, `AdmissionOrderLockIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 10/10 (100.0%) (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 10/10 (100.0%).
- Endpoint có `@Operation` (Swagger, convention 10): 10/10 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 218/218 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): không có.
- Test chậm nhất: `AdmissionObservationLockIT.recordingProceedsOnceTheLockHolderCommitsWithoutChange` 1.9 s; `AdmissionBoardingLockIT.endDeceasedWaitsForTheAdmissionToCommitThenIsRefusedAndOpensNoOrder` 1.9 s; `AdmissionOrderLockIT.creatingAnOrderWaitsForTheAdmissionLockAndThenSeesTheDischargedAdmission` 1.8 s.

## 9. Nhận xét và việc nên làm

- Module mạnh nhất: 100 % endpoint, method ghi, FSM (`AdmissionFsmIT`, `AdmissionOrderFsmIT`), 4 lớp `*LockIT`, không chờ thời gian thực.
- Nợ D078–D082 vẫn mở; `AdmissionObservationNotices` còn 36 lệnh chưa chạy.
