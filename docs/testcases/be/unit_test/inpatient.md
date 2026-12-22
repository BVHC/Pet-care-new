# Unit test — module inpatient (BE-1)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 223 | 223 | 0 | 0 | 0 | 15 | 0.5 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 99.7% |
| Branch Coverage (tầng nghiệp vụ) | 99.0% |
| Edge Case Coverage (chỉ báo) | 99.4% |
| Business Rule Coverage (mã BR có unit test) | không có mã BR riêng |
| Test Reliability (test pass) | 100.00% (223/223), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **99.5%** = không có BR: chia lại trọng số 20/20/20/10 trên 70 → 0,286×99.7 + 0,286×99.0 + 0,286×99.4 + 0,143×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| entity | 100.0% | 98.8% | 85/86 | 99.7% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| mapper | 96.7% | 36.7% | 11/30 | 94.4% | 100.0% |
| service | 99.7% | 99.0% | 103/104 | 96.9% | 85.1% |
| **Cả module** | 95.8% | 90.5% | 199/220 | 94.3% | 82.4% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| AdmissionAdmitService | service | 94.4% | 28 | 38/38 |
| AdmissionDischargeService | service | 92.0% | 16 | 6/6 |
| AdmissionObservationNotices | service | 95.9% | 12 | 19/20 |
| AdmissionReadService | service | 99.0% | 4 | 8/8 |

## 4. Business Rule coverage

Module không có mã `BR-…` riêng: luật nằm ở ADR và đặc tả tầng 3 (`docs/08`, `docs/09`), hoặc dùng chung mã BR-BH/BR-TG/BR-LT của module khác. Không đo được BR coverage theo mã; xem phần Edge case và nhánh ở trên.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 223 lượt chạy) | 173 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 398 (2.30 / test) |
| `@ParameterizedTest` | 11 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 557 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 66 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 1 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (4 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `AdmissionObservationTest.anAbsurdExponentIsAnsweredQuicklyWithoutRoundingFirst` 0.0 s; `AdmissionOrderMapperTest.theDtosHaveExactlyTheContractComponentsInContractOrder` 0.0 s; `AdmissionReadServiceTest.listOrdersOfAMissingAdmissionIs404AndAnotherBranchIs403WithoutReadingOrders` 0.0 s.

## 7. Nhận xét và việc nên làm

- Phủ cao nhất toàn dự án: line 95,8 %, nhánh 90,5 %; tầng service gần 99 % nhánh (`AdmissionAdmitService` 38/38, `AdmissionReadService` 8/8).
- Module không có mã `BR-…` riêng (luật nằm ở ADR-0149 §1–42) nên không đo được BR coverage theo mã; test bám theo FSM #24/#25 và các điều khoản ADR.
