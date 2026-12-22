# Unit test — module inventory (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 135 | 135 | 0 | 0 | 0 | 17 | 0.9 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 90.1% |
| Branch Coverage (tầng nghiệp vụ) | 84.6% |
| Edge Case Coverage (chỉ báo) | 90.8% |
| Business Rule Coverage (mã BR có unit test) | 61.5% |
| Test Reliability (test pass) | 100.00% (135/135), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **81.6%** = 0,20×90.1 + 0,20×84.6 + 0,30×61.5 + 0,20×90.8 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 88.2% | n/a | 0/0 | 97.5% | 88.2% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 79.4% | 68.8% | 11/16 | 68.6% | 76.9% |
| entity | 100.0% | 100.0% | 4/4 | 100.0% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 90.7% | 100.0% | 6/6 | 95.5% | 71.4% |
| mapper | 11.5% | 2.5% | 1/40 | 11.1% | 22.2% |
| repository | 12.3% | 18.3% | 15/82 | 16.2% | 17.2% |
| service | 89.9% | 84.3% | 214/254 | 86.8% | 78.6% |
| **Cả module** | 63.6% | 62.4% | 251/402 | 64.2% | 56.9% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| StockIssueService | service | 77.7% | 195 | 32/40 |
| SupplierService | service | 54.5% | 95 | 6/14 |
| StockAdjustmentService | service | 87.1% | 79 | 17/22 |
| StockQueryService | service | 42.0% | 65 | - |
| StockReceiptService | service | 96.2% | 36 | 50/54 |
| InventoryService | service | 84.4% | 29 | 4/10 |

## 4. Business Rule coverage

Mã rule của module: KO. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 13 |
| Có unit test nhắc tới | 8 (61.5%) |
| Chỉ IT nhắc tới | 2 |
| Có trong code `main` nhưng không test nào nhắc | 2 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 1 |

- Chỉ IT: BR-KO-10, BR-KO-12
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-KO-08, BR-KO-09
- Không dấu vết trong code: BR-KO-11 — có thể là rule đã bỏ, rule thuần giao diện/vận hành hoặc chưa cài — cần đối chiếu `docs/02`.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 135 lượt chạy) | 118 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 192 (1.63 / test) |
| `@ParameterizedTest` | 2 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 271 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 35 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 40 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (8 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `InventoryQueryRepositoryTest.itemMapperFlagsFromTheExpiredAndNearestColumns` 0.2 s; `StockAdjustmentServiceTest.duplicateLotIsRejectedByTheRequestValidation` 0.1 s; `StockAdjustmentServiceTest.decreaseToZeroIsAllowed` 0.0 s.

## 7. Nhận xét và việc nên làm

- **Đã bổ sung (21/12):** `StockReceiptServiceTest` (19 test), `StockAdjustmentServiceTest` (15), `StockQueryServiceTest` (4) và 4 kịch bản mới + nhãn BR cho `LotTraceServiceTest`: từ 93 lên 135 test, line nghiệp vụ 54,8 % → 90,1 %, nhánh 51,2 % → 84,6 %, BR 4/13 → 8/13. `StockReceiptService` 0 % → 96 % (50/54 nhánh), `StockAdjustmentService` 0 % → 87 % (17/22).
- Kịch bản chính đã có: nhà cung cấp ngừng hoạt động (BR-KO-02, cả lúc tạo lẫn lúc xác nhận), ngày nhập tương lai / hôm nay (BR-KO-03), số lô và hạn dùng theo `tracksExpiry` với lỗi gộp theo dòng (BR-KO-04), điều chỉnh lý do OTHER thiếu ghi chú và giảm quá tồn liệt kê đủ lô (BR-KO-06), hủy phiếu nhập trả đúng tồn + audit, ngày "hôm nay" theo giờ Việt Nam cho tồn công khai (BR-CK-03), truy vết lô với mọi loại biến động và tra thú theo lô 100 id (BR-KO-13). Thứ tự khóa → kiểm → ghi kiểm bằng `InOrder`.
- Còn thiếu: BR-KO-08, 09 (chuyển kho — T74 chưa xây, `StockApi` còn placeholder); BR-KO-10, 12 chỉ ở IT; BR-KO-11 không có dấu vết trong code. `SupplierService` 55 % (6/14 nhánh), `StockQueryService` 42 % lệnh (các hàm đọc tồn toàn chuỗi chưa gọi).
