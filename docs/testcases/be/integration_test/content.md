# Integration test — module content (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 10 | 82 | 82 | 0 | 0 | 15 s |

Các test của module xanh, nhưng **mã của module làm đỏ 3 test ở nơi khác**: `@ApiErrorDoc(status = 409)` trên `MyArticleController#withdraw` thiếu `description`, springdoc ném lỗi nên `/v3/api-docs` trả 500 → `OpenApiContractParityIT` và `VisitContractEnumIT` đỏ; V77 (`articles` category nullable) chưa có trong danh sách mong đợi của `SchemaMigrationIT`.

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 60.0% · điểm nối liên module (`*Api` impl + listener) 80.0% · line toàn module 59.7% | **65.9%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 71.7% · job ST 100.0% · FSM có `*FsmIT` — | **81.1%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 80.0% · tầng entity/repository/mapper 80.7% · bảng có ca phá ràng buộc DB 20.0% | **68.2%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 50.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 38.1%) · endpoint ghi có ca tiêm lỗi / rollback 0.0% | **40.7%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 46.7% · endpoint có ca 400/404/409 51.4% · endpoint có `@Operation` 100.0% | **58.8%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 80.0% | **96.0%** |
| **Điểm tổng hợp** | | 0.20×65.9 + 0.20×81.1 + 0.20×68.2 + 0.15×40.7 + 0.15×58.8 + 0.10×96.0 | **67.6%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 21/35 (60.0%).
  - Chưa IT nào chạy tới: `GET /api/public/articles/{}/comments`, `POST /api/me/articles/{}/comments`, `PATCH /api/me/comments/{}`, `DELETE /api/me/comments/{}`, `POST /api/comments/{}/hide`, `POST /api/comments/{}/unhide`, `POST /api/articles/{}/approve`, `POST /api/articles/{}/reject`, `POST /api/me/articles`, `GET /api/me/articles`, `GET /api/me/articles/{}`, `PATCH /api/me/articles/{}`, `POST /api/me/articles/{}/submit`, `POST /api/me/articles/{}/withdraw`.
- Điểm nối liên module: implementation `*Api` 4/4 (100.0%) method public; listener 0/1 (0.0%).
  - Chưa chạy: `ContentCustomerMergedListener.on`.
- Line toàn module khi chạy IT: 59.7% (509/853 dòng); branch 141/301 (46.8%).

