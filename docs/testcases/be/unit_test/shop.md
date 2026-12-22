# Unit test — module shop (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 181 | 181 | 0 | 0 | 0 | 11 | 0.6 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 82.7% |
| Branch Coverage (tầng nghiệp vụ) | 79.2% |
| Edge Case Coverage (chỉ báo) | 87.5% |
| Business Rule Coverage (mã BR có unit test) | không có mã BR riêng |
| Test Reliability (test pass) | 100.00% (181/181), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **85.6%** = không có BR: chia lại trọng số 20/20/20/10 trên 70 → 0,286×82.7 + 0,286×79.2 + 0,286×87.5 + 0,143×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 91.7% | n/a | 0/0 | 98.6% | 83.3% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 94.1% | n/a | 0/0 | 97.6% | 92.3% |
| entity | 98.6% | n/a | 0/0 | 94.6% | 93.3% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 92.3% | 100.0% | 16/16 | 95.7% | 71.4% |
| listener | 0.0% | 0.0% | 0/14 | 0.0% | 0.0% |
| mapper | 96.9% | 40.0% | 12/30 | 94.8% | 100.0% |
| service | 86.2% | 83.0% | 171/206 | 85.0% | 81.2% |
| **Cả module** | 82.9% | 74.8% | 199/266 | 82.6% | 73.8% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| OnlineOrderNotices | service | 37.3% | 232 | 11/12 |
| ShopCustomerMergedListener | listener | 0.0% | 197 | 0/14 |
| MyOnlineOrderService | service | 79.0% | 100 | 15/18 |
| OnlineOrderQueryService | service | 0.0% | 87 | 0/8 |
| OnlineOrderPaymentService | service | 79.5% | 86 | 11/22 |
| OnlineOrderService | service | 95.7% | 38 | 48/54 |

## 4. Business Rule coverage

Module không có mã `BR-…` riêng: luật nằm ở ADR và đặc tả tầng 3 (`docs/08`, `docs/09`), hoặc dùng chung mã BR-BH/BR-TG/BR-LT của module khác. Không đo được BR coverage theo mã; xem phần Edge case và nhánh ở trên.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 181 lượt chạy) | 109 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 254 (2.33 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 104 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 96 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 49 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (9 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `OnlineOrderAutoConfirmServiceTest.findDueUsesTheCutoffFromTheConfiguredDays` 0.1 s; `CartServiceTest.hiddenLinesDoNotCountTowardsTheLimit` 0.0 s; `OnlineOrderServiceTest.quoteRejectsAnEmptyCartAndAShortBranch` 0.0 s.

## 7. Nhận xét và việc nên làm

- `ShopCustomerMergedListener` 0 % (197 lệnh, 14 nhánh), `OnlineOrderQueryService` 0 %, `OnlineOrderNotices` 37 %. `MyOnlineOrderService` 79 %.
- Test dày về phía lỗi (254 assert âm / 109 test, 96 `InOrder`) — đúng nhu cầu thứ tự kiểm tra/khóa của đơn online.
- Không có mã BR riêng (rule ở BH/TG và `docs/08`).
