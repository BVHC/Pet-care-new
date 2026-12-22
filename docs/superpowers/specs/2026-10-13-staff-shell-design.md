# Thiết kế: Khung chung khu nhân viên (StaffShell) — sidebar không nhảy

- **Ngày:** 2026-10-13 · **Trạng thái:** chờ review · **Người dẫn:** Hiến (FE-1)
- **Task liên quan** (`docs/time.md`): T5 (layout Nhân viên / Admin), T36–T37 (bàn làm việc trên `clinic-db`), T57 (gỡ trang cũ — ở đây chỉ ẩn khỏi menu), T34 (trung tâm thông báo nhân viên — chưa làm).
- **Đi trước:** sửa lỗi màu dark mode ngày 13/10 (chưa commit): `index.css` có `@custom-variant dark (&:where(.dark, .dark *))`, `useTheme` là nguồn theme duy nhất; test `e2e/theme.spec.ts`, `src/app/App.theme.test.tsx`.
- **Sau spec này:** phần 3 — redesign từng bàn làm việc (Lễ tân, Phòng khám, Grooming, Tổng quan), spec riêng.

## 1. Vấn đề

1. `/staff/*` dùng `components/staff/WorkspaceLayout.tsx` (sidebar 232px, token `--ws-*`), `/admin/*` dùng `components/admin/AdminLayoutWrapper.tsx` + `AdminLayout.tsx` (sidebar 256px, header riêng, token `--text-*`/`--bg-*`). Chuyển "Quầy lễ tân" ↔ "Quản trị" là gỡ khung này, dựng khung kia: độ rộng, menu, màu đều đổi.
2. Hai bảng màu: admin xám lạnh / tối navy (`--color-bg-*`), bàn làm việc xám xanh / tối xanh đen (`--ws-*`).
3. Năm trang admin cũ — `/admin/queue`, `/admin/pos`, `/admin/exam`, `/admin/vaccination`, `/admin/grooming` — chạy mảng mock cứng ("Nguyễn Văn A"), trùng việc với bàn làm việc (T36, T37) và lệch dữ liệu với `clinic-db`.
4. Rời khu nhân viên bằng điều hướng trong SPA, `<html>` vẫn giữ `.dark`: body trang khách nền `#1a1d27`, chữ `#f9fafb` (đo bằng Playwright 13/10). Trang chủ chưa vỡ vì tự đặt màu, trang nào ăn màu body sẽ vỡ.
5. Khi sai role, `RequireRole` trong `AdminLayout` thay cả khung bằng trang 403, mất sidebar.

## 2. Mục tiêu và phạm vi

Một khung duy nhất cho mọi trang nhân viên: sidebar đứng yên khi chuyển giữa bàn làm việc và trang quản trị, một bảng màu, một chỗ giữ theme.

**Trong phạm vi**
- Layout route `StaffShell` bọc `/staff/*` và `/admin/*` (trừ `/admin/login`).
- Sidebar chung theo role, thu gọn thành rail, bản mobile (drawer + thanh đáy).
- Ẩn 5 trang trùng khỏi menu; trỏ token admin sang token ws trong shell; theme gắn với khu nhân viên.

**Ngoài phạm vi**
- Restyle nội dung từng trang admin, redesign bàn làm việc (phần 3).
- Xóa route/file trang cũ (T57), trung tâm thông báo + chuông (T34).
- Đổi URL, đổi phân quyền, đổi nghiệp vụ.

**Thành công khi**
- Đi qua lại `/staff/reception` ↔ `/admin/dashboard` (bấm hoặc Alt+n): sidebar là cùng một node DOM, vị trí và độ rộng không đổi.
- Trang admin và bàn làm việc cùng tông màu ở cả sáng lẫn tối.
- Toàn bộ test hiện có xanh; test mới ở §9 xanh.

## 3. Quyết định đã chốt

| # | Quyết định | Lý do |
|---|---|---|
| Q1 | Kiểu A: một sidebar đầy đủ dùng chung (bàn làm việc ở trên, mục quản trị theo role ở dưới), thu gọn được thành rail 64px | Hiến chọn 13/10; khung không bao giờ remount, mô hình dễ hiểu nhất |
| Q2 | Ẩn 5 trang trùng khỏi menu bằng cờ `hidden`, giữ route và quyền | Hiến chọn 13/10; URL cũ vẫn mở được, xóa hẳn để T57 |
| Q3 | Bỏ header trên cùng của admin | Bàn làm việc thêm ~64px chiều cao; lời chào/role xuống chân sidebar; chuông đang giả (chưa có T34); menu cài đặt thay bằng nút ở chân |
| Q4 | Trỏ token admin (`--bg-*`, `--text-*`, `--border-*`) sang `--ws-*` khi đang trong shell | Mọi trang admin tự cùng tông với bàn làm việc, không sửa từng trang |
| Q5 | Shell giữ `useTheme` một lần; rời khu nhân viên thì gỡ `.dark` | Theme là của khu nhân viên, không rò sang trang khách |
| Q6 | Không animation khi đổi trang; thu gọn/mở sidebar 200ms, tắt khi `prefers-reduced-motion` | Điểm chính của khung là đứng yên |

