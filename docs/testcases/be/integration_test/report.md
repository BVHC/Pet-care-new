# Integration test — module report (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 1 | 11 | 11 | 0 | 0 | 3 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) — · line toàn module 92.0% | **96.6%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST — · FSM có `*FsmIT` — | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp — · tầng entity/repository/mapper — · bảng có ca phá ràng buộc DB — | **—** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy — · đồng thời (vùng khóa —, endpoint ghi —) · endpoint ghi có ca tiêm lỗi / rollback — | **—** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 28.6% · endpoint có ca 400/404/409 42.9% · endpoint có `@Operation` 100.0% | **47.1%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 100.0% | **100.0%** |
| **Điểm tổng hợp** | | 0.20×96.6 + 0.20×100.0 + 0.20×0.0 + 0.15×0.0 + 0.15×47.1 + 0.10×100.0 | **86.7%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 7/7 (100.0%).
- Điểm nối liên module: implementation `*Api` — method public; listener —.
- Line toàn module khi chạy IT: 92.0% (92/100 dòng); branch 9/14 (64.3%).

| Tầng | Line | Branch |
|---|---|---|
| controller | 10/10 (100.0%) | n/a |
| dto | 13/15 (86.7%) | n/a |
| service | 69/75 (92.0%) | 9/14 (64.3%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| ReportService | service | 85.5% | 70 | 5/10 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC89 | 100% |

## 5. Data Persistence & Integrity

Tầng entity + repository + mapper: — dòng chạy trong IT.

Module chỉ đọc bảng của module khác (không sở hữu bảng, không có method ghi): Data Persistence và Transaction không áp dụng.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: —.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: —.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: —.
- Lớp IT đa luồng của module: không có.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 2/7 (28.6%) (endpoint công khai không tính).
  - Chưa có: `GET /api/reports/lost-revenue`, `GET /api/reports/completed-services`, `GET /api/reports/no-show`, `GET /api/reports/revaccination-return`, `GET /api/reports/feedback`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 3/7 (42.9%).
  - Chưa có: `GET /api/reports/completed-services`, `GET /api/reports/no-show`, `GET /api/reports/revaccination-return`, `GET /api/reports/feedback`.
- Endpoint có `@Operation` (Swagger, convention 10): 7/7 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 11/11 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): không có.
- Test chậm nhất: `ReportControllerIT.branchManagerOtherBranchIs403` 1.5 s; `ReportControllerIT.stockAlertsAreNamedAndMarkExpired` 0.3 s; `ReportControllerIT.feedbackIsNamedAndNoShowAndRevaccinationAnswer` 0.3 s.

## 9. Nhận xét và việc nên làm

- 5/7 endpoint báo cáo chưa có ca 401/403 (`ReportControllerIT` chỉ thử role sai trên `revenue` và `stock-alerts`).
- 4/7 endpoint chưa có ca lỗi (khoảng ngày sai, chi nhánh ngoài phạm vi).
