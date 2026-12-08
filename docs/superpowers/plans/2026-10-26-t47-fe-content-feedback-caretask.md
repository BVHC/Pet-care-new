# T47 FE — Nội dung trang, chuyên mục & bài viết, feedback, Care Task của lễ tân (UC21, UC81, UC83, UC84, UC87) Implementation Plan

> Mock-driven theo hợp đồng `docs/api`. **BE content (22 endpoint) đã có; Care Task (care-v1 #1–4) BE chưa có** (T39). Không đoán luật: chỗ hợp đồng im lặng ghi **ASSUMPTION** ở đầu hàm mock và ở test case.

**Spec:** `docs/api/content-v1.md` (#1–13, #18–22; Q1 mở) · `docs/api/care-v1.md` (#1–4) · BR-BV-01…04, BR-DG-01…04, BR-CK-01, BR-TB-05, BR-TK-19 · SM Care Task #10 (`docs/03-state-machines.md` §10) · ADR-0071 (nội dung công khai, lọc HTML, feedback) · UC21, UC81, UC83, UC84, UC87 (`docs/01-business-operations.md`).

## Phạm vi

| Có | Không (và vì sao) |
|---|---|
| UC21 `/admin/page-contents`: sửa 4 trang HOME_BANNER / ABOUT / POLICY / FAQ; trang công khai đọc `/public/pages/{key}` | UC80, UC82, UC85, UC86: tầng 3 |
| UC81 `/admin/articles/:tab?` (`articles` \| `categories`): soạn, sửa, đăng, ẩn, xóa bài; tạo, đổi tên, ẩn, xóa chuyên mục | Upload ảnh (chỉ nhận URL `https`), editor rich-text (không thêm dependency) |
| UC83 `/review` thay bằng "Góp ý của tôi": gửi + xem feedback của tôi | Công khai feedback / đánh giá Google (BR-DG-02: feedback không công khai) |
| UC84 `/admin/feedbacks`: xem, mở (NEW→SEEN), xử lý (RESOLVED) | Báo cáo feedback (UC89, T49) |
| UC87 `/admin/care-tasks`: danh sách, hoàn tất (kết quả + ghi chú), hủy (lý do) | Sinh Care Task (ST18) và hủy tự động (ST19, Care Task#4–6): chỉ seed |
| Mọi mutation admin invalidate `['public']` | Khối "không có khóa" (footer, ContactVetCTA dòng 24/7, hotline HelpPage, khối Liên hệ của About): ngoài UC21 |

## Quyết định thiết kế (agent không tự đổi)

1. **Route và quyền** (đã đăng ký sẵn, agent chỉ thay nội dung trang):

   | Route | Role | Trang (file) |
   |---|---|---|
   | `/admin/page-contents` | SUPER_MANAGER | `pages/admin/AdminPageContentsPage.tsx` |
   | `/admin/articles/:tab?` (`articles` mặc định, `categories`) | SUPER_MANAGER | `pages/admin/AdminArticlesPage.tsx` |
   | `/admin/feedbacks` | SUPER_MANAGER, BRANCH_MANAGER | `pages/admin/AdminFeedbacksPage.tsx` |
   | `/admin/care-tasks` | RECEPTIONIST | `pages/admin/AdminCareTasksPage.tsx` |
   | `/review` (đã có, sau `RequireRole ['CUSTOMER']` + `RequireLinkDecision`) | CUSTOMER | `pages/customer/ReviewsPage.tsx` |

   ADMIN kỹ thuật không có mục nào (BE: `hasRole('SUPER_MANAGER')`, không có RoleHierarchy). BRANCH_MANAGER **không** thấy Care Task (care-v1 §D.1, BR-TB-05).
2. **Thứ tự kiểm lỗi của mock** (CLAUDE.md "Error precedence" + `FeedbackReviewService`): 401 → 400 body / query (Bean Validation, kiểu) → 403 vai trò → 404 / 403 phạm vi → 400 rule (`BR-*`) → 409. **Không** copy wrapper "role trước" của `catalog.mock.ts`. Mock dùng `envelope.ts` (`ok`, `fail`, `ruleFail`, `denied`, `scopeDenied`, `notFound`, `invalid`…) và `public.mock.ts` (`typeError`, `notPositive`, `clampPaging`, `pageOf`; `totalPages: 0` khi rỗng).
3. **State mock đọc lại localStorage mỗi request** (như `content.mock.ts` hiện có) để trang công khai đổi theo admin. React Query của trang công khai có `staleTime` 5 phút và dùng chung `QueryClient` với admin, nên **mọi mutation admin (bài, chuyên mục, nội dung trang) phải `invalidateQueries({queryKey: ['public']})`**. Test đơn vị dùng QueryClient mới nên không tự bắt lỗi này: viết test riêng (spy `invalidateQueries`).
4. **Bài viết:** `content` là HTML đã lọc ở BE (jsoup `Safelist.relaxed()`; `a[href]`, `img[src]` chỉ `https`; trống sau lọc → 400 `BR-BV-01` "Nội dung bài viết trống sau khi lọc"). Editor = `<textarea>` HTML + gợi ý thẻ được phép + **xem trước trong `<iframe sandbox="" srcDoc>`** (không `allow-scripts`, không `allow-same-origin`). **Không** thêm `dangerouslySetInnerHTML` thứ hai (chỗ duy nhất là `ArticleDetailPage`, ADR-0071) và không thêm thư viện. Mock mô phỏng bộ lọc BE (allowlist bằng `DOMParser`, file riêng `content-html.ts` có test) và lưu / trả HTML đã lọc.
5. **Nội dung trang (Q1 chưa chốt giữa FE và BE):** BE chấp nhận mọi JSON object ≤ 64 KB, seed `{}` và `title` null. **FE đề xuất cấu trúc** nhỏ nhất ánh xạ 1-1 với các khối tĩnh đang có (HOME_BANNER ↔ STATS của trang chủ, ABOUT ↔ STATS + VALUES, POLICY ↔ điều khoản + bảo mật, FAQ ↔ FAQS); cấu trúc, schema `zod` và **giá trị mặc định trong mã** nằm ở `shared/constants/page-content.ts`; trang công khai `safeParse` nội dung và rơi về mặc định khi `{}` hoặc sai dạng; editor nạp mặc định khi `{}`. Chỉ văn bản thuần, không HTML (ADR-0071). Mock seed `{}` đúng như BE. `PUT` ghi đè hoàn toàn (`title` vắng → null). Cấu trúc đề xuất ghi vào test case để BE-2 / PO chốt Q1.
6. **Feedback:** khách chỉ thấy `topic`, chi nhánh, điểm, nội dung, trạng thái (không thấy ghi chú nội bộ, BR-DG-04). Sau khi gửi gọi `markHasData(customerId)` (`customer.mock.ts`, BR-TK-19). Mở chi tiết (#21) **có tác dụng phụ** NEW→SEEN: invalidate danh sách sau khi mở, không prefetch chi tiết. Nút "Đánh dấu đã xử lý" chỉ khi `SEEN` (resolve khi còn `NEW` cũng 409).
7. **Care Task:** chỉ `OPEN` mới hoàn tất / hủy (409 nếu không). Không có endpoint tạo: mock **seed** (≈ 8 task đủ 4 loại và 3 trạng thái, gồm task `phoneToCall` rỗng và task hủy bởi hệ thống không có `handledBy`).
8. **Thiết kế:** trang admin theo hệ thống admin hiện có (`components/admin/form-ui.tsx`, `components/ui/modal-templates.tsx`, `<table className="table">` trong `Card`, `NoticeBar`, `plainMessage(toApiError(e))`, `fieldErrorsOf`, sonner); lọc + phân trang theo `catalog/ProductsTab.tsx` (`PAGE_SIZE`, `useDebounce`, reset trang khi đổi lọc). Trang khách (`/review`) và trang công khai theo token `@theme` của `src/index.css` + `CommonPageHero`; gọi skill `design-taste-frontend` cho trang khách. Đủ 4 trạng thái (tải / lỗi + thử lại / rỗng / có dữ liệu); dùng 360–1440 px; không thêm dependency.

## Bổ sung bắt buộc (sau khi rà kế hoạch)

1. **Khung đã có sẵn và có test.** Mỗi trang admin đã được đăng ký route + menu + test quyền qua `<h1>` cố định; **giữ nguyên h1 và nhãn menu**: `/admin/page-contents` "Nội dung trang", `/admin/articles/:tab?` "Bài viết" (tab: "Bài viết", "Chuyên mục"), `/admin/feedbacks` "Góp ý của khách", `/admin/care-tasks` "Việc gọi điện", `/review` (khách) "Góp ý của tôi". Test route kiểm quyền (đúng role thấy h1; role khác thấy 403 tại chỗ "Bạn không có quyền vào trang này") ở `app/App.routes.test.tsx`; `staff-menu.test.ts` kiểm nhãn. Chỉ đổi h1 khi báo tôi.
2. **State localStorage cũ phải sống.** `setup.ts` xóa localStorage trước mỗi test nên không test nào tự bắt lỗi này, nhưng trình duyệt dev của người dùng giữ state cũ. `load()` của mock phải **gộp mặc định** khi state đã lưu thiếu trường (`care.mock.ts` `load()` hiện trả JSON cũ nguyên, không gộp; thêm `careTasks` mà không gộp thì lần gọi đầu throw). Mỗi WS có state mới (CARE `careTasks`; ART nếu thêm trường vào `ArticleRecord` / `ContentState`; PAGE-A `pages`; FB `feedbacks`) viết **một test**: ghi state hình dạng cũ vào localStorage rồi gọi route đầu tiên → không throw, phần mới có dữ liệu seed, phần cũ còn nguyên.
3. **PAGE-A: GSAP, nháy, lỗi.** `HomePage` dùng `ScrollTrigger` (khởi tạo lúc mount). Nội dung trang đến bất đồng bộ sẽ gặp lại vấn đề reveal / đo vị trí mà T46 đã xử lý: khóa `useGSAP` theo dữ liệu, `revertOnUpdate`, gọi `ScrollTrigger.refresh()` sau khi render, và **xem trong trình duyệt** (Playwright), không chỉ jsdom. Chọn có chủ đích cách hiển thị lúc đang tải: render mặc định rồi đổi sang chữ đã sửa gây **nháy** ở mỗi lần tải trang chủ khi đã có người sửa; do đó giữ khối (skeleton hoặc ẩn) tới khi tải xong, và **chỉ dùng mặc định trong mã khi** nội dung là `{}`, sai dạng (zod `safeParse` lỗi), hoặc request lỗi. Request nội dung trang lỗi **không bao giờ** được làm trống trang chủ / giới thiệu / điều khoản.
4. **HOME_BANNER là quyết định thiết kế cần xem lại.** UC21 ghi "banner trang chủ"; ánh xạ khóa này vào khối số liệu (STATS) là gượng. Người quản trị bấm "Banner trang chủ" sẽ kỳ vọng sửa **tiêu đề và mô tả của hero**. PAGE-A xem `HeroBanner.tsx` render những chữ nào, rồi để HOME_BANNER phủ chữ sửa được của hero (+ số liệu nếu nằm trong hoặc ngay cạnh hero; nếu STATS nằm ở section khác thì cân nhắc đặt vào khóa phù hợp và nói lý do). Mọi lựa chọn vào đề xuất Q1 gửi BE-2 / PO xác nhận.
5. **Kiểm cụ thể (có test):**
   - ART: tự sinh slug từ tiêu đề tiếng Việt: `normalize('NFD')` + bỏ dấu **không** xử lý `đ` / `Đ` (không có dạng tách) → ánh xạ tường minh; test "Đường đi" → `duong-di`.
   - CARE: seed phải thỏa CHECK của ERD (`docs/05-erd.md` ~L1036–1062): đúng một khóa liên kết theo loại (`vaccinationId` cho `VACCINE_DUE` / `VACCINE_OVERDUE`, `medicalRecordVisitId` cho `FOLLOW_UP_DUE`, `boardingBookingId` cho `PICKUP_OVERDUE`); `status = DONE` ⇔ có `result`; `CANCELLED` có `cancelReason`.
   - PAGE-A / PAGE-B: đọc `BE/.../content/service/PageContentService` xem giới hạn 64 KB tính **byte của JSON đã serialize** hay số ký tự (tiếng Việt nhiều byte: `.length` và đếm byte lệch nhau) rồi chép đúng, test bằng chuỗi có dấu.
   - FB: đọc `MyFeedbackService` xem `GET /me/feedbacks` trả gì cho khách còn chờ quyết định liên kết (BR-TK-19: kế hoạch mới phủ phía POST); mock chép đúng.
6. `FE/e2e/*.spec.ts` không nhắc `/review`, "Đánh giá dịch vụ" hay nhãn menu lễ tân (đã grep): đổi nhãn không làm vỡ spec nào.

## Thông điệp và giới hạn của BE (mock chép nguyên văn)

- **409:** bài "Không thể chuyển trạng thái Article từ X sang Y" (publish khi đang PUBLISHED; hide khi không PUBLISHED); feedback "Không thể chuyển trạng thái Feedback từ NEW sang RESOLVED". `errorCode` = `INVALID_STATE_TRANSITION`.
- **BR-BV-01:** "Đường dẫn bài viết đã tồn tại"; "Không đổi được đường dẫn sau lần xuất bản đầu tiên"; "Nội dung bài viết trống sau khi lọc". **BR-BV-02:** "Bài viết đã từng xuất bản, chỉ ẩn được" (xóa bài có `firstPublishedAt`). **BR-BV-04:** "Chuyên mục còn N bài viết, chỉ ẩn được".
- **400 `VALIDATION_FAILED`:** "Tên chuyên mục đã tồn tại", "Đường dẫn chuyên mục đã tồn tại", "Nội dung trang phải là một đối tượng JSON", "Nội dung trang tối đa 64 KB", "Ngày bắt đầu không được sau ngày kết thúc".
- **Độ dài / định dạng:** slug `^[a-z0-9]+(?:-[a-z0-9]+)*$`; tiêu đề ≤ 250; slug bài ≤ 270; slug chuyên mục ≤ 120; tên chuyên mục ≤ 100; tóm tắt ≤ 500; ảnh bìa ≤ 500 và `^https://\S+$`; tác giả ≤ 100; `title` trang ≤ 250.
- **Bài (admin):** `GET /articles` sắp `updatedAt DESC`, `q` ≤ 100 chỉ tìm tiêu đề, `categoryId` số dương, `status` sai → 400 `MALFORMED_REQUEST`; `ArticleSummary` chỉ có `categoryId` (UI ghép tên với danh sách chuyên mục). `PATCH`: trường vắng / null = giữ nguyên, `""` xóa ảnh bìa / tóm tắt. `POST` với `categoryId` không tồn tại → 404 (BE thật, hợp đồng không liệt kê). Gửi lại đúng slug hiện tại sau khi xuất bản là hợp lệ. `PATCH` chuyên mục chỉ `name`, `isHidden` (slug không đổi, A1).
- **Nội dung trang:** `GET /page-contents` theo thứ tự HOME_BANNER, ABOUT, POLICY, FAQ; `PUT /page-contents/{key}`: key lạ hoặc chữ thường → 404. `GET /public/pages/{key}` công khai (`{key, title?, content, updatedAt}`).
- **Feedback (gửi):** thứ tự BR-TK-19 ("Hồ sơ của bạn đang chờ quyết định liên kết…") → nội dung 10–2000 **code point** (NFC + strip) → điểm 1–5 → BRANCH_SERVICE thiếu chi nhánh → chi nhánh không ACTIVE 404 → quá 5/ngày [CFG `feedback.max_per_day`] "Bạn đã gửi đủ 5 feedback hôm nay, có thể gửi tiếp từ 00:00 ngày dd/MM/yyyy" (ngày theo giờ Việt Nam). `GET /me/feedbacks` mảng, không phân trang, mới nhất trước.
- **Feedback (xem):** SUPER_MANAGER xem tất cả; BRANCH_MANAGER chỉ chi nhánh mình (bỏ `branchId` = chi nhánh mình; `branchId` chi nhánh khác → 403 `ACCESS_DENIED_SCOPE_MISMATCH`; feedback không gắn chi nhánh chỉ SUPER_MANAGER mở được). `from` / `to` `yyyy-MM-dd` giờ Việt Nam, gồm hai đầu; `from > to` → 400. `createdAt DESC`. Resolve: ghi chú trống sau strip → 400 `BR-DG-04` "Vui lòng nhập ghi chú xử lý", ghi chú tối đa 2000; chỉ từ `SEEN`.
- **Thời điểm:** hợp đồng ghi `+07:00`, BE thật trả `Z`: định dạng theo giờ Việt Nam tường minh (`shared/utils/vn-time.ts`, `formatPublishedDate` ở `public-format.ts`), không phụ thuộc múi giờ máy.

## ASSUMPTION của T47 (hợp đồng im lặng)

- **Q1** cấu trúc nội dung 4 trang (quyết định 5).
- **Care Task:** (C1) sắp `dueDate` tăng dần rồi `careTaskId` tăng dần; `status` mặc định `OPEN`, không có giá trị "tất cả"; `dueFrom` / `dueTo` gồm hai đầu; (C2) hoàn tất thiếu `result` / sai enum → 400 `MALFORMED_REQUEST` / `VALIDATION_FAILED` theo cách mock khác xử lý body; `note` trống sau strip → 400 `BR-TB-05`; (C3) hủy thiếu / quá 300 ký tự `reason` → 400 `VALIDATION_FAILED`; (C4) task của chi nhánh khác → 403 `ACCESS_DENIED_SCOPE_MISMATCH` (theo 00-method §3.3); (C5) hoàn tất / hủy tay ghi `handledBy` = người gọi và `handledAt` = bây giờ; hủy của hệ thống để `handledBy` / `handledAt` null và `cancelReason` do hệ thống đặt (seed "Đã tiêm lại (BR-TB-03)"); (C6) 409 message "Không thể chuyển trạng thái CareTask từ DONE sang DONE"; (C7) vai trò khác lễ tân (kể cả BRANCH_MANAGER, SUPER_MANAGER) → 403 `ACCESS_DENIED`; (C8) `note` tối đa 500 ký tự (giới hạn UI, hợp đồng không có).
- Khách của `GET /me/feedbacks` chỉ thấy feedback của chính mình (owner scope, ADR-0006).
- Seed feedback đủ NEW / SEEN / RESOLVED, có cả `WEBSITE` không gắn chi nhánh (chỉ SUPER_MANAGER xem).

## Phân việc (file không chồng nhau)

**Do tôi làm trước khi giao agent:** khung rỗng (stub) của 4 trang admin; đăng ký route trong `App.tsx`; mục menu `ADMIN_MENU` + sửa `staff-menu.test.ts` / `StaffSidebar.test.tsx` / `App.routes.test.tsx`; đăng ký `feedbackRoutes`, `pageContentRoutes` (file stub rỗng) trong `mock-api.ts`. **Agent không sửa `App.tsx`, `staff-menu.ts`, `mock-api.ts`, `queryKeys.ts`** (hook tự giữ key cục bộ; dữ liệu công khai dùng khóa bắt đầu bằng `['public', …]`).

| WS | Việc | File sở hữu |
|---|---|---|
| **ART** (UC81) | Mock admin bài + chuyên mục (CRUD, publish / hide, bộ lọc HTML), types, api, hooks, trang `/admin/articles/:tab?` (tab Bài viết, Chuyên mục; editor + xem trước), test, đột biến | `shared/types/content.ts` (mới), `shared/api/content.api.ts` (thêm hàm admin), `shared/hooks/useArticles.ts` (mới), `mock/content.seed.ts`, `content.mock.ts`, `content.mock.test.ts`, `content-html.ts` (+test), `pages/admin/AdminArticlesPage.tsx`, `pages/admin/articles/*` |
| **PAGE-A** (UC21 dữ liệu + công khai) | `shared/constants/page-content.ts` (zod + mặc định), types, `page-content.api.ts`, hooks (`usePublicPage`, hook admin), mock `page-content.mock.ts` (GET / PUT admin + `GET /public/pages/:key`), nối `HomePage`, `AboutPage`, `LegalPage`, `HeroBanner` đọc nội dung trang (+ gỡ link "Xem tất cả đánh giá Google" khỏi HeroBanner), test | `shared/types/page-content.ts`, `shared/api/page-content.api.ts`, `shared/hooks/usePageContent.ts`, `shared/constants/page-content.ts`, `mock/page-content.mock.ts` (+test), `pages/customer/HomePage.tsx|.module.css`, `home.mock.ts`, `components/customer/HeroBanner.tsx`, `pages/about/AboutPage.tsx`, `pages/legal/LegalPage.tsx` (+ test của chúng) |
| **PAGE-B** (UC21 giao diện admin, chạy sau PAGE-A) | Trang `/admin/page-contents`: 4 tab, form có cấu trúc theo từng khóa, nạp mặc định khi `{}`, lưu `PUT`, kiểm 64 KB, xem lại | `pages/admin/AdminPageContentsPage.tsx`, `pages/admin/page-contents/*` (+ test) |
| **FB** (UC83, UC84) | Mock feedback, types, api, hooks; trang khách `/review` ("Góp ý của tôi"); trang admin `/admin/feedbacks`; đổi nhãn "Đánh giá dịch vụ" ở `SiteHeader.tsx` | `shared/types/feedback.ts`, `shared/api/feedback.api.ts`, `shared/hooks/useFeedback.ts`, `mock/feedback.mock.ts` (+test), `pages/customer/ReviewsPage.tsx` (+test), `pages/admin/AdminFeedbacksPage.tsx` (+test), `shared/components/layout/SiteHeader.tsx` (chỉ nhãn link) |
| **CARE** (UC87) | Types, api, hooks, mock Care Task (seed + GET list / GET / complete / cancel) trong `care.mock.ts`, trang `/admin/care-tasks`, cập nhật `FE/.env.example` (`/api/care-tasks`: BE chưa có, mock đã có) | `shared/types/care.ts`, `shared/api/care.api.ts`, `shared/hooks/useCareTasks.ts`, `mock/care.mock.ts` (+test), `pages/admin/AdminCareTasksPage.tsx` (+test), `FE/.env.example` |

## Kỷ luật chung cho mọi agent

- Test viết **trước**, thấy đỏ đúng lý do, rồi code (red-green). Chỉ chạy test file của mình: `npx vitest run <file…>` (máy tải làm ca `App.shell` flaky), cộng `npx tsc --noEmit`, `npm run lint`. Lỗi tsc ở file của agent khác thì bỏ qua.
- **Đột biến** tự kiểm: sửa một chỗ → chạy test liên quan → phải đỏ → hoàn nguyên, `cmp` với bản sao. **Máy không có Python**: dùng script node thay chuỗi duy nhất (kiểm "đã áp dụng": đếm khớp = 1) và so `cmp`; nhớ `/tmp` của Git Bash khác `C:\tmp` đối với node (ghi file tạm vào thư mục Temp qua `$TEMP` hoặc đường dẫn tuyệt đối).
- **Không cần** `afterAll(() => ScrollTrigger.killAll())` trong test: `killAll` KHÔNG dừng interval của GSAP; `src/test/setup.ts` đã dọn mọi `setInterval` của file test (xem `src/test/intervals.ts`, CLAUDE.md).
- Không `git add / commit / push`. Không thêm dependency. Không sửa `docs/` (tôi viết). Không đổi số lượng seed của staff / product / branch (nhiều test đếm theo seed). Không sửa file của WS khác.
- Chép đúng luật + thông điệp của BE khi đã có (mục trên); chỗ im lặng thì ghi ASSUMPTION ở đầu hàm mock.
- Định dạng thời gian: giờ Việt Nam tường minh; không để test phụ thuộc múi giờ máy.
- Báo cáo cuối (≤ 700 từ): file tạo / sửa; số test + kết quả chạy; ASSUMPTION thực sự dùng; bảng đột biến; bảng ca kiểm thử tay `# | Tài khoản | Làm | Kỳ vọng | Test tự động` (8–14 hàng); điểm lệch / để lại. Nếu có chạy Playwright: Chromium cần `chromium.launch({ channel: 'chromium' })`; phiên mock đăng nhập bằng `localStorage['petcare-session']` như `e2e/session.ts`; dev server có thể đã chạy ở cổng 5173 (dùng lại, đừng tắt).

## Kiểm chứng (tôi chạy ở cuối)

`npx tsc --noEmit` · `npm run lint` · `npx vitest run` (cả bộ, thoát mã 0, không "Unhandled Errors") · `npm run build` · Playwright xem các trang mới ở 1280 và 390 px (`/admin/*` bằng phiên mock). Test case: `docs/testcases/T47-fe.md`.