## 4. Kiến trúc

### 4.1 Route (`src/app/App.tsx`)

```tsx
<Route path="/staff" element={staffOnly(STAFF_ROLES, <StaffHome />)} />     // giữ
<Route path="/admin" element={staffOnly(STAFF_ROLES, <StaffHome />)} />     // giữ
<Route path={ROUTES.staffLogin} element={<AdminLoginPage />} />            // giữ, ngoài shell
<Route element={staffOnly(STAFF_ROLES, <StaffShell />)}>
  <Route path={WORKSPACE_PATHS.reception} element={staffOnly(WORKSPACE_ROLES.reception, <ReceptionWorkspacePage />)} />
  <Route path={WORKSPACE_PATHS.doctor} element={staffOnly(WORKSPACE_ROLES.doctor, <DoctorWorkspacePage />)} />
  <Route path={WORKSPACE_PATHS.grooming} element={staffOnly(WORKSPACE_ROLES.grooming, <GroomingWorkspacePage />)} />
  <Route element={<AdminGuard />}>                                          {/* RequireRole(rolesForPath(pathname)) */}
    <Route path="/admin/dashboard" element={<AdminDashboardPage />} />
    {/* …mọi route /admin/* hiện có, URL giữ nguyên */}
  </Route>
</Route>
```

403 của `staffOnly` và `AdminGuard` hiện trong vùng nội dung, sidebar vẫn còn.

### 4.2 Tệp

| Tệp | Việc |
|---|---|
| `components/staff/StaffShell.tsx` (mới, thay `WorkspaceLayout.tsx`) | Khung: sidebar desktop, header + drawer + thanh đáy mobile, vùng nội dung (§6), `useTheme`, `data-ws-zone`, `data-staff-shell`, hotkey, `useClinicSync`, `useHandoffNotices`, `ShortcutHelp`, `LiveRegion`, `WorkspaceErrorBoundary` + `Suspense` |
| `components/staff/StaffSidebar.tsx` (mới) | Nội dung sidebar (§5), dùng chung cho desktop, rail và drawer |
| `shared/constants/staff-menu.ts` (mới) | Chuyển `ADMIN_MENU`, `MenuItem`, `MenuSection`, `rolesForPath` từ `components/admin/AdminLayout.tsx`; thêm `hidden?: true`; bỏ nhóm "Bàn làm việc" và "Tổng quan" (sidebar dựng nhóm này từ `WORKSPACE_*`) |
| `shared/constants/workspaces.ts` | `WORKSPACE_LABELS.admin`: `'Quản trị'` → `'Tổng quan'` (trùng tên nhóm "Quản trị" trong menu) |
| `shared/hooks/useTheme.ts` | Unmount → gỡ `.dark` |
| `components/staff/workspace.css` | Thêm khối trỏ token ở §7 |
| Xóa | `components/staff/WorkspaceLayout.tsx`, `components/admin/AdminLayoutWrapper.tsx`, `components/admin/AdminHeader.tsx`, `components/admin/AdminLayout.tsx` (sau khi chuyển menu); giữ `components/admin/form-ui.tsx` |

`rolesForPath(path)`: tra workspace trước (`workspaceForPath` → `WORKSPACE_ROLES`), rồi `ADMIN_MENU` (kể cả mục `hidden`), không khớp thì `STAFF_ROLES`. Bắt buộc giữ: ADMIN mở `/admin/dashboard` vẫn 403 (hiện nhờ mục "Tổng quan" trong `ADMIN_MENU`).

`useHandoffNotices(current, user.id)` giữ theo trang như hiện nay: chỉ phát thông báo khi đang ở bàn tương ứng, trang admin không phát.

## 5. Sidebar

Rộng 240px, nền `--ws-surface`, viền phải `--ws-line`. Thứ tự từ trên xuống:

