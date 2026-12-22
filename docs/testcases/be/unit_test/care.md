# Unit test — module care (BE-1)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 250 | 250 | 0 | 0 | 0 | 25 | 3.7 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 91.9% |
| Branch Coverage (tầng nghiệp vụ) | 89.4% |
| Edge Case Coverage (chỉ báo) | 81.2% |
| Business Rule Coverage (mã BR có unit test) | 66.7% |
| Test Reliability (test pass) | 100.00% (250/250), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **82.5%** = 0,20×91.9 + 0,20×89.4 + 0,30×66.7 + 0,20×81.2 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 71.4% | n/a | 0/0 | 95.7% | 71.4% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| entity | 100.0% | 85.7% | 12/14 | 100.0% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 95.2% | 96.7% | 59/61 | 97.7% | 88.4% |
| listener | 41.7% | n/a | 0/0 | 39.7% | 50.0% |
| mapper | 95.8% | 27.8% | 5/18 | 93.4% | 100.0% |
| repository | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| service | 92.7% | 87.4% | 195/223 | 93.1% | 86.2% |
| **Cả module** | 91.2% | 85.8% | 271/316 | 93.0% | 82.9% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| CareTaskDeskService | service | 87.4% | 77 | 31/38 |
| NotificationDispatchService | service | 93.8% | 41 | 34/44 |
| CareCustomerMergedListener | listener | 0.0% | 32 | - |
| CareTaskService | service | 86.5% | 26 | 9/9 |
| NotificationOutboxCleanupService | service | 0.0% | 22 | 0/2 |
| NotificationCleanupService | service | 0.0% | 18 | - |

## 4. Business Rule coverage

Mã rule của module: TB. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 6 |
| Có unit test nhắc tới | 4 (66.7%) |
| Chỉ IT nhắc tới | 2 |
| Có trong code `main` nhưng không test nào nhắc | 0 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

- Chỉ IT: BR-TB-01, BR-TB-04

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 250 lượt chạy) | 215 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 222 (1.03 / test) |
| `@ParameterizedTest` | 9 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 278 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 44 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 30 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- `MailKickExecutorConfigTest` dùng `CountDownLatch` với chờ 5–10 s để kiểm tra executor bão hòa — đúng kỹ thuật nhưng phụ thuộc lịch thread.
- Test chậm nhất: `NotificationOutboxPropertiesTest.normalClaimLeaseShorterThanBatchRejected` 0.5 s; `NotificationDispatchServiceTest.claimByIdUsesHighTemplatesAndReturnsNoneWhenTaken` 0.2 s; `CareTaskMapperTest.theResponseHasExactlyTheContractFieldsAndNoUpdatedAt` 0.2 s.

## 7. Nhận xét và việc nên làm

- Phủ tốt: `CareTaskService` 87 % và 9/9 nhánh, `NotificationDispatchService` 94 % (34/44). `CareCustomerMergedListener` 0 %.
- BR-TB chỉ có 6 mã; 4 có unit test, 2 chỉ ở IT.
