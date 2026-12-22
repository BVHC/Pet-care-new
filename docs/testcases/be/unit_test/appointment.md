# Unit test — module appointment (BE-1)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 399 | 399 | 0 | 0 | 0 | 41 | 6.8 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 94.3% |
| Branch Coverage (tầng nghiệp vụ) | 93.3% |
| Edge Case Coverage (chỉ báo) | 96.0% |
| Business Rule Coverage (mã BR có unit test) | 91.7% |
| Test Reliability (test pass) | 100.00% (399/399), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **94.2%** = 0,20×94.3 + 0,20×93.3 + 0,30×91.7 + 0,20×96.0 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 100.0% | 100.0% | 2/2 | 100.0% | 100.0% |
| entity | 100.0% | 100.0% | 2/2 | 100.0% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 93.0% | 88.9% | 16/18 | 96.4% | 78.6% |
| listener | 64.5% | 100.0% | 4/4 | 58.8% | 77.8% |
| mapper | 96.6% | 40.0% | 8/20 | 95.8% | 100.0% |
| repository | 0.0% | 0.0% | 0/2 | 0.0% | 0.0% |
| service | 95.4% | 93.4% | 356/381 | 94.0% | 91.1% |
| **Cả module** | 92.3% | 90.4% | 388/429 | 92.0% | 86.0% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| AppointmentQueryService | service | 61.0% | 163 | 21/41 |
| AppointmentLookupService | service | 57.7% | 41 | 0/2 |
| AppointmentCustomerMergedListener | listener | 0.0% | 40 | - |
| AppointmentNoShowService | service | 78.5% | 29 | 6/8 |
| AppointmentChangeService | service | 96.4% | 20 | 54/55 |
| AppointmentBookingService | service | 97.5% | 15 | 59/59 |

## 4. Business Rule coverage

Mã rule của module: LH. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 12 |
| Có unit test nhắc tới | 11 (91.7%) |
| Chỉ IT nhắc tới | 0 |
| Có trong code `main` nhưng không test nào nhắc | 1 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-LH-11

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 399 lượt chạy) | 323 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 674 (2.09 / test) |
| `@ParameterizedTest` | 16 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 483 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 54 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 27 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- 8 chỗ `Instant.now()` trong `AppointmentVisitServiceTest` chỉ làm tham số cho mock/ném lỗi null, không ảnh hưởng kết quả. `SlotGridParityTest` chậm nhất toàn bộ suite (5,6 s) vì quét từng phút.
- Test chậm nhất: `SlotGridParityTest.slotGridAgreesWithBranchScheduleMinuteByMinute` 4.6 s; `ReminderWindowNoShowParityTest.reminderAndNoShowWindowsNeverOverlap` 0.1 s; `NoShowPropertiesTest.defaultsFromApplicationYml` 0.1 s.

## 7. Nhận xét và việc nên làm

- Module phủ tốt nhất nhóm BE-1 về nhánh (90 %). Điểm trũng: `AppointmentQueryService` (61 %, 21/41 nhánh) và `AppointmentLookupService` (58 %).
- `AppointmentCustomerMergedListener` 0 % — nghe `CustomerMergedEvent` (tier 3), không có test nào gọi.
