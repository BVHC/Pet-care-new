# Integration test — module inventory (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 12 | 134 | 134 | 0 | 0 | 20 s |

`Tier3Be2ContractWiringIT` (nhóm hệ thống) đỏ vì vẫn coi `StockQueryApi.sumQuantityByBranch` là placeholder trong khi `StockQueryService` đã cài bản thật (commit `d964e916`) — test cũ, cần bỏ dòng đó.

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 89.5% · điểm nối liên module (`*Api` impl + listener) 86.4% · line toàn module 78.8% | **85.3%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 85.7% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **92.9%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 79.7% · bảng có ca phá ràng buộc DB 0.0% | **73.9%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 95.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 88.9%) · endpoint ghi có ca tiêm lỗi / rollback 0.0% | **66.3%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 89.5% · endpoint có ca 400/404/409 89.5% · endpoint có `@Operation` 100.0% | **91.6%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 75.0% | **95.0%** |
| **Điểm tổng hợp** | | 0.20×85.3 + 0.20×92.9 + 0.20×73.9 + 0.15×66.3 + 0.15×91.6 + 0.10×95.0 | **83.6%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 17/19 (89.5%).
  - Chưa IT nào chạy tới: `GET /api/stock-lots`, `GET /api/stock-lots/{}/trace`.
- Điểm nối liên module: implementation `*Api` 19/22 (86.4%) method public; listener —.
  - Chưa chạy: `StockQueryService.findMovementsOfLot`, `StockQueryService.countInTransitTransfersByBranch`, `StockQueryService.countOpenStockCountsByBranch`.
- Line toàn module khi chạy IT: 78.8% (977/1240 dòng); branch 227/362 (62.7%).

| Tầng | Line | Branch |
|---|---|---|
| api | 2/8 (25.0%) | n/a |
| controller | 33/35 (94.3%) | n/a |
| dto | 22/34 (64.7%) | 11/16 (68.8%) |
| entity | 76/76 (100.0%) | 4/4 (100.0%) |
| fsm | 6/6 (100.0%) | n/a |
| job | 37/43 (86.0%) | 5/6 (83.3%) |
| mapper | — | n/a |
| repository | 226/303 (74.6%) | 57/82 (69.5%) |
| service | 575/735 (78.2%) | 150/254 (59.1%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| LotTraceService | service | 3.5% | 663 | 0/80 |
| StockIssueService | service | 95.2% | 42 | 34/40 |
| StockAlertDigestJob | job | 81.0% | 40 | 5/6 |
| StockReceiptService | service | 97.5% | 24 | 50/54 |
| StockAlertDigestService | service | 87.2% | 22 | 6/8 |
| StockQueryService | service | 83.9% | 18 | 0/0 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC48 | 100% |
| UC66 | 100% |
| UC73 | 100% |
| UC74 | 100% |
| UC75 | 100% |
| UC76 | 100% |
| UC79 | 0% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| StockAlertDigestJob | ST08 | có |

FSM: `StockReceipt` → `StockReceiptFsmIT`.

UC79 (`GET /api/stock-lots`, `GET /api/stock-lots/{id}/trace`, `LotTraceService`) chưa có IT.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `inventory_items` | có | — | — |
| `stock_adjustment_lines` | có | — | — |
| `stock_adjustments` | có | — | — |
| `stock_lots` | có | — | — |
| `stock_movements` | có | — | — |
| `stock_receipt_lines` | có | — | — |
| `stock_receipts` | có | — | — |
| `stock_reservations` | có | — | — |
| `suppliers` | có | — | — |

Tầng entity + repository + mapper: 302/379 (79.7%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 19/20 (95.0%).
  - Chưa chạy: `LotTraceService.traceLot`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Inventory → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 8/9 (88.9%).
  - Chưa có: `PUT /api/inventory/{}/min-quantity`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 0/9 (0.0%).
- Lớp IT đa luồng của module: `StockAdjustmentIT`, `StockApiIT`, `StockHeldReservationIT`, `StockReceiptIT`, `SupplierIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 17/19 (89.5%) (endpoint công khai không tính).
  - Chưa có: `GET /api/stock-lots`, `GET /api/stock-lots/{}/trace`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 17/19 (89.5%).
  - Chưa có: `GET /api/stock-lots`, `GET /api/stock-lots/{}/trace`.
- Endpoint có `@Operation` (Swagger, convention 10): 19/19 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 134/134 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `StockApiIT`, `StockHeldReservationIT`, `SupplierIT`.
- Test chậm nhất: `InventoryViewIT.hasStockAnywhereCountsExpiredLotsToo` 1.0 s; `StockApiIT.crossProductCombinedPaymentsDoNotDeadlock` 0.7 s; `StockApiIT.salesAndAdjustmentsTouchingLotsInOppositeOrderNeverDeadlock` 0.7 s.

## 9. Nhận xét và việc nên làm

- Thêm IT cho tra lô (UC79, `LotTraceService` 663 lệnh).
- Không endpoint ghi nào có IT tiêm lỗi: nên thêm cho nhập kho / điều chỉnh (một lỗi giữa `stock_lots` và `stock_movements` phải rollback cả hai, nguyên tắc 5).
- Sửa `Tier3Be2ContractWiringIT` theo bản thật của `sumQuantityByBranch` (luật T55: xóa placeholder + test khi bản thật có).
