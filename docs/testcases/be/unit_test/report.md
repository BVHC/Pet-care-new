# Unit test — module report (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 25 | 25 | 0 | 0 | 0 | 3 | 0.1 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 100.0% |
| Branch Coverage (tầng nghiệp vụ) | 100.0% |
| Edge Case Coverage (chỉ báo) | 94.1% |
| Business Rule Coverage (mã BR có unit test) | 100.0% |
| Test Reliability (test pass) | 100.00% (25/25), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **98.8%** = 0,20×100.0 + 0,20×100.0 + 0,30×100.0 + 0,20×94.1 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| service | 100.0% | 100.0% | 14/14 | 98.9% | 95.7% |
| **Cả module** | 90.4% | 100.0% | 14/14 | 92.2% | 80.4% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| ReportService.BranchNames | service | 83.3% | 6 | - |

## 4. Business Rule coverage

Mã rule của module: BC. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 4 |
| Có unit test nhắc tới | 4 (100.0%) |
| Chỉ IT nhắc tới | 0 |
| Có trong code `main` nhưng không test nào nhắc | 0 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 25 lượt chạy) | 25 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 32 (1.28 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 57 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 4 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 0 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (1 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `ReportControllerSecurityTest.everyHandlerIsGatedToTheTwoManagerRoles` 0.0 s; `ReportServiceTest.emptyPeriodGivesZeroTotals` 0.0 s; `ReportServiceTest.completedServicesAreNamedFromTheCatalog` 0.0 s.

## 7. Nhận xét và việc nên làm

- **Đã bổ sung (21/12):** gắn nhãn BR cho 11 test sẵn có và thêm 6 kịch bản vào `ReportServiceTest` (doanh thu tách 4 nguồn, kỳ rỗng = 0, cả 6 báo cáo theo kỳ xét phạm vi trước kỳ, cảnh báo tồn theo phạm vi, làm tròn tỷ lệ tái chủng HALF_UP): từ 19 lên 25 test, nhánh nghiệp vụ 92,9 % → 100 %, BR 1/4 → 4/4.
- Giới hạn: `ReportService` chỉ ghép số liệu; công thức thật của BR-BC-02…04 (Order `PAID` theo thời điểm thanh toán, mẫu số tái chủng trừ thú đã mất, cửa sổ 7 ngày [CFG]) nằm trong câu SQL của các `*ReportApi` ở sales / appointment / visit, do IT kiểm.
