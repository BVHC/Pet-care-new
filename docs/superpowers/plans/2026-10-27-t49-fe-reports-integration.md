# T49 FE — Báo cáo (UC89) + tích hợp API thật toàn bộ luồng, fix UI

> Mọi thay đổi **chưa commit**; không `git add` / commit / push trừ khi người dùng bảo. Không responsive (chỉ 1280 px). Chạy vitest `--maxWorkers=4`.

**Tiền đề (đo từ mã 27/10):** hàng T49 trong `docs/time.md` đã lỗi thời. Bàn Lễ tân / Phòng khám / Grooming đã chạy trên contract API (T35–T37). `clinic-db` chỉ còn nuôi dashboard (`useDashboardSummary`), `useClinicSync` (StaffShell), `useResetDemo`. Code chết `clinic.api` / `useClinic` để T57.
**BE thật chưa có:** module `report` (T44), boarding #13–22 (T42/T43), Care Task (T39), notification settings (D025), health-record #21 (T28b), sales #11. => tiêu chí "tắt mock, mọi màn gọi API thật" **không thể đạt đủ**; ghi từng màn bị task nào chặn, không đánh DONE giả.

## Workstream

| WS | Việc | File chính |
|---|---|---|
| A1 | Mock `/api/reports/*` (7 endpoint, không trạng thái) + test + đột biến | `shared/api/mock/report.mock.ts`, `mock-api.ts` |
| A2 | Trang `/admin/reports` viết lại (UC89), bỏ nút xuất file (BR-BC-03 đóng băng danh mục) | `pages/admin/AdminReportsPage.tsx` (+ `reports/`) |
| B | Dashboard bỏ `clinic-db`; 4 route ẩn → `<Navigate>` về bàn làm việc; `/admin/invoices` → chuyển về trang đã có, bỏ mục menu | `AdminDashboardPage.tsx`, `App.tsx`, `staff-menu.ts`, `useWorkspaceSignals.ts` |
| C1/C2 | So sánh tĩnh FE ↔ BE thật (đường dẫn, query, body, response, nullable) cho endpoint BE ĐÃ có → bảng lệch | báo cáo `.md` trong thư mục này (chỉ đọc code) |
| D | Chạy thật: Postgres tạm 5433 `petcare_seed`, BE 8081, `VITE_API_MOCK=false`, Playwright 1280 | sau A–C |

Cổng ghép: `shared/types/report.ts`, `shared/api/report.api.ts`, `shared/hooks/useReports.ts` (tôi viết trước, không đổi chữ ký).

## Quy ước mock báo cáo
Thứ tự: 401 → 400 malformed (thiếu / sai dạng from, to) → 403 vai trò (chỉ SUPER_MANAGER, BRANCH_MANAGER) → 403 phạm vi `BR-BC-01` → 400 `BR-BC-01` (from > to, kỳ > 12 tháng). Không trạng thái localStorage. Thất thu chỉ Order hủy theo BR-BH-05; **loại Order hủy qua `abort-checkout`** (phiên trả thú lưu trú).
