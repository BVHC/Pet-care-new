# Integration test — module visit (BE-1)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 40 | 529 | 528 | 1 | 0 | 226 s |

`VisitContractEnumIT` đỏ vì `/v3/api-docs` trả 500 — nguyên nhân ở module content (`MyArticleController#withdraw`), không phải visit.

Test đỏ:

- `VisitContractEnumIT.enumValuesOfTheVisitResponseEqualTheContract`: expected: 200 OK

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 89.3% · line toàn module 94.7% | **95.2%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 95.5% · bảng có ca phá ràng buộc DB 16.7% | **82.0%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 100.0%) · endpoint ghi có ca tiêm lỗi / rollback 66.7% | **90.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 100.0% · endpoint có ca 400/404/409 100.0% · endpoint có `@Operation` 100.0% | **100.0%** |
| Test Reliability | 10 % | test pass lần đầu 99.8% · lớp IT không chờ thời gian thực 70.0% | **93.8%** |
| **Điểm tổng hợp** | | 0.20×95.2 + 0.20×100.0 + 0.20×82.0 + 0.15×90.0 + 0.15×100.0 + 0.10×93.8 | **93.3%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 21/21 (100.0%).
- Điểm nối liên module: implementation `*Api` 22/24 (91.7%) method public; listener 3/4 (75.0%).
  - Chưa chạy: `VaccinationQueryService.findByStockLot`, `VisitQueryService.countOpenByBranch`, `VisitCustomerMergedListener.on`.
- Line toàn module khi chạy IT: 94.7% (1817/1918 dòng); branch 572/662 (86.4%).

| Tầng | Line | Branch |
|---|---|---|
| api | 0/2 (0.0%) | n/a |
| controller | 47/47 (100.0%) | n/a |
| dto | 51/51 (100.0%) | 12/12 (100.0%) |
| entity | 135/143 (94.4%) | 26/44 (59.1%) |
| fsm | 6/6 (100.0%) | n/a |
| job | 137/158 (86.7%) | 23/33 (69.7%) |
| listener | 19/24 (79.2%) | n/a |
| mapper | — | n/a |
| repository | 34/34 (100.0%) | 1/2 (50.0%) |
| service | 1388/1453 (95.5%) | 510/571 (89.3%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| VaccineReminderService | service | 79.7% | 89 | 19/26 |
| FollowUpReminderService | service | 80.4% | 83 | 20/28 |
| FollowUpReminderJob | job | 81.7% | 48 | 8/11 |
| VaccineOverdueJob | job | 80.9% | 48 | 7/11 |
| VaccineReminderJob | job | 81.7% | 48 | 8/11 |
| MedicalRecordService | service | 93.9% | 40 | 34/34 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| ST06 | 100% |
| UC25 | 100% |
| UC44 | 100% |
| UC45 | 100% |
| UC46 | 100% |
| UC47 | 100% |
| UC48 | 100% |
| UC49 | 100% |
| UC52 | 100% |
| UC53 | 100% |
| UC67 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| FollowUpReminderJob | ST04 | có |
| VaccineOverdueJob | ST18 | có |
| VaccineReminderJob | ST04 | có |

FSM: `Visit` → `VisitFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `medical_record_addenda` | có | có | — |
| `medical_records` | có | có | có |
| `prescription_items` | có | có | — |
| `vaccinations` | có | có | — |
| `visit_assignments` | có | — | — |
| `visits` | có | có | — |

Tầng entity + repository + mapper: 169/177 (95.5%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 28/28 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Visit → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 15/15 (100.0%).
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 10/15 (66.7%).
- Lớp IT đa luồng của module: `FollowUpCancellationRaceIT`, `FollowUpReminderIT`, `MedicalRecordIT`, `PrescriptionIT`, `VaccinationDeleteIT`, `VaccinationRecordIT`, `VaccineOverdueIT`, `VaccineOverdueRaceIT`, `VaccineReminderIT`, `VaccineReminderRaceIT`, `VisitCheckInIT`, `VisitCompleteIT`, `VisitDispatchIT`, `VisitProgressIT`, `VisitQueueIT`, `VisitReassignIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 21/21 (100.0%) (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 21/21 (100.0%).
- Endpoint có `@Operation` (Swagger, convention 10): 21/21 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 528/529 (99.8%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `FollowUpCancellationRaceIT`, `MedicalRecordIT`, `PrescriptionIT`, `VaccinationDeleteIT`, `VaccinationRecordIT`, `VaccineOverdueRaceIT`, `VaccineReminderRaceIT`, `VisitCheckInIT`, `VisitCompleteIT`, `VisitDispatchIT`, `VisitProgressIT`, `VisitReassignIT`.
- Test chậm nhất: `VisitQueueIndexIT.queueQueriesUseTheirIndexesOnRealisticData` 10.9 s; `VisitQueueIndexIT.byDateUsesTheIndexWithAGenericPlan` 10.2 s; `VaccineReminderIT.outboxRowsRenderWithTheV22TemplatesThroughSt20` 5.4 s.

## 9. Nhận xét và việc nên làm

- Không cần sửa visit cho test đỏ; sửa ở content.
- `VisitCustomerMergedListener`, `VisitQueryService.countOpenByBranch`, `VaccinationQueryService.findByStockLot` chưa chạy (luồng gọi chưa có IT).
- 12/40 lớp IT có chờ thời gian thực; `ReminderScanIndexIT` vẫn là flaky đã biết (lần này xanh).
- Điểm mạnh: mọi endpoint có ca 401/403 và ca lỗi; mọi endpoint ghi có IT đa luồng; các chuỗi Visit#1, #5, #6, tiêm / xóa tiêm đều có IT.
