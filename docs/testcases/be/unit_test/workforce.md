# Unit test — module workforce (BE-1)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 372 | 372 | 0 | 0 | 0 | 24 | 1.5 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 98.8% |
| Branch Coverage (tầng nghiệp vụ) | 97.1% |
| Edge Case Coverage (chỉ báo) | 98.2% |
| Business Rule Coverage (mã BR có unit test) | 75.0% |
| Test Reliability (test pass) | 100.00% (372/372), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **91.3%** = 0,20×98.8 + 0,20×97.1 + 0,30×75.0 + 0,20×98.2 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 94.7% | 33.3% | 4/12 | 95.0% | 94.7% |
| entity | 100.0% | 100.0% | 16/16 | 100.0% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| listener | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| mapper | 95.0% | 39.1% | 25/64 | 93.6% | 100.0% |
| service | 98.8% | 97.1% | 266/274 | 96.8% | 85.0% |
| **Cả module** | 95.4% | 85.0% | 311/366 | 93.9% | 80.3% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| ShiftRequestService | service | 92.3% | 107 | 64/66 |
| ShiftAssignmentService | service | 97.7% | 21 | 35/36 |
| ShiftDefinitionService | service | 98.3% | 6 | 58/60 |

## 4. Business Rule coverage

Mã rule của module: NS. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 12 |
| Có unit test nhắc tới | 9 (75.0%) |
| Chỉ IT nhắc tới | 2 |
| Có trong code `main` nhưng không test nào nhắc | 1 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

- Chỉ IT: BR-NS-08, BR-NS-10
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-NS-05

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 372 lượt chạy) | 332 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 632 (1.90 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 341 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 44 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 8 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (12 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `ShiftAssignmentServiceTest.absenceChecksScopeBeforeAnyLockThenLocksAccountsAssignmentRequestReadsTheConfigThenWritesAuditsAndNotifies` 0.1 s; `ShiftWeeklySummaryServiceTest.theQuotaIsReadOnceAndIsTheCurrentConfigValueForEveryRow` 0.1 s; `ShiftAssignmentServiceTest.aFullPageIsAssembledWithOneCallPerSourceAndCarriesThePendingRequest` 0.0 s.

## 7. Nhận xét và việc nên làm

- Gần như đầy đủ: line 95,4 %, nhánh 85 %. `ShiftRegistrationService` 79/82 nhánh, `ShiftDefinitionService` 58/60. `ShiftRequestService` 92 % — còn 2/66 nhánh.
- BR-NS 9/12 mã có unit test, 2 chỉ ở IT (workforce có 51 IT — nhiều nhất toàn dự án).
