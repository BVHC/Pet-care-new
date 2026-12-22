# Unit test — module identity (BE-1)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 2711 | 2711 | 0 | 0 | 0 | 89 | 10.3 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 96.6% |
| Branch Coverage (tầng nghiệp vụ) | 94.8% |
| Edge Case Coverage (chỉ báo) | 96.9% |
| Business Rule Coverage (mã BR có unit test) | 94.4% |
| Test Reliability (test pass) | 100.00% (2711/2711), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **96.0%** = 0,20×96.6 + 0,20×94.8 + 0,30×94.4 + 0,20×96.9 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| controller | 14.7% | 100.0% | 20/20 | 17.8% | 8.8% |
| dto | 87.2% | 95.0% | 19/20 | 92.6% | 84.6% |
| entity | 94.8% | 93.2% | 96/103 | 94.8% | 95.1% |
| exception | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| google | 100.0% | 93.3% | 28/30 | 100.0% | 100.0% |
| job | 91.2% | 100.0% | 22/22 | 95.7% | 77.4% |
| mapper | 92.7% | 44.6% | 45/101 | 93.2% | 100.0% |
| repository | 66.7% | 86.4% | 19/22 | 80.0% | 73.1% |
| service | 97.0% | 94.7% | 779/823 | 96.2% | 91.7% |
| **Cả module** | 92.6% | 90.1% | 1028/1141 | 93.3% | 84.9% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| AccountAdminQueryService | service | 8.9% | 51 | 0/4 |
| StaffAccountService | service | 97.5% | 31 | 88/88 |
| NotificationTemplateService | service | 0.0% | 31 | - |
| SessionCleanupService | service | 0.0% | 30 | 0/2 |
| LinkProfileAttemptService | service | 92.7% | 30 | 23/26 |
| ChangePasswordAttemptService | service | 88.9% | 25 | 18/20 |

## 4. Business Rule coverage

Mã rule của module: TK, QT. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 36 |
| Có unit test nhắc tới | 34 (94.4%) |
| Chỉ IT nhắc tới | 1 |
| Có trong code `main` nhưng không test nào nhắc | 1 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

- Chỉ IT: BR-QT-09
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-QT-06

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 2711 lượt chạy) | 806 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 1406 (1.74 / test) |
| `@ParameterizedTest` | 51 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 1268 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 180 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 44 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- 3 chỗ `Instant.now()` trong `MyNotificationSettingsServiceTest` chỉ để dựng `Account`; `SystemConfigServiceTest` có 1 kịch bản 2 thread với latch 10 s. Chạy lại 2 lần: kết quả y hệt.
- Test chậm nhất: `NotificationTemplateSyntaxParityTest.scannerAndRendererAgreeOnGeneratedTexts` 0.6 s; `NotificationTemplateSyntaxParityTest.renderedValuesAreNeverScannedAgainOnGeneratedTexts` 0.5 s; `NimbusGoogleIdentityVerifierTest.audArrayContainingClientAccepted` 0.3 s.

## 7. Nhận xét và việc nên làm

- Module lớn nhất và test dày nhất: 2711 test (36 % toàn suite), line 92,6 %, nhánh 90,1 %; `StaffAccountService` 88/88 nhánh.
- Còn lại: `AccountAdminQueryService` 9 %, `NotificationTemplateService` 0 % (31 lệnh) — đều là đọc/CRUD đơn giản.
- BR-TK + BR-QT: 34/36 mã có unit test; đây là mức bao phủ rule tốt nhất.
