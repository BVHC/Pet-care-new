# Unit test — module content (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 123 | 123 | 0 | 0 | 0 | 10 | 0.9 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 76.0% |
| Branch Coverage (tầng nghiệp vụ) | 66.9% |
| Edge Case Coverage (chỉ báo) | 80.1% |
| Business Rule Coverage (mã BR có unit test) | 100.0% |
| Test Reliability (test pass) | 100.00% (123/123), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **84.6%** = 0,20×76.0 + 0,20×66.9 + 0,30×100.0 + 0,20×80.1 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 84.0% | n/a | 0/0 | 85.4% | 84.0% |
| entity | 86.7% | n/a | 0/0 | 81.7% | 72.7% |
| exception | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 92.9% | 100.0% | 14/14 | 94.3% | 66.7% |
| listener | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| repository | 0.0% | 0.0% | 0/2 | 0.0% | 0.0% |
| service | 75.8% | 65.3% | 186/285 | 70.8% | 61.6% |
| **Cả module** | 70.1% | 66.4% | 200/301 | 68.7% | 53.4% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| DoctorArticleService | service | 75.6% | 227 | 50/86 |
| ArticleService | service | 61.3% | 210 | 33/50 |
| PageContentService | service | 0.0% | 145 | 0/4 |
| PublicContentCache | service | 13.2% | 132 | 0/8 |
| ArticleCategoryService | service | 67.8% | 79 | 11/14 |
| ArticleQueryService | service | 0.0% | 74 | 0/3 |

## 4. Business Rule coverage

Mã rule của module: CK, BV, DG. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 15 |
| Có unit test nhắc tới | 15 (100.0%) |
| Chỉ IT nhắc tới | 0 |
| Có trong code `main` nhưng không test nào nhắc | 0 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 0 |

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 123 lượt chạy) | 94 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 177 (1.88 / test) |
| `@ParameterizedTest` | 11 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 139 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 16 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 99 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- Không có `Thread.sleep`, `Instant.now()` trần, `@Disabled` hay `Random` trong test của module; thời gian đi qua `Clock` mock/cố định (6 chỗ dùng `MutableClock`/`Clock.fixed`).
- Test chậm nhất: `ArticleCommentServiceTest.publicListAsksOnlyForActiveCommentsOldestFirst` 0.0 s; `ArticleHtmlTest.httpsLinksAndImagesAreKept` 0.0 s; `FeedbackReviewServiceTest.branchManagerCannotSeeAnotherBranch` 0.0 s.

## 7. Nhận xét và việc nên làm

- **Đã bổ sung (21/12):** 5 file mới (`ArticleServiceTest`, `ArticleCategoryServiceTest`, `PublicArticleServiceTest`, `FeedbackSubmitServiceTest`, `FeedbackReviewServiceTest`) và mở rộng + gắn nhãn BR cho `DoctorArticleServiceTest`, `ArticleCommentServiceTest`: từ 49 lên 123 test, line nghiệp vụ 43,5 % → 76,0 %, nhánh 31,8 % → 66,9 %, BR 5/15 → 15/15.
- **Phát hiện khi viết test (chưa sửa, cần BE-2 xác nhận):** `ArticleService.publish / update / delete / get` (UC81, `/api/articles/{id}`) tìm bài bằng `findByIdForUpdate` / `findById` mà không lọc `author_account_id`. Vì vậy SUPER_MANAGER gọi được `publish` cho nháp DRAFT của VET (xuất bản thẳng, bỏ qua duyệt), sửa hoặc xóa cứng nháp đó và đọc nháp riêng của VET. Đặc tả `08` §F.3 nói chỉ tác giả xem / sửa nháp (BR-BV-05) và chỉ bài SUPER_MANAGER tự soạn mới được xuất bản thẳng (FSM bài viết dòng 9, BR-BV-07). Chỉ danh sách `list` có lọc. Test hiện có chỉ kiểm bài do SUPER_MANAGER tự soạn; không thêm test cho hành vi này vì nó sẽ đỏ.
- Còn trũng: `DoctorArticleService` 50/86 nhánh, `ArticleService` 33/50, `PageContentService` và `ArticleQueryService` 0 %, `PublicContentCache` 13 %, `ContentCustomerMergedListener` 0 %.
