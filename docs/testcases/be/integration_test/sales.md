# Integration test — module sales (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 20 | 204 | 204 | 0 | 0 | 44 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 88.9% · line toàn module 94.2% | **94.9%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 96.1% · bảng có ca phá ràng buộc DB 0.0% | **78.8%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 78.6%) · endpoint ghi có ca tiêm lỗi / rollback 28.6% | **75.4%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 95.2% · endpoint có ca 400/404/409 95.2% · endpoint có `@Operation` 100.0% | **96.2%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 95.0% | **99.0%** |
| **Điểm tổng hợp** | | 0.20×94.9 + 0.20×100.0 + 0.20×78.8 + 0.15×75.4 + 0.15×96.2 + 0.10×99.0 | **90.4%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 21/21 (100.0%).
- Điểm nối liên module: implementation `*Api` 32/35 (91.4%) method public; listener 0/1 (0.0%).
  - Chưa chạy: `CashierShiftLookupService.hasOpenShift`, `CashierShiftLookupService.countOpenShifts`, `OrderQueryService.countOpenByBranch`, `SalesCustomerMergedListener.on`.
- Line toàn module khi chạy IT: 94.2% (1311/1392 dòng); branch 407/478 (85.1%).

| Tầng | Line | Branch |
|---|---|---|
| api | 1/6 (16.7%) | 0/2 (0.0%) |
| controller | 39/39 (100.0%) | n/a |
| dto | 21/21 (100.0%) | 5/8 (62.5%) |
| entity | 157/163 (96.3%) | 5/6 (83.3%) |
| exception | 7/7 (100.0%) | n/a |
| fsm | 11/12 (91.7%) | n/a |
| job | 82/99 (82.8%) | 10/14 (71.4%) |
| listener | 4/11 (36.4%) | n/a |
| mapper | — | n/a |
| repository | 88/92 (95.7%) | 28/32 (87.5%) |
| service | 901/942 (95.6%) | 359/416 (86.3%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| VisitOrderService | service | 85.0% | 80 | 14/20 |
| PendingOrderDigestJob | job | 72.4% | 63 | 3/4 |
| CashierShiftAutoCloseJob | job | 81.4% | 47 | 7/10 |
| OnlineSalesOrderService | service | 86.5% | 39 | 35/48 |
| CashierShiftAutoCloseService | service | 88.7% | 32 | 12/14 |
| SalesCustomerMergedListener | listener | 22.5% | 31 | 0/0 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| ST06 | 100% |
| ST13 | 100% |
| UC59 | 100% |
| UC66 | 100% |
| UC67 | 100% |
| UC70 | 100% |
| UC71 | 100% |
| UC72 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| CashierShiftAutoCloseJob | ST13 | có |
| PendingOrderDigestJob | ST13 | có |

FSM: `CashierShift` → `CashierShiftFsmIT`, `Order` → `OrderFsmIT`.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `cashier_shifts` | có | — | — |
| `order_lines` | có | — | — |
| `orders` | có | — | — |
| `payments` | có | — | — |

Tầng entity + repository + mapper: 245/255 (96.1%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 35/35 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Sales → có IT đa luồng; Cashier → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 11/14 (78.6%).
  - Chưa có: `POST /api/orders`, `POST /api/orders/{}/cancel`, `POST /api/orders/{}/cancel-unpaid`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 4/14 (28.6%).
- Lớp IT đa luồng của module: `CashierShiftAutoCloseIT`, `CashierShiftIT`, `CashierShiftLookupIT`, `OrderLineIT`, `PaymentIT`, `VisitOrderApiIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 20/21 (95.2%) (endpoint công khai không tính).
  - Chưa có: `POST /api/orders/{}/cancel`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 20/21 (95.2%).
  - Chưa có: `GET /api/me/cashier-shift`.
- Endpoint có `@Operation` (Swagger, convention 10): 21/21 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 204/204 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `CashierShiftIT`.
- Test chậm nhất: `PaymentIT.crossProductCombinedPaymentsDoNotDeadlock` 1.3 s; `CashierShiftAutoCloseIT.holidayDeclaredAfterOpeningClosesAtMidnightOfTheNextDay` 1.3 s; `RetailSaleFlowIT.retailSaleFromReceiptToReconciledShift` 1.1 s.

## 9. Nhận xét và việc nên làm

- `POST /api/orders/{id}/cancel` chưa có ca 401/403.
- Chỉ 4/14 endpoint ghi có IT tiêm lỗi; thu tiền (Order#8: FEFO + payment trong ca) đã có, nên thêm cho hủy đơn.
- `CashierShiftLookupService.hasOpenShift`, `countOpenShifts`, `OrderQueryService.countOpenByBranch` (vòng đời chi nhánh) và `SalesCustomerMergedListener` chưa chạy.
