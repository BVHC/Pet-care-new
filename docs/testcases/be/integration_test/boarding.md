# Integration test — module boarding (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 18 | 167 | 167 | 0 | 0 | 48 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 82.6% · line toàn module 93.5% | **92.8%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 98.5% · bảng có ca phá ràng buộc DB 0.0% | **79.6%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 25.0%) · endpoint ghi có ca tiêm lỗi / rollback 0.0% | **58.8%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 90.9% · endpoint có ca 400/404/409 100.0% · endpoint có `@Operation` 100.0% | **95.5%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 88.9% | **97.8%** |
| **Điểm tổng hợp** | | 0.20×92.8 + 0.20×100.0 + 0.20×79.6 + 0.15×58.8 + 0.15×95.5 + 0.10×97.8 | **87.4%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 22/22 (100.0%).
- Điểm nối liên module: implementation `*Api` 16/19 (84.2%) method public; listener 3/4 (75.0%).
  - Chưa chạy: `BoardingQueryService.findActiveStayDetailsByCustomer`, `BoardingQueryService.countActiveStaysByBranch`, `BoardingQueryService.countBookedByBranch`, `BoardingCustomerMergedListener.on`.
- Line toàn module khi chạy IT: 93.5% (1482/1585 dòng); branch 460/544 (84.6%).

| Tầng | Line | Branch |
|---|---|---|
| api | 0/4 (0.0%) | n/a |
| controller | 37/37 (100.0%) | n/a |
| dto | 23/23 (100.0%) | n/a |
| entity | 98/98 (100.0%) | 2/2 (100.0%) |
| exception | 4/4 (100.0%) | n/a |
| fsm | 14/14 (100.0%) | n/a |
| job | 100/125 (80.0%) | 20/28 (71.4%) |
| listener | 22/29 (75.9%) | 2/4 (50.0%) |
| repository | 36/38 (94.7%) | 18/20 (90.0%) |
| service | 1148/1213 (94.6%) | 418/490 (85.3%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| BoardingQueryService | service | 81.2% | 100 | 11/19 |
| BoardingOverdueJob | job | 77.9% | 76 | 14/20 |
| BoardingNoShowJob | job | 72.7% | 67 | 6/8 |
| BoardingBookingService | service | 88.8% | 61 | 49/57 |
| BoardingOverdueNotices | service | 86.7% | 60 | 13/16 |
| BoardingCheckInService | service | 92.6% | 54 | 45/48 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC54 | 100% |
| UC55 | 100% |
| UC57 | 100% |
| UC58 | 100% |
| UC59 | 100% |
| UC60 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| BoardingNoShowJob | ST05 | có |
| BoardingOverdueJob | ST15 | có |

FSM: `BoardingBooking` → `BoardingBookingFsmIT`, `Kennel` → `KennelFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `boarding_bookings` | có | — | — |
| `boarding_check_ins` | có | — | — |
| `care_log_addenda` | có | — | — |
| `care_logs` | có | — | — |
| `kennels` | có | — | — |

Tầng entity + repository + mapper: 134/136 (98.5%) dòng chạy trong IT.

Ràng buộc chống chồng lịch lưu trú của cùng một thú được kiểm ở `SchemaMigrationIT.boardingBookingsRejectOverlappingStayOfSamePet` (helper `booking(...)`, nên bộ quét không tính vào cột "ca phá ràng buộc").

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 26/26 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Boarding → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 4/16 (25.0%).
  - Chưa có: `POST /api/boarding-bookings/{}/extend`, `POST /api/boarding-bookings/{}/cancel`, `POST /api/boarding-bookings/{}/check-in`, `POST /api/boarding-bookings/{}/cancel-no-kennel`, `POST /api/boarding-bookings/{}/care-logs`, `PATCH /api/care-logs/{}`, `POST /api/care-logs/{}/addenda`, `POST /api/kennels`, `PATCH /api/kennels/{}`, `DELETE /api/kennels/{}`, `POST /api/kennels/{}/start-maintenance`, `POST /api/kennels/{}/end-maintenance`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 0/16 (0.0%).
- Lớp IT đa luồng của module: `BoardingBookingIT`, `BoardingCheckoutIT`, `BoardingNoShowIT`, `BoardingOverdueIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 20/22 (90.9%) (endpoint công khai không tính).
  - Chưa có: `POST /api/kennels/{}/start-maintenance`, `POST /api/kennels/{}/end-maintenance`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 22/22 (100.0%).
- Endpoint có `@Operation` (Swagger, convention 10): 22/22 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 167/167 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `BoardingBookingIT`, `BoardingCheckoutIT`.
- Test chậm nhất: `BoardingStayFlowIT.boardingStayFromBookingToHandOver` 1.4 s; `BoardingNoShowIT.scanUsesThePartialIndexOnRealisticData` 1.3 s; `BoardingOverdueIT.scanUsesThePartialIndexOnRealisticData` 1.3 s.

## 9. Nhận xét và việc nên làm

- Không endpoint ghi nào có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow`) để chứng minh rollback: nên thêm cho check-in, check-out (đơn `BOARDING` phải `PAID`) và gia hạn.
- Chỉ 4/16 endpoint ghi có IT đa luồng; thiếu gia hạn, hủy, check-in, nhật ký chăm sóc (thứ tự khóa `pets → branches → booking`).
- `POST /api/kennels/{id}/start-maintenance`, `end-maintenance` chưa có ca 401/403.
- 3 method của `BoardingQueryService` dành cho vòng đời chi nhánh / gộp khách và `BoardingCustomerMergedListener` chưa chạy (luồng gọi chưa có IT).
