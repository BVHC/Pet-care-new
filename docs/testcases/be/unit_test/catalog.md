# Unit test — module catalog (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 103 | 103 | 0 | 0 | 0 | 9 | 1.4 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 71.0% |
| Branch Coverage (tầng nghiệp vụ) | 70.2% |
| Edge Case Coverage (chỉ báo) | 80.4% |
| Business Rule Coverage (mã BR có unit test) | 80.0% |
| Test Reliability (test pass) | 100.00% (103/103), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **78.3%** = 0,20×71.0 + 0,20×70.2 + 0,30×80.0 + 0,20×80.4 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| entity | 90.6% | n/a | 0/0 | 92.1% | 75.0% |
| exception | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| mapper | 95.4% | 50.0% | 9/18 | 96.2% | 100.0% |
| service | 71.0% | 70.2% | 198/282 | 60.5% | 59.1% |
| **Cả module** | 73.5% | 69.0% | 207/300 | 67.0% | 59.5% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| PublicCatalogService | service | 62.9% | 242 | 35/48 |
| CatalogQueryService | service | 54.9% | 229 | 13/24 |
| ProductService | service | 59.9% | 216 | 47/70 |
| ServiceCatalogService | service | 69.7% | 161 | 65/80 |
| PublicCatalogCache | service | 15.8% | 154 | 0/4 |
| VaccinationProtocolService | service | 67.9% | 88 | 20/28 |

## 4. Business Rule coverage

Mã rule của module: SP. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 10 |
| Có unit test nhắc tới | 8 (80.0%) |
| Chỉ IT nhắc tới | 0 |
| Có trong code `main` nhưng không test nào nhắc | 1 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 1 |

- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-SP-11
- Không dấu vết trong code: BR-SP-10 — có thể là rule đã bỏ, rule thuần giao diện/vận hành hoặc chưa cài — cần đối chiếu `docs/02`.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 103 lượt chạy) | 103 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 148 (1.44 / test) |
| `@ParameterizedTest` | 0 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 306 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 16 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 84 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (0 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `CatalogQueryServiceTest.findsVaccineTypeWithSpeciesAndActiveFlag` 0.6 s; `ProductCategoryServiceTest.duplicateNameIsRejected` 0.1 s; `ServiceCatalogServiceTest.cannotSetKennelSpecOnNonBoarding_BR_SP_04` 0.1 s.

## 7. Nhận xét và việc nên làm

- **Đã bổ sung (21/12):** `PublicCatalogServiceTest` (10 test) — từ 0 % lên 63 % lệnh, 35/48 nhánh: dịch vụ chỉ hiện khi bật ở chi nhánh ACTIVE (BR-CK-01), giá "Từ X đ" / giá theo đêm (BR-CK-02), chi nhánh còn hàng không có số lượng và bỏ chi nhánh không ACTIVE (BR-CK-03), chi tiết thuốc kê đơn / ngừng bán / danh mục ẩn cùng một 404 (BR-SP-01). Điều kiện trong `Specification` (không kê đơn, không INPATIENT) chạy trên DB nên vẫn do IT kiểm.
- Các mã BR-CK được tính cho module content (theo tiền tố), nên BR coverage của catalog (mã SP) không đổi: 8/10.
- Còn trũng: `CatalogQueryService` 55 % (13/24 nhánh), `ProductService` 60 % (47/70), `PublicCatalogCache` 16 % (bộ đệm, ADR-0173). Chưa có `@ParameterizedTest` nào.
