# Unit test — module sales (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 899 | 899 | 0 | 0 | 0 | 40 | 4.0 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 85.6% |
| Branch Coverage (tầng nghiệp vụ) | 85.6% |
| Edge Case Coverage (chỉ báo) | 91.3% |
| Business Rule Coverage (mã BR có unit test) | 77.3% |
| Test Reliability (test pass) | 100.00% (899/899), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **85.7%** = 0,20×85.6 + 0,20×85.6 + 0,30×77.3 + 0,20×91.3 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 94.1% | 0.0% | 0/2 | 96.4% | 94.1% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 86.4% | 100.0% | 8/8 | 76.7% | 86.4% |
| entity | 100.0% | 100.0% | 6/6 | 100.0% | 100.0% |
| exception | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 90.9% | 85.7% | 12/14 | 95.2% | 71.4% |
| listener | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| mapper | 97.4% | 43.8% | 7/16 | 96.5% | 100.0% |
| repository | 6.2% | 0.0% | 0/32 | 18.8% | 24.0% |
| service | 85.9% | 85.6% | 356/416 | 84.7% | 76.1% |
| **Cả module** | 80.6% | 78.7% | 389/494 | 79.7% | 71.4% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| CashierShiftAssembler | service | 0.0% | 147 | 0/8 |
| PaymentAssembler | service | 0.0% | 112 | 0/6 |
| OnlineSalesOrderService | service | 62.6% | 108 | 29/48 |
| OrderQueryService | service | 42.3% | 101 | 9/14 |
| OrderAssembler | service | 0.0% | 65 | - |
| BoardingOrderService | service | 67.8% | 64 | 6/10 |

## 4. Business Rule coverage

Mã rule của module: BH, TG. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 22 |
| Có unit test nhắc tới | 17 (77.3%) |
| Chỉ IT nhắc tới | 3 |
| Có trong code `main` nhưng không test nào nhắc | 2 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

- Chỉ IT: BR-BH-10, BR-BH-12, BR-TG-09
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-BH-06, BR-TG-08

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 899 lượt chạy) | 292 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 575 (1.97 / test) |
| `@ParameterizedTest` | 8 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 341 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 115 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 62 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (17 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `CashierShiftAutoCloseServiceTest.shiftIsStillClosedWhenNobodyCanBeNotified` 0.3 s; `CashierShiftCloseServiceTest.missingShiftIs404` 0.3 s; `OrderCancellationServiceTest.oneTransactionWithoutNoRollbackFor` 0.3 s.

## 7. Nhận xét và việc nên làm

- Phủ tốt ở lõi: line 80,6 %, nhánh 78,7 %, 899 test (suite lớn thứ hai). Điểm trũng: `OrderQueryService` 42 % (9/14), `OnlineSalesOrderService` 63 % (29/48), hai lớp assembler (`CashierShiftAssembler`, `PaymentAssembler`) 0 % — chỉ là ánh xạ.
- BR-BH/TG: 17/22 mã có unit test, 3 chỉ ở IT, 2 chưa test nào nhắc.
