# Integration test — module shop (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 7 | 102 | 102 | 0 | 0 | 44 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 94.7% · điểm nối liên module (`*Api` impl + listener) 50.0% · line toàn module 81.9% | **77.5%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 96.9% · job ST 100.0% · FSM có `*FsmIT` 0.0% | **73.4%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 92.9% · bảng có ca phá ràng buộc DB 0.0% | **77.9%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 89.5% · đồng thời (vùng khóa 100.0%, endpoint ghi 91.7%) · endpoint ghi có ca tiêm lỗi / rollback 0.0% | **64.5%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 84.2% · endpoint có ca 400/404/409 78.9% · endpoint có `@Operation` 100.0% | **85.8%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 85.7% | **97.1%** |
| **Điểm tổng hợp** | | 0.20×77.5 + 0.20×73.4 + 0.20×77.9 + 0.15×64.5 + 0.15×85.8 + 0.10×97.1 | **78.0%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 18/19 (94.7%).
  - Chưa IT nào chạy tới: `POST /api/online-orders/{}/confirm-transfer`.
- Điểm nối liên module: implementation `*Api` 4/7 (57.1%) method public; listener 0/1 (0.0%).
  - Chưa chạy: `OnlineOrderPaymentService.markPaid`, `OnlineOrderQueryService.findRecentByCustomer`, `OnlineOrderQueryService.countUnfinishedByBranch`, `ShopCustomerMergedListener.on`.
- Line toàn module khi chạy IT: 81.9% (803/980 dòng); branch 157/236 (66.5%).

| Tầng | Line | Branch |
|---|---|---|
| api | 7/8 (87.5%) | n/a |
| controller | 31/32 (96.9%) | n/a |
| dto | 15/17 (88.2%) | n/a |
| entity | 65/70 (92.9%) | n/a |
| fsm | 9/10 (90.0%) | n/a |
| job | 90/104 (86.5%) | 12/16 (75.0%) |
| listener | 4/44 (9.1%) | 0/14 (0.0%) |
| mapper | — | n/a |
| repository | — | n/a |
| service | 582/695 (83.7%) | 145/206 (70.4%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| OnlineOrderPaymentService | service | 46.0% | 227 | 10/22 |
| OnlineOrderFulfillmentService | service | 77.0% | 202 | 23/34 |
| ShopCustomerMergedListener | listener | 4.6% | 188 | 0/14 |
| OnlineOrderNotices | service | 71.6% | 105 | 4/12 |
| OnlineOrderQueryService | service | 6.9% | 81 | 0/8 |
| OnlineOrderService | service | 94.3% | 51 | 44/54 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC61 | 100% |
| UC62 | 100% |
| UC64 | 100% |
| UC65 | 88% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| OnlineOrderAutoConfirmJob | ST12 | có |
| OnlineOrderPaymentExpiryJob | ST10 | có |

FSM: `OnlineOrder` → **không có `*FsmIT`**.

FSM `OnlineOrder` (#14, ADR-0163) không có `OnlineOrderFsmIT`; `OnlineOrderFulfillmentIT.everyTransitionFromAnyOtherStateIs409AndChangesNothing` kiểm 5 thao tác của nhân viên trên 8 trạng thái, nhưng không phủ chuyển trạng thái do callback thanh toán, job ST10 / ST12 và hủy.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `cart_items` | có | — | — |
| `carts` | có | — | — |
| `online_orders` | có | — | — |

Tầng entity + repository + mapper: 65/70 (92.9%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 17/19 (89.5%).
  - Chưa chạy: `OnlineOrderFulfillmentService.confirmTransfer`, `OnlineOrderPaymentService.markPaid`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Online order → có IT đa luồng; Online order writes → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 11/12 (91.7%).
  - Chưa có: `POST /api/online-orders/{}/confirm-transfer`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 0/12 (0.0%).
- Lớp IT đa luồng của module: `CartIT`, `MyOnlineOrderIT`, `OnlineOrderFulfillmentIT`, `OnlineOrderPlaceIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 16/19 (84.2%) (endpoint công khai không tính).
  - Chưa có: `POST /api/online-orders/{}/confirm-transfer`, `POST /api/online-orders/{}/ship`, `POST /api/online-orders/{}/fail-delivery`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 15/19 (78.9%).
  - Chưa có: `GET /api/me/cart`, `DELETE /api/me/cart`, `GET /api/me/online-orders/fulfillment-branches`, `POST /api/online-orders/{}/confirm-transfer`.
- Endpoint có `@Operation` (Swagger, convention 10): 19/19 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 102/102 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `CartIT`.
- Test chậm nhất: `CartIT.hiddenLinesDoNotCountTowardsTheThirtyLineLimit` 2.2 s; `CartIT.twoConcurrentPutsOfDifferentNewProductsAt29LinesLetExactlyOneIn` 2.1 s; `CartIT.thirtyLinesAreAllowedTheThirtyFirstIsBrBh07AndAnExistingLineCanStillBeUpdated` 1.7 s.

## 9. Nhận xét và việc nên làm

- Thêm `OnlineOrderFsmIT` với bản sao độc lập bảng chuyển trạng thái (luật CLAUDE.md: mỗi FSM một `*FsmIT`).
- `POST /api/online-orders/{id}/confirm-transfer` (xác nhận chuyển khoản VietQR, ADR-0175) và `OnlineOrderPaymentService.markPaid` chưa có IT.
- Không endpoint ghi nào có IT tiêm lỗi.
- `ShopCustomerMergedListener` (188 lệnh) chưa chạy.
