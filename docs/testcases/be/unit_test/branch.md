# Unit test — module branch (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 150 | 150 | 0 | 0 | 0 | 13 | 1.7 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 87.7% |
| Branch Coverage (tầng nghiệp vụ) | 82.1% |
| Edge Case Coverage (chỉ báo) | 89.3% |
| Business Rule Coverage (mã BR có unit test) | 70.0% |
| Test Reliability (test pass) | 100.00% (150/150), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **82.8%** = 0,20×87.7 + 0,20×82.1 + 0,30×70.0 + 0,20×89.3 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 84.6% | 0.0% | 0/4 | 87.5% | 84.6% |
| entity | 92.2% | n/a | 0/0 | 94.3% | 84.6% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| mapper | 93.9% | 50.0% | 2/4 | 95.8% | 100.0% |
| schedule | 100.0% | 97.4% | 37/38 | 100.0% | 100.0% |
| service | 87.5% | 82.1% | 207/252 | 84.4% | 74.1% |
| **Cả module** | 84.5% | 82.6% | 246/298 | 83.0% | 70.5% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| PublicBranchService | service | 0.0% | 162 | 0/8 |
| BranchQueryService | service | 69.3% | 98 | 4/8 |
| BranchLifecycleService | service | 87.7% | 98 | 49/70 |
| ScheduleLoader | service | 0.0% | 72 | 0/2 |
| PublicBranchCache | service | 14.6% | 70 | - |
| BranchService | service | 84.8% | 50 | 25/34 |

## 4. Business Rule coverage

Mã rule của module: CN. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 10 |
| Có unit test nhắc tới | 7 (70.0%) |
| Chỉ IT nhắc tới | 0 |
| Có trong code `main` nhưng không test nào nhắc | 2 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 1 |

- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-CN-06, BR-CN-07
- Không dấu vết trong code: BR-CN-10 — có thể là rule đã bỏ, rule thuần giao diện/vận hành hoặc chưa cài — cần đối chiếu `docs/02`.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 150 lượt chạy) | 130 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 237 (1.82 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 145 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 18 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 45 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (4 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `BranchQueryServiceTest.boardingHasNoSlotQuota` 0.5 s; `BranchLifecycleServiceTest.closureImpactComputesBlockersCorrectly` 0.4 s; `HolidayServiceTest.pastDateIsRejected_BR_CN_03` 0.1 s.

## 7. Nhận xét và việc nên làm

- `PublicBranchService` và `ScheduleLoader` 0 % (đọc public, lịch mở cửa); `BranchQueryService` 69 %. `BranchLifecycleService` — chỗ giữ rule — phủ 88 % (49/70 nhánh).
- BR-CN: 7/10 mã có test; 2 mã có trong code nhưng chưa test nào nhắc.
