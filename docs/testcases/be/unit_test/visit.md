# Unit test — module visit (BE-1)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 718 | 718 | 0 | 0 | 0 | 59 | 3.5 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 84.2% |
| Branch Coverage (tầng nghiệp vụ) | 84.6% |
| Edge Case Coverage (chỉ báo) | 90.8% |
| Business Rule Coverage (mã BR có unit test) | 64.7% |
| Test Reliability (test pass) | 100.00% (718/718), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **81.3%** = 0,20×84.2 + 0,20×84.6 + 0,30×64.7 + 0,20×90.8 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | 100.0% | 6/6 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 94.1% | 100.0% | 12/12 | 88.3% | 90.3% |
| entity | 100.0% | 100.0% | 44/44 | 100.0% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 91.8% | 87.9% | 29/33 | 95.7% | 71.4% |
| listener | 41.7% | n/a | 0/0 | 36.6% | 50.0% |
| mapper | 94.5% | 34.3% | 34/99 | 91.6% | 100.0% |
| repository | 7.3% | 0.0% | 0/2 | 16.1% | 15.0% |
| service | 84.0% | 84.4% | 482/571 | 81.2% | 70.4% |
| **Cả module** | 83.8% | 79.1% | 607/767 | 81.2% | 68.8% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| HealthRecordService | service | 1.4% | 476 | 0/32 |
| VisitServiceUsageService | service | 0.0% | 387 | 0/25 |
| VisitQueueService | service | 51.4% | 139 | 4/22 |
| VisitQueryService | service | 21.5% | 117 | 2/2 |
| PrescriptionItemReader | service | 49.3% | 73 | 4/10 |
| VaccinationQueryService | service | 69.5% | 58 | 8/10 |

## 4. Business Rule coverage

Mã rule của module: TN, KB. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 17 |
| Có unit test nhắc tới | 11 (64.7%) |
| Chỉ IT nhắc tới | 1 |
| Có trong code `main` nhưng không test nào nhắc | 2 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 3 |

- Chỉ IT: BR-KB-01
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-TN-07, BR-TN-09
- Không dấu vết trong code: BR-KB-12, BR-KB-13, BR-KB-14 — có thể là rule đã bỏ, rule thuần giao diện/vận hành hoặc chưa cài — cần đối chiếu `docs/02`.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 718 lượt chạy) | 567 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 1179 (2.08 / test) |
| `@ParameterizedTest` | 43 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 827 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 120 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 93 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (14 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `TreatmentVisitServiceTest.aMissingArgumentWritesNothing(int)[1]` 0.2 s; `VaccinationQueryServiceTest.aDoseDueBeforeTheDateIsAGapCarryingBothDates` 0.1 s; `PrescriptionApiServiceTest.keyShareLookupMapsTheLockedRowAndTreatsNullAsNotExternal` 0.1 s.

## 7. Nhận xét và việc nên làm

- Phủ trung bình-khá (line 83,8 %, nhánh 79,1 %) nhưng có hai lỗ hổng lớn ở lõi khám: `HealthRecordService` 1,4 % (32 nhánh), `VisitServiceUsageService` 0 % (25 nhánh); `VisitQueueService` chỉ 4/22 nhánh, `VisitQueryService` 21 %.
- FSM Visit và vaccination được test dày (718 test, 43 `@ParameterizedTest`). BR-TN/KB: 11/17 mã có unit test, 1 chỉ ở IT, 2 có trong code nhưng chưa test nào nhắc (BR-TN-07, BR-TN-09); BR-KB-12…14 không có dấu vết ở cả code lẫn test — cần đối chiếu với `docs/02` xem là rule chưa cài hay đã bỏ.