| Tầng | Line | Branch |
|---|---|---|
| api | — | n/a |
| controller | 50/65 (76.9%) | n/a |
| dto | 15/25 (60.0%) | n/a |
| entity | 34/45 (75.6%) | n/a |
| exception | 2/2 (100.0%) | n/a |
| job | 45/56 (80.4%) | 9/14 (64.3%) |
| listener | 4/11 (36.4%) | n/a |
| repository | 12/12 (100.0%) | 2/2 (100.0%) |
| service | 347/637 (54.5%) | 130/285 (45.6%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| DoctorArticleService | service | 2.6% | 908 | 0/86 |
| ArticleCommentService | service | 4.0% | 504 | 0/36 |
| ContentText | service | 23.5% | 127 | 2/18 |
| FeedbackCleanupJob | job | 79.1% | 56 | 9/14 |
| ContentCustomerMergedListener | listener | 22.5% | 31 | 0/0 |
| ArticleService | service | 95.8% | 23 | 43/50 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC15 | 100% |
| UC17 | 100% |
| UC21 | 100% |
| UC80 | 0% |
| UC81 | 73% |
| UC82 | 0% |
| UC83 | 100% |
| UC84 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| FeedbackCleanupJob | ST24 | có |

UC80, UC81, UC82 chỉ có một phần endpoint được chạy: toàn bộ luồng bài viết của bác sĩ (`/api/me/articles`, submit / withdraw / approve / reject) và bình luận (`/comments`) — thêm ngày 09–10/12 (commit `ebac5019`, `d964e916`) — chưa có IT.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `article_categories` | có | có | có |
| `article_comments` | — | — | — |
| `articles` | có | — | — |
| `feedbacks` | có | có | — |
| `page_contents` | có | có | — |

Tầng entity + repository + mapper: 46/57 (80.7%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 11/22 (50.0%).
  - Chưa chạy: `ArticleCommentService.update`, `ArticleCommentService.unhide`, `ArticleCommentService.hide`, `ArticleCommentService.create`, `ArticleCommentService.delete`, `DoctorArticleService.approve`, `DoctorArticleService.updateMy`, `DoctorArticleService.withdraw`, `DoctorArticleService.reject`, `DoctorArticleService.submit`, `DoctorArticleService.createMy`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Content → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 8/21 (38.1%).
  - Chưa có: `POST /api/article-categories`, `POST /api/me/articles/{}/comments`, `PATCH /api/me/comments/{}`, `DELETE /api/me/comments/{}`, `POST /api/comments/{}/hide`, `POST /api/comments/{}/unhide`, `POST /api/articles/{}/approve`, `POST /api/articles/{}/reject`, `POST /api/me/articles`, `PATCH /api/me/articles/{}`, `POST /api/me/articles/{}/submit`, `POST /api/me/articles/{}/withdraw`, `PUT /api/page-contents/{}`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 0/21 (0.0%).
- Lớp IT đa luồng của module: `ArticleIT`, `MyFeedbackIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 14/30 (46.7%) (endpoint công khai không tính).
  - Chưa có: `PATCH /api/article-categories/{}`, `DELETE /api/article-categories/{}`, `POST /api/me/articles/{}/comments`, `PATCH /api/me/comments/{}`, `DELETE /api/me/comments/{}`, `POST /api/comments/{}/hide`, `POST /api/comments/{}/unhide`, `POST /api/articles/{}/hide`, `POST /api/articles/{}/approve`, `POST /api/articles/{}/reject`, `POST /api/me/articles`, `GET /api/me/articles`, `GET /api/me/articles/{}`, `PATCH /api/me/articles/{}`, `POST /api/me/articles/{}/submit`, `POST /api/me/articles/{}/withdraw`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 18/35 (51.4%).
  - Chưa có: `GET /api/public/articles/{}/comments`, `POST /api/me/articles/{}/comments`, `PATCH /api/me/comments/{}`, `DELETE /api/me/comments/{}`, `POST /api/comments/{}/hide`, `POST /api/comments/{}/unhide`, `POST /api/articles/{}/approve`, `POST /api/articles/{}/reject`, `POST /api/me/articles`, `GET /api/me/articles`, `GET /api/me/articles/{}`, `PATCH /api/me/articles/{}`, `POST /api/me/articles/{}/submit`, `POST /api/me/articles/{}/withdraw`, `GET /api/page-contents`, `GET /api/public/article-categories`, `GET /api/public/articles`.
- Endpoint có `@Operation` (Swagger, convention 10): 35/35 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 82/82 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `ArticleIT`, `MyFeedbackIT`.
- Test chậm nhất: `MyFeedbackIT.concurrentSubmitAtLimitOnlyOneWins` 1.7 s; `ArticleCategoryIT.publicListExcludesHiddenCategoriesAndShowsOnlyThreeFields` 1.3 s; `FeedbackCleanupIT.theBatchSelectUsesTheCreatedAtIndex` 1.1 s.

## 9. Nhận xét và việc nên làm

- **14/35 endpoint chưa IT nào chạy tới** (bài viết của bác sĩ + bình luận): `DoctorArticleService` (908 lệnh) và `ArticleCommentService` (504 lệnh) chưa chạy; bảng `article_comments` chưa IT nào đọc / ghi.
- Sửa `@ApiErrorDoc(status = 409)` của `MyArticleController#withdraw` (thêm `description`) để `/v3/api-docs` sống lại; cập nhật `SchemaMigrationIT` cho V77.
- 11/22 method ghi chưa chạy; không IT tiêm lỗi nào; FSM bài viết (rule-only, BR-BV-02) chưa có IT chuỗi duyệt bài.
- Phát hiện từ báo cáo unit test (`../unit_test/content.md` mục 7) về `ArticleService` cho SUPER_MANAGER xử lý nháp của VET vẫn chưa có IT nào chặn.
