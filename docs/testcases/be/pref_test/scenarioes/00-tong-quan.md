# Kịch bản performance test — tổng quan

> Viết ngày 22/12/2026, đối chiếu với mã nguồn nhánh `manh` @ `9b766e23`. Đây là **tài liệu kịch bản**: script và seed bổ sung đã viết ở [`../scripts/`](../scripts/README.md) nhưng chưa chạy, chưa có lần đo nào theo tài liệu này. Phương pháp chung và công cụ: [ADR-0172](../../../../adr/0172-performance-test-k6.md), [`BE/scripts/perf/README.md`](../../../../../BE/scripts/perf/README.md).

## 1. Phạm vi: 90 API, 9 module

| Module | File | Số API | Đọc | Ghi / xác thực | Tiền tố mã |
|---|---|---|---|---|---|
| identity | [identity.md](./identity.md) | 7 | 4 | 3 | ID |
| customer | [customer.md](./customer.md) | 11 | 7 | 4 | KH |
| catalog | [catalog.md](./catalog.md) | 7 | 7 | 0 | SP |
| appointment | [appointment.md](./appointment.md) | 6 | 3 | 3 | LH |
| visit | [visit.md](./visit.md) | 14 | 6 | 8 | KB |
| boarding | [boarding.md](./boarding.md) | 12 | 6 | 6 | LT |
| shop | [shop.md](./shop.md) | 13 | 5 | 8 | SH |
| content | [content.md](./content.md) | 9 | 7 | 2 | BV |
| payment (gồm thu ngân) | [payment.md](./payment.md) | 11 | 6 | 5 | TT |
| **Tổng** | | **90** | **51** | **39** | |

- Chọn API theo hai tiêu chí: người dùng gọi thường xuyên, hoặc nằm trên luồng tiền / kho / khám bệnh.
- `payment.md` gộp module `payment` (cổng online) và phần thu ngân của module `sales`.
- `POST /api/payments/preview` chỉ đọc (không ghi gì) nên xếp vào nhóm đọc.
- Không đo: đăng ký, quên mật khẩu, OTP, Google, VNPay / Stripe thật, chatbot AI.

## 2. Mức tải và lịch chạy

| Mục | Giá trị |
|---|---|
| Số lần | Mỗi module **chạy riêng, 1 lần**. Không có bài trộn 9 module |
| Tải | **500 VU**, mô hình đóng (`ramping-vus`) |
| Thời gian | Khởi động 1 phút với 20 VU → tăng 2 phút → **giữ 15 phút** → giảm 1 phút (19 phút) |
| Think time | Ngẫu nhiên 1–3 giây sau mỗi thao tác |
| Giữa hai module | Dựng lại volume và seed lại, để module sau không chịu dữ liệu của module trước |
| Khung giờ | 08:00–22:30 giờ VN. Lần chạy không được qua nửa đêm |

Thứ tự đề xuất: catalog → content → identity → customer → appointment → visit → boarding → shop → payment (đọc trước, ghi sau). Tổng khoảng 3–4 giờ gồm seed.

Think time trung bình 2 giây nên 500 VU tạo tối đa khoảng 250 request / giây; độ trễ càng cao thì con số này càng thấp.

## 3. Môi trường

Stack `petcare-perf`, cấu hình **C2**.

| Thành phần | Giá trị |
|---|---|
| Hikari | 30 kết nối |
| CPU backend | **2,5**. `run.ps1` ghi C2 = 2 CPU nhưng `docker-compose.perf.yml` ghi đè bằng `PERF_BACKEND_CPUS` (mặc định 2,5). Giữ 2,5 để so được với lần đo 13/12 |
| RAM backend | 1 280 MB |
| Redis | 0,5 CPU, cache bật (TTL 3 phút) |
| Rate limit | Tắt: mọi VU đi từ một IP |
| Job nền | Giữ lịch mặc định, như hệ thống thật |
| AI | Tắt |
| `session.access_ttl_minutes` | **720** (mức tối đa). Mặc định 10 phút, ngắn hơn lần đo |
| `appointment.min_lead_hours` | 0 (seed hiện có đã đặt) |
| VietQR / SePay | `VIETQR_BANK_BIN`, `VIETQR_ACCOUNT_NO`, `SEPAY_WEBHOOK_API_KEY` đặt giá trị giả. Không gọi ra ngoài |

## 4. Token tạo trước

1. Sau khi seed, script chuẩn bị đặt `session.access_ttl_minutes = 720`, rồi mới đăng nhập. Token cấp trước khi đổi vẫn giữ hạn cũ.
2. Đăng nhập lần lượt mọi khách và nhân viên, ghi access token vào `tokens.json`. File này phải nằm trong `.gitignore`.
3. k6 đọc file lúc khởi động. Mỗi VU khách dùng một tài khoản riêng; vài VU nhân viên dùng chung một token.
4. Không VU nào gọi refresh hay logout trên token dùng chung. Refresh token chỉ dùng một lần, dùng lại thì cả phiên bị thu hồi (ADR-0091).
5. Phiên sống 12 giờ. Seed lại DB thì phải tạo lại token.

Module identity tự đăng nhập bằng phiên riêng nên không ảnh hưởng token dùng chung.

## 5. Dữ liệu nền

VU `v` thuộc chi nhánh `v % 5`, tức 100 VU / chi nhánh.

