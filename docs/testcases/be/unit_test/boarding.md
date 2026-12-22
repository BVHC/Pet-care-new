# Unit test — module boarding (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 153 | 153 | 0 | 0 | 0 | 17 | 2.1 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 53.0% |
| Branch Coverage (tầng nghiệp vụ) | 38.5% |
| Edge Case Coverage (chỉ báo) | 63.1% |
| Business Rule Coverage (mã BR có unit test) | 83.3% |
| Test Reliability (test pass) | 100.00% (153/153), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **65.9%** = 0,20×53.0 + 0,20×38.5 + 0,30×83.3 + 0,20×63.1 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 77.8% | n/a | 0/0 | 97.2% | 77.8% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 56.5% | n/a | 0/0 | 53.1% | 56.5% |
| entity | 88.8% | 100.0% | 2/2 | 92.4% | 84.0% |
| exception | 50.0% | n/a | 0/0 | 50.0% | 50.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 90.4% | 85.7% | 24/28 | 95.6% | 73.3% |
| listener | 0.0% | 0.0% | 0/4 | 0.0% | 0.0% |
| repository | 0.0% | 0.0% | 0/20 | 0.0% | 0.0% |
| service | 49.9% | 36.1% | 177/490 | 41.3% | 37.4% |
| **Cả module** | 52.9% | 37.3% | 203/544 | 46.4% | 41.6% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| BoardingQueryService | service | 9.4% | 482 | 2/19 |
| BoardingOverdueNotices | service | 0.9% | 448 | 0/16 |
| BoardingClinicCancellationNotices | service | 3.7% | 392 | 0/32 |
| KennelService | service | 37.0% | 370 | 11/42 |
| BoardingCheckInService | service | 50.4% | 360 | 22/48 |
| BoardingAssembler | service | 0.0% | 353 | 0/28 |

## 4. Business Rule coverage

Mã rule của module: LT. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 18 |
| Có unit test nhắc tới | 15 (83.3%) |
| Chỉ IT nhắc tới | 2 |
| Có trong code `main` nhưng không test nào nhắc | 1 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

- Chỉ IT: BR-LT-06, BR-LT-10
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-LT-07

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 153 lượt chạy) | 99 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 186 (1.88 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 86 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 56 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 321 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (11 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `BoardingCheckInServiceTest.missingVaccineWritesNothing` 0.4 s; `CareLogServiceTest.normalCreateNeverEnqueues` 0.4 s; `BoardingBookingServiceTest.deceasedPetIsBrKh05AndWritesNothing` 0.3 s.

## 7. Nhận xét và việc nên làm

- Module yếu nhất trong nhóm nghiệp vụ lớn: line 52,9 %, nhánh 37,3 %. `BoardingQueryService` 9 %, `BoardingOverdueNotices` 1 %, `BoardingClinicCancellationNotices` 4 %, `KennelService` 37 % (11/42 nhánh).
- Rủi ro nghiệp vụ: BR-LT liên quan sức chứa chuồng (kennel capacity) là điểm đã ghi TBD trong CLAUDE.md; `KennelService` chỉ phủ 37 % nhánh ở unit test.
- Test hiện có thiên về luồng chính: 99 test / 17 file, không có `@ParameterizedTest`.
