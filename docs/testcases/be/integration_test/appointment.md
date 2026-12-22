# Integration test — module appointment (BE-1)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 26 | 394 | 394 | 0 | 0 | 102 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 89.5% · line toàn module 94.5% | **95.2%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 98.6% · bảng có ca phá ràng buộc DB 50.0% | **89.6%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 100.0%) · endpoint ghi có ca tiêm lỗi / rollback 100.0% | **100.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 100.0% · endpoint có ca 400/404/409 100.0% · endpoint có `@Operation` 100.0% | **100.0%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 65.4% | **93.1%** |
| **Điểm tổng hợp** | | 0.20×95.2 + 0.20×100.0 + 0.20×89.6 + 0.15×100.0 + 0.15×100.0 + 0.10×93.1 | **96.3%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 9/9 (100.0%).
- Điểm nối liên module: implementation `*Api` 14/15 (93.3%) method public; listener 3/4 (75.0%).
  - Chưa chạy: `AppointmentLookupService.countBookedByBranch`, `AppointmentCustomerMergedListener.on`.
- Line toàn module khi chạy IT: 94.5% (1057/1118 dòng); branch 356/407 (87.5%).

| Tầng | Line | Branch |
|---|---|---|
| api | 0/1 (0.0%) | n/a |
| controller | 20/20 (100.0%) | n/a |
| dto | 12/12 (100.0%) | 2/2 (100.0%) |
| entity | 57/58 (98.3%) | 1/2 (50.0%) |
| fsm | 6/6 (100.0%) | n/a |
| job | 86/100 (86.0%) | 12/18 (66.7%) |
| listener | 22/31 (71.0%) | 2/4 (50.0%) |
| mapper | 2/2 (100.0%) | n/a |
| repository | 12/12 (100.0%) | 2/2 (100.0%) |
| service | 840/876 (95.9%) | 337/379 (88.9%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| AppointmentReminderJob | job | 81.8% | 47 | 7/10 |
| NoShowJob | job | 81.6% | 45 | 5/8 |
| AppointmentCustomerMergedListener | listener | 22.5% | 31 | 0/0 |
| AppointmentChangeService | service | 95.2% | 27 | 52/55 |
| AppointmentReminderService | service | 85.1% | 26 | 11/15 |
| AppointmentResponder | service | 90.1% | 25 | 15/16 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC39 | 100% |
| UC40 | 100% |
| UC44 | 100% |
| UC58 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| AppointmentReminderJob | ST03 | có |
| NoShowJob | ST05 | có |

FSM: `Appointment` → `AppointmentFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `appointments` | có | có | có |
| `booking_restrictions` | có | có | — |

Tầng entity + repository + mapper: 71/72 (98.6%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 15/15 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Appointment writes → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 4/4 (100.0%).
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 4/4 (100.0%).
- Lớp IT đa luồng của module: `AppointmentCodeGeneratorIT`, `AppointmentLockIT`, `AppointmentQueryApiIT`, `AppointmentReminderIT`, `AppointmentVisitApiIT`, `BookAppointmentIT`, `BookingRestrictionIT`, `ClinicCancellationIT`, `NoShowFlowIT`, `NoShowIT`, `RescheduleCancelIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 9/9 (100.0%) (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 9/9 (100.0%).
- Endpoint có `@Operation` (Swagger, convention 10): 9/9 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 394/394 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `AppointmentLockIT`, `AppointmentQueryApiIT`, `AppointmentReminderIT`, `AppointmentVisitApiIT`, `BookAppointmentIT`, `BookingRestrictionIT`, `ClinicCancellationIT`, `NoShowFlowIT`, `RescheduleCancelIT`.
- Test chậm nhất: `AppointmentReminderIT.payloadMatchesTemplateRowsAndSt20DeliversIt` 5.5 s; `ClinicCancellationIT.holidayCancelsBookedOfThatDayAndNotifiesByChannel(CapturedOutput)` 5.4 s; `ClinicCancellationIT.cancellingManyAppointmentsUsesBatchedLookups` 3.3 s.

## 9. Nhận xét và việc nên làm

- `AppointmentCustomerMergedListener.on` và `AppointmentLookupService.countBookedByBranch` chưa từng chạy trong IT: hai điểm nối này phục vụ gộp khách (tier 3) và vòng đời chi nhánh, cả hai luồng gọi chúng đều chưa có IT (xem customer, branch).
- 9/26 lớp IT có `Thread.sleep` trong vòng chờ khóa (đợi transaction kia đứng chờ trong `pg_stat_activity`): đúng kỹ thuật nhưng nhạy với máy chậm; nên gom về một helper chờ có hạn mức chung.
- Điểm mạnh: 100 % endpoint, mọi method ghi và mọi endpoint ghi đều có IT đa luồng và IT tiêm lỗi; `AppointmentFsmIT` chạy trên bean thật.
