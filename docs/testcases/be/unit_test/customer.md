# Unit test — module customer (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 153 | 153 | 0 | 0 | 0 | 18 | 1.8 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 82.1% |
| Branch Coverage (tầng nghiệp vụ) | 73.9% |
| Edge Case Coverage (chỉ báo) | 84.3% |
| Business Rule Coverage (mã BR có unit test) | 71.4% |
| Test Reliability (test pass) | 100.00% (153/153), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **79.5%** = 0,20×82.1 + 0,20×73.9 + 0,30×71.4 + 0,20×84.3 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | 100.0% | 4/4 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 64.4% | 30.0% | 6/20 | 82.4% | 77.4% |
| entity | 95.4% | 68.8% | 22/32 | 91.0% | 100.0% |
| mapper | 73.9% | 40.5% | 17/42 | 73.3% | 73.3% |
| repository | 2.2% | 0.0% | 0/12 | 1.2% | 5.3% |
| service | 82.1% | 73.9% | 249/337 | 79.4% | 66.5% |
| **Cả module** | 75.9% | 66.7% | 298/447 | 75.1% | 62.4% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| CustomerSearchService | service | 0.0% | 200 | 0/10 |
| PetQueryService | service | 0.0% | 165 | 0/2 |
| CustomerMergeService | service | 85.7% | 112 | 46/80 |
| PetViews | service | 0.0% | 77 | 0/10 |
| PetAccess | service | 7.3% | 76 | 0/8 |
| PetService | service | 85.8% | 53 | 29/32 |

## 4. Business Rule coverage

Mã rule của module: KH. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 14 |
| Có unit test nhắc tới | 10 (71.4%) |
| Chỉ IT nhắc tới | 2 |
| Có trong code `main` nhưng không test nào nhắc | 2 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

- Chỉ IT: BR-KH-07, BR-KH-10
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-KH-12, BR-KH-13

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 153 lượt chạy) | 153 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 306 (2.00 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 532 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 62 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 88 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (9 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `CustomerMergeServiceTest.previewReturnsCountsDuplicateAddressesWarningsAndBlockers` 0.3 s; `PetLifecycleServiceTest.transferLocksAscendingEvenWhenTheNewOwnerHasTheLargerId` 0.2 s; `PetLifecycleServiceTest.futureDateOrBeforeBirthIsBrKh05AndNothingIsPublished` 0.2 s.

## 7. Nhận xét và việc nên làm

- `CustomerSearchService` 0 % (200 lệnh) và `PetQueryService` 0 %: tìm kiếm / nghi trùng khách hàng chưa có unit test; `CustomerMergeService` 86 % (46/80 nhánh) khá tốt.
- Test dày về lỗi (306 assert âm trên 153 test) và có ngưỡng biên tốt ở phần pet/cân nặng.
