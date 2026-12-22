# Unit test — module fees (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 13 | 13 | 0 | 0 | 0 | 1 | 0.0 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 97.0% |
| Branch Coverage (tầng nghiệp vụ) | 100.0% |
| Edge Case Coverage (chỉ báo) | 90.8% |
| Business Rule Coverage (mã BR có unit test) | không có mã BR riêng |
| Test Reliability (test pass) | 100.00% (13/13), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **96.5%** = không có BR: chia lại trọng số 20/20/20/10 trên 70 → 0,286×97.0 + 0,286×100.0 + 0,286×90.8 + 0,143×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| mapper | 9.1% | 0.0% | 0/2 | 9.7% | 50.0% |
| service | 97.0% | 100.0% | 12/12 | 96.7% | 87.5% |
| **Cả module** | 69.2% | 85.7% | 12/14 | 80.6% | 68.8% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| ShippingFeeService | service | 96.7% | 6 | 12/12 |

## 4. Business Rule coverage

Module không có mã `BR-…` riêng: luật nằm ở ADR và đặc tả tầng 3 (`docs/08`, `docs/09`), hoặc dùng chung mã BR-BH/BR-TG/BR-LT của module khác. Không đo được BR coverage theo mã; xem phần Edge case và nhánh ở trên.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 13 lượt chạy) | 13 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 15 (1.15 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 3 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 4 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 0 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (1 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `ShippingFeeServiceTest.anIdenticalPutStillWritesAndAudits` 0.0 s; `ShippingFeeServiceTest.aMissingSeedRowIsAServerError` 0.0 s; `ShippingFeeServiceTest.belowTheThresholdPaysTheBaseFee` 0.0 s.

## 7. Nhận xét và việc nên làm

- Module nhỏ, 1 service (`ShippingFeeService`) phủ 96,7 % và đủ 12/12 nhánh. Các phần còn lại (controller, DTO) thuộc IT.
- Tier-3 #3–4 (định mức vật tư) chưa xây nên chưa có gì để test.