1. **Đầu:** logo `CatSticker.svg`, "Pet Care", ngày (`formatToday()`). Bấm logo → `homePathFor(role)`. Nút thu gọn/mở rộng nằm ở hàng này (bên phải logo; ở rail thì ngay dưới logo) — chân sidebar không đủ chỗ cho 6 nút trong 240px.
2. **Bàn làm việc** (`<nav aria-label="Bàn làm việc">`): `getAccessibleWorkspaces(role)` theo `WORKSPACE_ORDER`; mỗi mục có ô màu `.ws-swatch[data-zone]`, nhãn, gợi ý `Alt n`. Role không có bàn nào (ADMIN) → ẩn cả nhóm.
3. **Mục quản trị** (`<nav aria-label="Quản trị">`): các nhóm của `ADMIN_MENU` lọc theo role, bỏ mục `hidden`, nhóm rỗng thì ẩn. Nhãn nhóm là chữ nhỏ in hoa, không thu gọn từng nhóm; vùng nav tự cuộn khi dài.
4. **Cả phòng khám hôm nay**: 4 số (Chờ tiếp nhận, Đang chờ, Đang làm, Chờ thu tiền) như hiện nay; chỉ Lễ tân, QL chi nhánh, Bác sĩ, Chăm sóc (role có bàn khám/lễ tân/grooming). Tách thành component riêng để role khác không gọi hook dữ liệu.
5. **Chân:** tên, chức vụ; nút: Hồ sơ cá nhân (link `/admin/profile`, giữ tên "Hồ sơ cá nhân" — test đang dựa vào), sáng/tối, phím tắt (`?`), đặt lại dữ liệu demo (bấm 2 lần; chỉ role có ít nhất một bàn — ADMIN không có), đăng xuất.

**Mục đang mở:** nền `--ws-raised`, viền trong `--ws-line`, chữ đậm; `NavLink` tự gắn `aria-current="page"`. Mục quản trị khớp cả đường dẫn con (`/admin/branches/…` sáng "Chi nhánh").

**Menu theo role** (sau khi ẩn trang trùng):

| Role | Bàn làm việc | Mục quản trị |
|---|---|---|
| Lễ tân | Lễ tân · Tổng quan | Lịch hẹn, Đơn online · Hóa đơn, Thanh toán, Hoàn tiền · Kho hàng, Vaccine |
| Bác sĩ | Phòng khám · Tổng quan | — |
| Chăm sóc | Grooming · Tổng quan | — |
| QL chi nhánh | Lễ tân · Tổng quan | Hóa đơn, Thanh toán, Hoàn tiền · Kho hàng, Mua hàng, Vaccine · Nhân sự, Sự cố, Báo cáo · Chi nhánh, Người dùng |
| QL chuỗi | Tổng quan | Khuyến mãi, Thành viên · Sản phẩm & dịch vụ · Sự cố, Báo cáo · Chi nhánh, Người dùng, Trí tuệ nhân tạo |
| Admin | — | Kiểm toán · Người dùng |

Ẩn (`hidden`): Quầy POS, Hàng chờ, Khám & EMR, Tiêm chủng, Grooming (trang admin).

**Rail (64px):** chỉ còn ô màu / icon, nhãn thành `aria-label` + `title`; nhãn nhóm thành vạch ngăn; ẩn "Cả phòng khám hôm nay"; nút ở chân xếp dọc. Trạng thái lưu `localStorage['sidebar-collapsed']` (khóa đang dùng), đọc trong `try/catch`. Nút thu gọn có `aria-expanded`, tên "Thu gọn thanh bên" / "Mở rộng thanh bên".

**Mobile (< `lg`):** ẩn sidebar; thanh trên 48px có nút "Mở menu" và tên trang (nhãn bàn làm việc, hoặc nhãn mục menu khớp đường dẫn; trang ngoài menu như `/admin/profile` hiện "Pet Care"); drawer `Sheet` chứa sidebar bản đầy đủ, bấm mục thì đóng; thanh đáy chuyển bàn làm việc khi role có ít nhất một bàn.

## 6. Vùng nội dung

- **Bàn làm việc** (`workspaceForPath` là `reception`/`doctor`/`grooming`): cao full, không padding, `lg:overflow-hidden` — từng cột tự cuộn như hiện nay.
- **Trang admin** (mọi trang khác, kể cả `/admin/dashboard`): nền `--ws-canvas`, padding `p-4 lg:p-6`, cuộn dọc. Trang tự có tiêu đề.
- Link "Bỏ qua đến nội dung chính" và `main#ws-main` giữ như `WorkspaceLayout`.

## 7. Màu và theme