| Dữ liệu | Số lượng | Trạng thái |
|---|---|---|
| Chi nhánh mở 00:00–23:59 | 5 | Có sẵn |
| Khách có tài khoản, 3 thú / khách | 600 (dùng 500) | Có sẵn |
| Khách tại quầy, 2 thú / khách | 5 000 | Có sẵn |
| Bác sĩ / chăm sóc / quản lý mỗi chi nhánh | 6 / 2 / 1 | Có sẵn |
| Lễ tân mỗi chi nhánh | 20 | Có 4, **tăng** |
| Lượt khám cũ đã thanh toán | 20 000 | Có sẵn |
| Sản phẩm bán được trong shop | 1 000 | Có 120, **tăng** (`--products 1030`) |
| Vaccine / thuốc | 10 / 20 | Có sẵn |
| Lô hàng, 1 000 000 đơn vị / lô | 2 / mặt hàng / chi nhánh | Có sẵn, tăng theo sản phẩm |
| Quota đặt lịch | 1 000 / khung | Có sẵn |
| SUPER_MANAGER | 1 | **Thêm** |
| Chuồng mỗi chi nhánh | 100 chó + 100 mèo | **Thêm** (kèm 2 loại chuồng) |
| Mũi tiêm bắt buộc khi lưu trú, còn hạn | 1 / thú chó của khách có tài khoản | **Thêm** |
| Đặt chỗ lưu trú cũ | 2 000 | **Thêm** |
| Địa chỉ giao hàng | 1 / khách | **Thêm** |
| Phí giao hàng | 30 000 đ, miễn phí từ 500 000 đ | **Sửa** (mặc định 0 / 0) |
| Đơn online cũ, nhiều trạng thái | 5 000 | **Thêm** |
| Chuyên mục / bài viết đã đăng / bình luận | 8 / 200 / 20 mỗi bài | **Thêm** |
| Feedback cũ | 2 000 | **Thêm** |
| Lịch hẹn hôm nay / ngày mai | 100 / ngày / chi nhánh | **Thêm** (để LH-03, LH-04 ở quầy có dữ liệu) |

Các con số ở dòng "Thêm" là giả định cho đo tải, không phải số liệu kinh doanh.

## 6. Tiêu chí đạt

| Chỉ số | Ngưỡng |
|---|---|
| p95 API đọc | ≤ 1 000 ms |
| p95 API ghi | ≤ 2 000 ms |
| p99 mọi API | ≤ 5 000 ms |
| Lỗi 5xx | < 0,1 % |
| Status ngoài dự kiến | < 1 % |

- Chỉ tính pha giữ tải 15 phút. Bỏ khởi động, tăng và giảm.
- Tiêu chí áp cho từng nhóm đọc / ghi của module. Báo cáo kèm p50 / p95 / p99 của từng API.
- API có dưới 200 mẫu thì ghi "không đủ mẫu", không kết luận về p95 / p99.
- Ba ngưỡng thời gian được đổi ngày 24/12/2026, sau khi đã đo. Trước đó là 500 / 1 000 / 2 000 ms theo ADR-0172 D20; bộ đo hỗn hợp `BE/scripts/perf` vẫn dùng ngưỡng cũ.
- Đây là ngưỡng giả định đã được duyệt; đặc tả không quy định hiệu năng cho các API này.

**Nhãn request:** `read`, `write`, `auth` (login / refresh / logout) và `support` (bước phụ của module khác). Nhóm `auth` chỉ tính tiêu chí ở module identity, theo ngưỡng ghi. Nhóm `support` luôn báo riêng, không tính vào 90 API.

## 7. Lần đo hợp lệ

Hợp lệ khi: CPU máy chạy k6 trung bình ≤ 90 %, máy cắm sạc, không bị gián đoạn, luồng hỏng do dữ liệu hoặc giờ chạy ≤ 1 %. Không hợp lệ thì chạy lại và ghi lý do.

**Trượt ngưỡng vẫn là kết quả hợp lệ.** Lần đo hỗn hợp 13/12 (C2, 500 VU) có p95 phía BE 2 452 ms, nên một số module có thể trượt.

Mỗi lần đo lưu: `summary.json`, `server.json` (Hikari, CPU, heap, GC), `report.html`, `env.txt`. Bản tóm tắt đặt ở `docs/testcases/be/pref_test/results/`.

## 8. Giới hạn cần ghi trong báo cáo

- Mỗi module chỉ chạy 1 lần nên không biết độ dao động giữa các lần.
- Mỗi module chạy riêng nên không thấy tranh chấp giữa các module, ví dụ đặt lịch và đặt lưu trú cùng khóa một chi nhánh.
- k6 và Docker chung một máy: kết quả là cận dưới, không phải năng lực máy chủ thật.
- Token sống 720 phút nên số đo không gồm chi phí refresh định kỳ, trừ module identity.
- 500 VU trên 5 chi nhánh dày hơn nhiều một phòng khám thật. Đây là bài đo giới hạn, không mô phỏng ngày làm việc.

## 9. Việc cần làm ở đợt viết script

1. Mở rộng `seed_perf.py` theo mục 5.
2. Viết bước tạo `tokens.json`.
3. Viết 9 kịch bản k6, dùng lại `k6/lib/common.js`; thêm pha khởi động (`single.js` hiện chưa có).
4. Thêm biến VietQR / SePay giả vào `docker-compose.perf.yml`.
5. Chạy thử mỗi kịch bản với 1 VU, đạt 100 % status mong đợi rồi mới đo 500 VU.
