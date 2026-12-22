# Integration test — module branch (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 7 | 69 | 69 | 0 | 0 | 11 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 84.0% · điểm nối liên module (`*Api` impl + listener) 100.0% · line toàn module 78.2% | **87.1%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 83.3% · job ST — · FSM có `*FsmIT` 100.0% | **88.9%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 78.1% · bảng có ca phá ràng buộc DB 0.0% | **73.4%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 80.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 80.0%) · endpoint ghi có ca tiêm lỗi / rollback 53.3% | **75.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 60.9% · endpoint có ca 400/404/409 72.0% · endpoint có `@Operation` 8.0% | **53.6%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 57.1% | **91.4%** |
| **Điểm tổng hợp** | | 0.20×87.1 + 0.20×88.9 + 0.20×73.4 + 0.15×75.0 + 0.15×53.6 + 0.10×91.4 | **78.3%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 21/25 (84.0%).
  - Chưa IT nào chạy tới: `GET /api/branches/{}/closure-impact`, `POST /api/branches/{}/suspend`, `POST /api/branches/{}/resume`, `POST /api/branches/{}/close`.
- Điểm nối liên module: implementation `*Api` 15/15 (100.0%) method public; listener —.
- Line toàn module khi chạy IT: 78.2% (629/804 dòng); branch 191/290 (65.9%).

| Tầng | Line | Branch |
|---|---|---|
| api | 1/1 (100.0%) | n/a |
| controller | 40/44 (90.9%) | n/a |
| dto | 19/24 (79.2%) | 0/4 (0.0%) |
| entity | 50/64 (78.1%) | n/a |
| fsm | 6/6 (100.0%) | n/a |
| mapper | — | n/a |
| repository | — | n/a |
| schedule | 39/44 (88.6%) | 30/38 (78.9%) |
| service | 474/621 (76.3%) | 161/248 (64.9%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| BranchLifecycleService | service | 7.2% | 738 | 0/70 |
| BranchService | service | 90.5% | 31 | 29/34 |
| QuotaService | service | 94.5% | 21 | 12/12 |
| HolidayService | service | 93.4% | 20 | 18/22 |
| OpeningHoursService | service | 93.3% | 20 | 20/22 |
| OpeningHoursMapping | service | 95.9% | 14 | 41/44 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC12 | 100% |
| UC13 | 0% |
| UC14 | 100% |
| UC15 | 100% |
| UC33 | 100% |
| UC42 | 100% |

FSM: `Branch` → `BranchFsmIT`.

UC13 (tạm ngưng / mở lại / đóng chi nhánh, `branchlife-v1`) đã có mã (`BranchLifecycleService`, commit `d964e916` ngày 10/12) nhưng chưa IT nào chạy tới.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `branch_quota_defaults` | có | — | — |
| `branch_services` | có | — | — |
| `branches` | có | có | — |
| `holidays` | có | — | — |
| `opening_hours` | có | — | — |
| `slot_quotas` | có | có | — |

Tầng entity + repository + mapper: 50/64 (78.1%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 12/15 (80.0%).
  - Chưa chạy: `BranchLifecycleService.closeBranch`, `BranchLifecycleService.suspendBranch`, `BranchLifecycleService.resumeBranch`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Branch / catalog edits (branch) → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 12/15 (80.0%).
  - Chưa có: `POST /api/branches/{}/suspend`, `POST /api/branches/{}/resume`, `POST /api/branches/{}/close`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 8/15 (53.3%).
- Lớp IT đa luồng của module: `BranchAdminIT`, `BranchBookingLockIT`, `BranchFsmIT`, `BranchSettingsIT`, `BranchStaffLockIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 14/23 (60.9%) (endpoint công khai không tính).
  - Chưa có: `GET /api/branches/{}/closure-impact`, `POST /api/branches/{}/suspend`, `POST /api/branches/{}/resume`, `POST /api/branches/{}/close`, `POST /api/branches/{}/opening-hours/impact`, `POST /api/branches/{}/holidays/impact`, `DELETE /api/branches/{}/holidays/{}`, `PUT /api/branches/{}/services/{}`, `PUT /api/branches/{}/quota-defaults/{}`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 18/25 (72.0%).
  - Chưa có: `GET /api/branches/{}/closure-impact`, `POST /api/branches/{}/suspend`, `POST /api/branches/{}/resume`, `POST /api/branches/{}/close`, `POST /api/branches/{}/opening-hours/impact`, `POST /api/branches/{}/holidays/impact`, `GET /api/public/branches`.
- Endpoint có `@Operation` (Swagger, convention 10): 2/25 (8.0%).
  - Thiếu: `GET /api/branches`, `POST /api/branches`, `GET /api/branches/{}`, `PATCH /api/branches/{}`, `POST /api/branches/{}/activate`, `GET /api/branches/{}/closure-impact`, `POST /api/branches/{}/suspend`, `POST /api/branches/{}/resume`, `POST /api/branches/{}/close`, `GET /api/branches/{}/opening-hours`, `POST /api/branches/{}/opening-hours/impact`, `PUT /api/branches/{}/opening-hours`, `GET /api/branches/{}/holidays`, `POST /api/branches/{}/holidays/impact`, `POST /api/branches/{}/holidays`, `DELETE /api/branches/{}/holidays/{}`, `GET /api/branches/{}/services`, `PUT /api/branches/{}/services/{}`, `GET /api/branches/{}/quota-defaults`, `PUT /api/branches/{}/quota-defaults/{}`, `GET /api/branches/{}/slot-quotas`, `PUT /api/branches/{}/slot-quotas`, `DELETE /api/branches/{}/slot-quotas/{}`.

## 8. Test Reliability

- Pass lần đầu: 69/69 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `BranchBookingLockIT`, `BranchFsmIT`, `BranchStaffLockIT`.
- Test chậm nhất: `BranchAdminIT.effectiveDateMustBeTomorrowOrLaterForAnActiveBranch_BR_CN_04` 1.1 s; `BranchSettingsIT.slotQuotaLifecycle_BR_LH_03` 0.4 s; `BranchFsmIT.activatingAnActiveBranchIs409AndWritesNothing` 0.4 s.

## 9. Nhận xét và việc nên làm

- **Vòng đời chi nhánh chưa có IT**: `GET /closure-impact`, `POST /suspend`, `/resume`, `/close` (`BranchLifecycleService`, 738 lệnh chưa chạy). Luồng này phát hệ quả sang lịch hẹn, lưu trú, care task, ca thu ngân, nên cần IT chuỗi trong một transaction (nguyên tắc 6) + IT đa luồng với đặt lịch (`BranchApi.lockForBooking`).
- Swagger: chỉ 2/25 endpoint có `@Operation` (nợ D026 vẫn mở).
- 9 endpoint chưa có ca 401/403, gồm `DELETE /holidays/{id}`, `PUT /services/{id}`, `PUT /quota-defaults/{id}` và hai endpoint `.../impact`.
- 3/7 lớp IT có chờ thời gian thực.