- Shell gắn lên `<html>`: `data-staff-shell` (luôn), `data-ws-zone` (chỉ ở bàn lễ tân/khám/grooming), `.dark` (theo `useTheme`). Unmount → gỡ cả ba.
- Trỏ token trong `workspace.css`; đặt trên `:root` để dialog/sheet render qua portal cũng ăn theo; độ ưu tiên (0,2,0) thắng `.dark` (0,1,0), còn `--ws-*` tự đổi theo `.dark`:

```css
:root[data-staff-shell] {
  --bg-primary: var(--ws-surface);
  --bg-elevated: var(--ws-surface);
  --bg-secondary: var(--ws-raised);
  --bg-tertiary: var(--ws-line);
  --text-primary: var(--ws-ink);
  --text-secondary: var(--ws-ink-2);
  --text-tertiary: var(--ws-ink-3);
  --border-color: var(--ws-line);
  --border-subtle: var(--ws-raised);
}
```

- Bỏ class `dark:` của khung admin cũ (đi cùng các tệp bị xóa). Ô icon KPI màu pastel trên dashboard giữ nguyên — phần 3.

## 8. Phím tắt, a11y, chuyển động

- `Alt+1…n` theo thứ tự nhóm "Bàn làm việc", `?` mở bảng phím tắt — ở mọi trang trong shell; tắt khi đang mở dialog (hành vi của `useHotkeys` hiện có).
- Landmark: `aside` chứa 2 `nav` có `aria-label`; `main#ws-main`.
- Không animation khi đổi trang. Thu gọn/mở: `transition-[width] duration-200`, `motion-reduce:transition-none`.
- Viền focus `--ws-focus` (đã có trong `.ws :focus-visible`).

## 9. Kiểm thử

**Giữ xanh:** toàn bộ vitest (414) và Playwright (16 passed, 5 skipped `screens`) hiện có — gồm 403 trong `App.routes.test.tsx`, link "Hồ sơ cá nhân" ở bàn làm việc (vitest + `e2e/profile.spec.ts`), "Về trang của tôi" ở 403 (`e2e/workspaces.spec.ts`), `e2e/theme.spec.ts`.

**Vitest mới** (`src/app/App.shell.test.tsx`, render `App` trong `MemoryRouter` như `App.routes.test.tsx`):
1. Lễ tân ở `/staff/reception` bấm "Tổng quan": sidebar trước và sau là cùng một node DOM.
2. Menu Lễ tân có "Lịch hẹn", không có "Hàng chờ", "Quầy POS"; menu Bác sĩ không có `nav` "Quản trị".
3. Lễ tân mở `/admin/queue` bằng URL vẫn thấy trang; Bác sĩ mở `/admin/pos` → 403 và sidebar vẫn hiện.
4. ADMIN mở `/admin/dashboard` → 403.
5. Bấm "Thu gọn thanh bên" → `localStorage['sidebar-collapsed'] === 'true'`; render lại vẫn là rail (có nút "Mở rộng thanh bên").
6. Từ trang nhân viên điều hướng sang `/` → `<html>` không còn `.dark` và `data-staff-shell`.

**E2e mới** (`e2e/shell.spec.ts`): QL chi nhánh ở `/staff/reception`, nhấn Alt+2 rồi Alt+1 — `boundingBox()` của sidebar không đổi và URL đổi đúng; ở chế độ tối, trang admin trong shell có nền tối (dùng lại cách đo của `theme.spec.ts`).

**Soát mắt:** chụp `/staff/reception`, `/staff/doctor`, `/staff/grooming`, `/admin/dashboard`, `/admin/branches` ở sáng/tối, 1440px và 390px (`SCREENS_DIR=… npx playwright test screens`, bổ sung trang admin vào `e2e/screens.spec.ts`).

## 10. Tài liệu cần cập nhật

- `CLAUDE.md` (gốc repo, mục Frontend): mô tả zone trong `App.tsx` — `StaffShell`, `ADMIN_MENU`/`rolesForPath` ở `shared/constants/staff-menu.ts`, cờ `hidden`.
- `docs/time.md`: ghi chú ở T5 (khung nhân viên dùng chung) và T57 (5 trang đã ẩn khỏi menu, còn route).

## 11. Rủi ro

- Trang admin cũ dùng `bg-white`, `text-gray-*` cứng sẽ không đổi theo token ở chế độ tối — đã như vậy trước đây, xử lý ở phần 3 hoặc T57.
- Gộp layout đổi thứ tự mount của hook dữ liệu sidebar (`useArrivals`, `useTodayVisits`, `usePendingOrders`) sang cả trang admin của role tuyến đầu — thêm 3 truy vấn mock định kỳ; chấp nhận được với `clinic-db` trong `localStorage`, xem lại khi nối API thật (T36).
