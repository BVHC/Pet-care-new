# content — 9 API

> Phần chung (tải, môi trường, dữ liệu, tiêu chí): [00-tong-quan.md](./00-tong-quan.md).

**Mục tiêu:** đo trang tin tức công khai (đọc nhiều, có cache) cùng bình luận và feedback (không cache).

## 1. API

| Mã | Endpoint | Vai trò gọi | Loại | Cache | Status | Vì sao chọn |
|---|---|---|---|---|---|---|
| BV-01 | `GET /api/public/articles` | Không đăng nhập | read | Có | 200 | Trang danh sách bài |
| BV-02 | `GET /api/public/articles/{slug}` | Không đăng nhập | read | Có | 200 | Đọc bài |
| BV-03 | `GET /api/public/article-categories` | Không đăng nhập | read | Có | 200 | Thanh chuyên mục |
| BV-04 | `GET /api/public/pages/{key}` | Không đăng nhập | read | Có | 200 | Banner, giới thiệu, chính sách |
| BV-05 | `GET /api/public/articles/{slug}/comments` | Không đăng nhập | read | Không | 200 | Tải kèm mỗi lần đọc bài |
| BV-06 | `POST /api/me/articles/{articleId}/comments` | Khách | write | — | 201 | Bình luận |
| BV-07 | `POST /api/me/feedbacks` | Khách | write | — | 201 | Góp ý |
| BV-08 | `GET /api/me/feedbacks` | Khách | read | Không | 200 | Góp ý đã gửi |
| BV-09 | `GET /api/feedbacks` | Quản lý chi nhánh, quản lý chuỗi | read | Không | 200 | Theo dõi phản hồi |

## 2. Luồng

**Luồng A — độc giả, 450 VU** (`kh0001`–`kh0450`), mỗi lượt:

1. BV-04 với `HOME_BANNER` (50 % số lượt) hoặc `ABOUT` / `POLICY` / `FAQ` (20 %).
2. BV-03, BV-01 (`size=10`, `page` 0–4, một phần kèm `categorySlug`).
3. Hai lần: BV-02 rồi BV-05 (`size=20`). 80 % vào 20 bài mới nhất.
4. Theo hạn mức ở mục 3: BV-06, BV-07, và BV-08 sau khi gửi feedback.

**Luồng B — quản lý, 50 VU:** BV-09, `size=20`, một nửa lọc theo `topic` hoặc khoảng ngày; 40 VU quản lý chi nhánh, 10 VU quản lý chuỗi.

## 3. Dữ liệu và va chạm

- **Hạn mức bình luận: 10 / khách / giờ**, vượt thì 429. Mỗi VU gửi tối đa 8 bình luận trong cả lần chạy, rải đều.
- **Hạn mức feedback: 5 / khách / ngày**, vượt thì 400 `BR-DG-01`. Mỗi VU gửi tối đa 4.
- VU tự đếm và dừng khi đủ hạn mức. Tổng tối đa 3 600 bình luận và 1 800 feedback, đủ mẫu để tính p95.
- Feedback 10–2 000 ký tự; chủ đề `BRANCH_SERVICE` phải kèm `branchId`. Gửi feedback không cần có lượt khám trước.
- Bình luận mới dồn vào các bài đang đọc nhiều. BV-05 chỉ lấy trang 0, sắp cũ nhất trước, nên kích thước phản hồi không đổi.
- Bốn trang tĩnh đã có sẵn từ migration V21 nhưng nội dung rỗng (`{}`). Seed cần điền nội dung có độ dài thực tế.

## 4. Tiêu chí và điểm nghẽn dự đoán

| Điểm nghẽn | Dấu hiệu cần xem |
|---|---|
| BV-05 không cache và gọi thêm tên khách, trong khi được gọi nhiều ngang BV-02 | p95 của BV-05 cao hơn BV-02 nhiều lần |
| BV-02 trả nội dung bài dài | Băng thông, thời gian giải mã cache |
| Cache hết hạn đồng loạt mỗi 3 phút | Đỉnh độ trễ lặp lại |
| BV-06, BV-07 đếm số đã gửi trước khi ghi | p95 ghi tăng khi bảng lớn dần |

Báo riêng nhóm có cache (BV-01 đến BV-04) và nhóm không cache.
