# Khung chung khu nhân viên (StaffShell) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Một khung `StaffShell` duy nhất cho `/staff/*` và `/admin/*`: sidebar mount một lần, không đổi khi chuyển giữa bàn làm việc và trang quản trị; một bảng màu; theme chỉ sống trong khu nhân viên.

**Architecture:** Layout route `StaffShell` (guard `STAFF_ROLES`) bọc route bàn làm việc (guard `WORKSPACE_ROLES` như cũ) và nhóm route admin (guard mới `AdminGuard` = `RequireRole(rolesForPath(pathname))`). Menu và quyền chuyển từ `components/admin/AdminLayout.tsx` sang `shared/constants/staff-menu.ts` (thêm cờ `hidden`). Shell gắn `data-staff-shell` lên `<html>` để `workspace.css` trỏ token admin sang token `--ws-*`. Xóa `WorkspaceLayout`, `AdminLayoutWrapper`, `AdminHeader`, `AdminLayout`.

**Tech Stack:** React 18, React Router 6 (`BrowserRouter` + `<Routes>`, không data router), Tailwind CSS v4, TanStack Query 5, Radix Dialog (`Sheet`), lucide-react, Vitest 3 + Testing Library (jsdom, `css: false`), Playwright (Chrome cài sẵn, dev server `:5173`).

**Spec:** `docs/superpowers/specs/2026-10-13-staff-shell-design.md`

Mọi lệnh chạy trong `FE/` (trừ khi ghi khác). Dev server phải chạy (`npm run dev`) trước khi chạy Playwright.

## Global Constraints

- URL không đổi; quyền theo actor UC không đổi; ADMIN mở `/admin/dashboard` → 403.
- Tên truy cập cố định (test dựa vào): `aside` "Thanh bên"; `nav` "Bàn làm việc", "Quản trị", "Chuyển bàn làm việc"; nút "Thu gọn thanh bên" / "Mở rộng thanh bên", "Mở menu", "Phím tắt", "Chế độ sáng" / "Chế độ tối", "Đặt lại dữ liệu demo", "Đăng xuất"; link "Hồ sơ cá nhân" → `/admin/profile`.
- Khóa `localStorage`: `theme`, `sidebar-collapsed` (giữ khóa cũ); mọi lần đọc/ghi bọc `try/catch`.
- Sidebar `w-60` (240px), rail `w-16` (64px); `transition-[width] duration-200 motion-reduce:transition-none`; không animation khi đổi trang.
- Nhãn bàn "admin" trong `WORKSPACE_LABELS`: `'Tổng quan'`.
- 5 mục `hidden: true`: `/admin/pos`, `/admin/queue`, `/admin/exam`, `/admin/vaccination`, `/admin/grooming`.
- Khối trỏ token đúng như spec §7 (`:root[data-staff-shell] { … }`).
- `npm run lint` chạy `--max-warnings 0`: file `.tsx` chỉ export component/type (luật `react-refresh/only-export-components`).
- Chữ trên UI tiếng Việt; comment theo giọng file xung quanh.
- Commit: chỉ khi người dùng đã cho phép, lên nhánh họ chỉ định.

## Review Focus

1. `localStorage` bị chặn (chế độ riêng tư) khi đọc/ghi `sidebar-collapsed` → shell vẫn chạy, rail đổi được trong phiên — test ở Task 4.
2. Trang con (`/admin/branches/3/hours`) → mục "Chi nhánh" vẫn là mục đang mở — test ở Task 3.
3. Alt+n khi đang mở dialog → không chuyển bàn (dialog giữ bàn phím) — test ở Task 4.
4. Mobile: bấm một mục trong drawer → drawer đóng, trang mở — test ở Task 4.
5. Role không có bàn nào (ADMIN) → không có nhóm "Bàn làm việc", không có thanh đáy, không có nút đặt lại demo — test ở Task 3 và Task 4.

## Trước Task 1 (nếu người dùng cho phép commit)

Bản sửa lỗi màu (13/10) và tài liệu đang nằm chưa commit; tách thành hai commit riêng trước khi bắt đầu:

```bash
git add src/index.css src/shared/hooks/useTheme.ts src/components/admin/AdminHeader.tsx src/components/admin/AdminLayoutWrapper.tsx src/pages/admin/AdminLoginPage.tsx src/app/App.theme.test.tsx e2e/theme.spec.ts
git commit -m "FE: dark: theo class .dark (@custom-variant), useTheme là nguồn theme duy nhất cho trang admin"
git add ../docs/superpowers/specs/2026-10-13-staff-shell-design.md ../docs/superpowers/plans/2026-10-13-staff-shell.md
git commit -m "docs: spec + plan khung chung khu nhân viên (StaffShell)"
```

---

### Task 1: Menu nhân viên chung (`staff-menu.ts`)

**Files:**
- Create: `FE/src/shared/constants/staff-menu.ts`
- Modify: `FE/src/shared/constants/workspaces.ts:19` (`admin: 'Quản trị'` → `'Tổng quan'`)
- Test: `FE/src/shared/constants/staff-menu.test.ts`

`components/admin/AdminLayout.tsx` vẫn giữ bản `ADMIN_MENU` cũ cho tới Task 4 (để app chạy được giữa các task).

**Interfaces:**
- Consumes: `workspaceForPath`, `WORKSPACE_ROLES`, `WORKSPACE_LABELS` (`shared/constants/workspaces.ts`); `STAFF_ROLES`, `Role` (`shared/types/auth.ts`).
- Produces:
  - `interface MenuItem { path: string; label: string; icon: ElementType; roles: readonly Role[]; hidden?: true }`
  - `interface MenuSection { section: string; items: MenuItem[] }`
  - `ADMIN_MENU: MenuSection[]`
  - `rolesForPath(path: string): readonly Role[]`
  - `menuFor(role: Role): MenuSection[]` — đã bỏ mục `hidden` và nhóm rỗng
  - `pageLabel(path: string): string`

- [ ] **Step 1: Viết test (đỏ)**

`FE/src/shared/constants/staff-menu.test.ts`:

```ts
import { describe, expect, it } from 'vitest';
import { STAFF_ROLES, type Role } from '../types/auth';
import { menuFor, pageLabel, rolesForPath } from './staff-menu';

const labels = (role: Role) => menuFor(role).flatMap((s) => s.items.map((i) => i.label));

describe('staff menu', () => {
  it('leaves the pages a workspace already covers out of the receptionist menu', () => {
    expect(labels('RECEPTIONIST')).toEqual(['Lịch hẹn', 'Đơn online', 'Hóa đơn', 'Thanh toán', 'Hoàn tiền', 'Kho hàng', 'Vaccine']);
  });

  it('gives vets and caretakers no back-office pages besides their workspace', () => {
    expect(menuFor('VET')).toEqual([]);
    expect(menuFor('CARETAKER')).toEqual([]);
  });

  it('keeps the hidden pages reachable by URL for the roles that had them', () => {
    expect(rolesForPath('/admin/queue')).toContain('RECEPTIONIST');
    expect(rolesForPath('/admin/pos')).not.toContain('VET');
  });

  it('keeps the technical admin out of the dashboard', () => {
    expect(rolesForPath('/admin/dashboard')).not.toContain('ADMIN');
  });

  it('gives a sub-page the roles of its menu entry', () => {
    expect(rolesForPath('/admin/catalog/products')).toEqual(['SUPER_MANAGER']);
  });

  it('lets any staff open a page outside the menu', () => {
    expect(rolesForPath('/admin/profile')).toEqual(STAFF_ROLES);
  });

  it('names the page for the phone top bar', () => {
    expect(pageLabel('/staff/doctor')).toBe('Phòng khám');
    expect(pageLabel('/admin/dashboard')).toBe('Tổng quan');
    expect(pageLabel('/admin/branches/3/hours')).toBe('Chi nhánh');
    expect(pageLabel('/admin/profile')).toBe('Pet Care');
  });
});
```

- [ ] **Step 2: Chạy, xác nhận đỏ**

Run: `npx vitest run src/shared/constants/staff-menu.test.ts`
Expected: FAIL — `Failed to resolve import "./staff-menu"`.

- [ ] **Step 3: Viết `staff-menu.ts` và đổi nhãn "Tổng quan"**

`FE/src/shared/constants/staff-menu.ts`:

```ts
import type { ElementType } from 'react';
import {
  Activity, BadgePercent, BarChart3, Bot, Boxes, Building2, CalendarClock, ClipboardList, Crown, ListOrdered,
  Package, Receipt, Scale, Scissors, ShieldAlert, ShoppingBag, Stethoscope, Syringe, Tags, Truck, UserCog, Warehouse,
} from 'lucide-react';
import { STAFF_ROLES, type Role } from '../types/auth';
import { WORKSPACE_LABELS, WORKSPACE_ROLES, workspaceForPath } from './workspaces';

export interface MenuItem {
  path: string;
  label: string;
  icon: ElementType;
  roles: readonly Role[];
  /** Trang cũ trùng việc với một bàn làm việc: không hiện trong menu; URL và quyền giữ nguyên tới T57. */
  hidden?: true;
}

export interface MenuSection {
  section: string;
  items: MenuItem[];
}

// Role theo actor của UC (docs/01-business-operations.md). A03 ADMIN chỉ quản trị kỹ thuật.
// Trang không có UC tương ứng ở v16 (đánh dấu "ngoài phạm vi") tạm để SUPER_MANAGER, gỡ ở T57.
// Bàn làm việc và Tổng quan không nằm ở đây: thanh bên dựng nhóm đó từ WORKSPACE_*.
export const ADMIN_MENU: MenuSection[] = [
  {
    section: 'Nghiệp vụ',
    items: [
      { path: '/admin/pos', label: 'Quầy POS', icon: ShoppingBag, roles: ['RECEPTIONIST', 'BRANCH_MANAGER'], hidden: true }, // UC66 — bàn Lễ tân
      { path: '/admin/appointments', label: 'Lịch hẹn', icon: CalendarClock, roles: ['RECEPTIONIST'] }, // UC39, UC40
      { path: '/admin/queue', label: 'Hàng chờ', icon: ListOrdered, roles: ['RECEPTIONIST', 'BRANCH_MANAGER', 'VET', 'CARETAKER'], hidden: true }, // UC45, UC46 — các bàn làm việc
      { path: '/admin/exam', label: 'Khám & EMR', icon: Stethoscope, roles: ['VET'], hidden: true }, // UC48 — bàn Phòng khám
      { path: '/admin/vaccination', label: 'Tiêm chủng', icon: Syringe, roles: ['VET'], hidden: true }, // UC49 — bàn Phòng khám
      { path: '/admin/grooming', label: 'Grooming', icon: Scissors, roles: ['CARETAKER'], hidden: true }, // UC52 — bàn Grooming
      { path: '/admin/orders', label: 'Đơn online', icon: Package, roles: ['RECEPTIONIST'] }, // UC65 (tầng 3)
    ],
  },
  {
    section: 'Thương mại',
    items: [
      { path: '/admin/invoices', label: 'Hóa đơn', icon: Receipt, roles: ['RECEPTIONIST', 'BRANCH_MANAGER'] }, // UC70, UC72
      { path: '/admin/payments', label: 'Thanh toán', icon: Scale, roles: ['RECEPTIONIST', 'BRANCH_MANAGER'] }, // UC70–72
      { path: '/admin/refunds', label: 'Hoàn tiền', icon: Scale, roles: ['RECEPTIONIST', 'BRANCH_MANAGER'] }, // UC68 (tầng 3)
      { path: '/admin/promotions', label: 'Khuyến mãi', icon: BadgePercent, roles: ['SUPER_MANAGER'] }, // ngoài phạm vi
      { path: '/admin/membership', label: 'Thành viên', icon: Crown, roles: ['SUPER_MANAGER'] }, // ngoài phạm vi
    ],
  },
  {
    section: 'Danh mục',
    items: [
      { path: '/admin/catalog', label: 'Sản phẩm & dịch vụ', icon: Tags, roles: ['SUPER_MANAGER'] }, // UC28–UC31
    ],
  },
  {
    section: 'Kho & Mua hàng',
    items: [
      { path: '/admin/warehouse', label: 'Kho hàng', icon: Warehouse, roles: ['BRANCH_MANAGER', 'RECEPTIONIST'] }, // UC75 (A06 chỉ xem), UC76
      { path: '/admin/purchasing', label: 'Mua hàng', icon: Truck, roles: ['BRANCH_MANAGER'] }, // UC73, UC74
      { path: '/admin/vaccines', label: 'Vaccine', icon: Boxes, roles: ['BRANCH_MANAGER', 'RECEPTIONIST'] }, // UC75
    ],
  },
  {
    section: 'Quản trị',
    items: [
      { path: '/admin/workforce', label: 'Nhân sự', icon: ClipboardList, roles: ['BRANCH_MANAGER'] }, // UC34–38 (tầng 3)
      { path: '/admin/incidents', label: 'Sự cố', icon: ShieldAlert, roles: ['SUPER_MANAGER', 'BRANCH_MANAGER'] }, // UC86 (tầng 3)
      { path: '/admin/reports', label: 'Báo cáo', icon: BarChart3, roles: ['SUPER_MANAGER', 'BRANCH_MANAGER'] }, // UC89
      { path: '/admin/audit', label: 'Kiểm toán', icon: Activity, roles: ['ADMIN'] }, // UC11
    ],
  },
  {
    section: 'Hệ thống',
    items: [
      { path: '/admin/branches', label: 'Chi nhánh', icon: Building2, roles: ['SUPER_MANAGER', 'BRANCH_MANAGER'] }, // UC12, UC14, UC33, UC42
      { path: '/admin/users', label: 'Người dùng', icon: UserCog, roles: ['ADMIN', 'SUPER_MANAGER', 'BRANCH_MANAGER'] }, // UC08, UC09
      { path: '/admin/ai', label: 'Trí tuệ nhân tạo', icon: Bot, roles: ['SUPER_MANAGER'] }, // tầng 3, chưa đặc tả
    ],
  },
];

function itemForPath(path: string): MenuItem | undefined {
  for (const section of ADMIN_MENU) {
    for (const item of section.items) {
      if (path === item.path || path.startsWith(item.path + '/')) return item;
    }
  }
  return undefined;
}

/** Role được mở một trang nhân viên: bàn làm việc theo WORKSPACE_ROLES, trang admin theo ADMIN_MENU (kể cả mục ẩn), còn lại mọi nhân viên. */
export function rolesForPath(path: string): readonly Role[] {
  const workspace = workspaceForPath(path);
  if (workspace) return WORKSPACE_ROLES[workspace];
  return itemForPath(path)?.roles ?? STAFF_ROLES;
}

/** Menu quản trị của một role: bỏ mục ẩn và nhóm rỗng. */
export function menuFor(role: Role): MenuSection[] {
  return ADMIN_MENU.map((section) => ({
    ...section,
    items: section.items.filter((item) => !item.hidden && item.roles.includes(role)),
  })).filter((section) => section.items.length > 0);
}

/** Tên trang trên thanh trên ở điện thoại. */
export function pageLabel(path: string): string {
  const workspace = workspaceForPath(path);
  if (workspace) return WORKSPACE_LABELS[workspace];
  return itemForPath(path)?.label ?? 'Pet Care';
}
```

`FE/src/shared/constants/workspaces.ts` — trong `WORKSPACE_LABELS`:

```ts
  admin: 'Tổng quan',
```

- [ ] **Step 4: Chạy, xác nhận xanh**

Run: `npx vitest run src/shared/constants/staff-menu.test.ts`
Expected: PASS (7 tests).

- [ ] **Step 5: Commit** (nếu người dùng đã cho phép)

```bash
git add src/shared/constants/staff-menu.ts src/shared/constants/staff-menu.test.ts src/shared/constants/workspaces.ts
git commit -m "FE: menu nhân viên chung staff-menu.ts, ẩn 5 trang trùng bàn làm việc"
```

---

### Task 2: Theme chỉ sống trong khu nhân viên (`useTheme`)

**Files:**
- Modify: `FE/src/shared/hooks/useTheme.ts`
- Test: `FE/src/shared/hooks/useTheme.test.ts`

**Interfaces:**
- Consumes: không.
- Produces: `useTheme(): { dark: boolean; toggle: () => void }` (chữ ký không đổi). Mới: gắn `.dark` trước khi vẽ (`useLayoutEffect`), gỡ `.dark` khi unmount.

- [ ] **Step 1: Viết test (đỏ)**

`FE/src/shared/hooks/useTheme.test.ts`:

```ts
import { renderHook } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { useTheme } from './useTheme';

beforeEach(() => document.documentElement.classList.remove('dark'));

describe('useTheme', () => {
  it('takes the dark theme off <html> when the staff area unmounts, keeping the choice', () => {
    localStorage.setItem('theme', 'dark');
    const { unmount } = renderHook(() => useTheme());
    expect(document.documentElement).toHaveClass('dark');

    unmount();

    expect(document.documentElement).not.toHaveClass('dark');
    expect(localStorage.getItem('theme')).toBe('dark');
  });
});
```

- [ ] **Step 2: Chạy, xác nhận đỏ**

Run: `npx vitest run src/shared/hooks/useTheme.test.ts`
Expected: FAIL — `Expected the element not to have class: dark`.

- [ ] **Step 3: Sửa `useTheme`**

`FE/src/shared/hooks/useTheme.ts` (toàn bộ tệp):

```ts
import { useCallback, useLayoutEffect, useState } from 'react';

const THEME_KEY = 'theme';

function initialDark(): boolean {
  try {
    const stored = localStorage.getItem(THEME_KEY);
    if (stored) return stored === 'dark';
  } catch {
    // storage blocked: fall back to the OS preference
  }
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false;
}

/** Theme of the staff area: `.dark` on <html> while a component using it is mounted, the choice kept in localStorage. */
export function useTheme() {
  const [dark, setDark] = useState(initialDark);

  // Before paint, so a dark page never flashes light; off again on unmount, so customer pages never inherit it.
  useLayoutEffect(() => {
    document.documentElement.classList.toggle('dark', dark);
    try {
      localStorage.setItem(THEME_KEY, dark ? 'dark' : 'light');
    } catch {
      // storage blocked: the choice lasts for this page only
    }
    return () => {
      document.documentElement.classList.remove('dark');
    };
  }, [dark]);

  const toggle = useCallback(() => setDark((d) => !d), []);
  return { dark, toggle };
}
```

- [ ] **Step 4: Chạy, xác nhận xanh (kể cả test theme cũ)**

Run: `npx vitest run src/shared/hooks/useTheme.test.ts src/app/App.theme.test.tsx`
Expected: PASS (3 tests).

- [ ] **Step 5: Commit** (nếu được phép)

```bash
git add src/shared/hooks/useTheme.ts src/shared/hooks/useTheme.test.ts
git commit -m "FE: useTheme gắn .dark trước khi vẽ và gỡ khi rời khu nhân viên"
```

---

### Task 3: Sidebar chung (`StaffSidebar`)

**Files:**
- Create: `FE/src/components/staff/StaffSidebar.tsx`
- Test: `FE/src/components/staff/StaffSidebar.test.tsx`

**Interfaces:**
- Consumes: `menuFor` (Task 1); `WORKSPACE_LABELS` (= `'Tổng quan'` cho admin, Task 1), `WORKSPACE_PATHS`, `getAccessibleWorkspaces`, `homePathFor`, `Workspace`; `useArrivals`, `useTodayVisits`, `usePendingOrders`, `useResetDemo` (`shared/hooks/useClinic.ts`); `useSession`; `ROLE_LABELS`, `SessionUser` (`{ id: string; email: string; name: string; role: Role }`); `formatToday`; `ROUTES.staffLogin`.
- Produces:
  - `interface StaffSidebarProps { user: SessionUser; collapsed: boolean; onToggleCollapsed?: () => void; dark: boolean; onToggleTheme: () => void; onHelp: () => void; onNavigate?: () => void }`
  - `StaffSidebar(props: StaffSidebarProps)` — nội dung sidebar (desktop, rail, drawer)
  - `WorkspaceTabBar({ workspaces }: { workspaces: Workspace[] })` — thanh đáy điện thoại, tự `lg:hidden`

- [ ] **Step 1: Viết test (đỏ)**

`FE/src/components/staff/StaffSidebar.test.tsx`:

```tsx
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import type { Role } from '../../shared/types/auth';
import { StaffSidebar, type StaffSidebarProps } from './StaffSidebar';

function renderSidebar(role: Role, { path = '/staff/reception', ...props }: Partial<StaffSidebarProps> & { path?: string } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <StaffSidebar
          user={{ id: '4', email: 'staff@store1.vn', name: 'Lan Chi', role }}
          collapsed={false}
          dark={false}
          onToggleTheme={() => {}}
          onHelp={() => {}}
          {...props}
        />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const nav = (name: string) => screen.getByRole('navigation', { name });

describe('staff sidebar', () => {
  it('lists the desk and the overview, then only back-office pages no workspace covers', () => {
    renderSidebar('RECEPTIONIST');

    const desks = within(nav('Bàn làm việc')).getAllByRole('link').map((l) => l.getAttribute('aria-label'));
    expect(desks).toEqual(['Lễ tân', 'Tổng quan']);
    const admin = within(nav('Quản trị'));
    expect(admin.getByRole('link', { name: 'Lịch hẹn' })).toBeInTheDocument();
    expect(admin.queryByRole('link', { name: 'Hàng chờ' })).not.toBeInTheDocument();
    expect(admin.queryByRole('link', { name: 'Quầy POS' })).not.toBeInTheDocument();
  });

  it('gives a vet the clinic counts but no back-office menu', () => {
    renderSidebar('VET', { path: '/staff/doctor' });

    expect(screen.queryByRole('navigation', { name: 'Quản trị' })).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Cả phòng khám hôm nay' })).toBeInTheDocument();
  });

  it('gives the technical admin no desks, no clinic counts and no demo reset', () => {
    renderSidebar('ADMIN', { path: '/admin/users' });

    expect(screen.queryByRole('navigation', { name: 'Bàn làm việc' })).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Cả phòng khám hôm nay' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Đặt lại dữ liệu demo' })).not.toBeInTheDocument();
  });

  it('keeps every link named in the rail and drops the clinic counts', () => {
    renderSidebar('RECEPTIONIST', { collapsed: true });

    expect(within(nav('Quản trị')).getByRole('link', { name: 'Lịch hẹn' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Cả phòng khám hôm nay' })).not.toBeInTheDocument();
  });

  it('says the sidebar is open and asks the shell to fold it', async () => {
    const onToggleCollapsed = vi.fn();
    renderSidebar('VET', { path: '/staff/doctor', onToggleCollapsed });

    const toggle = screen.getByRole('button', { name: 'Thu gọn thanh bên' });
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    await userEvent.click(toggle);
    expect(onToggleCollapsed).toHaveBeenCalledOnce();
  });

  it('marks the menu entry of a sub-page as current', () => {
    renderSidebar('BRANCH_MANAGER', { path: '/admin/branches/3/hours' });

    expect(within(nav('Quản trị')).getByRole('link', { name: 'Chi nhánh' })).toHaveAttribute('aria-current', 'page');
  });
});
```

- [ ] **Step 2: Chạy, xác nhận đỏ**

Run: `npx vitest run src/components/staff/StaffSidebar.test.tsx`
Expected: FAIL — `Failed to resolve import "./StaffSidebar"`.

- [ ] **Step 3: Viết `StaffSidebar.tsx`**

`FE/src/components/staff/StaffSidebar.tsx`:

```tsx
import { useEffect, useId, useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import {
  ConciergeBell, Keyboard, LayoutDashboard, LogOut, Moon, PanelLeft, PanelLeftClose, RotateCcw, Scissors,
  Stethoscope, Sun, UserRound, type LucideIcon,
} from 'lucide-react';
import { cn } from '../../lib/utils';
import { ROUTES } from '../../shared/constants/routes';
import { menuFor } from '../../shared/constants/staff-menu';
import {
  WORKSPACE_LABELS, WORKSPACE_PATHS, getAccessibleWorkspaces, homePathFor, type Workspace,
} from '../../shared/constants/workspaces';
import { useArrivals, usePendingOrders, useResetDemo, useTodayVisits } from '../../shared/hooks/useClinic';
import { useSession } from '../../shared/stores/session.store';
import { ROLE_LABELS, type SessionUser } from '../../shared/types/auth';
import { formatToday } from '../../shared/utils/clinic-format';

const ICONS: Record<Workspace, LucideIcon> = {
  reception: ConciergeBell,
  doctor: Stethoscope,
  grooming: Scissors,
  admin: LayoutDashboard,
};

const ICON_BUTTON =
  'inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-(--ws-ink-2) hover:bg-(--ws-raised) hover:text-(--ws-ink)';
const GROUP_LABEL = 'px-2.5 pb-1 pt-4 text-[11px] font-semibold uppercase tracking-wider text-(--ws-ink-3)';

export interface StaffSidebarProps {
  user: SessionUser;
  /** Rail 64px: icons only, every link keeps its name. */
  collapsed: boolean;
  /** Absent in the phone drawer, which has no rail. */
  onToggleCollapsed?: () => void;
  dark: boolean;
  onToggleTheme: () => void;
  onHelp: () => void;
  /** After a link is followed, so the phone drawer can close. */
  onNavigate?: () => void;
}

/** One sidebar for every staff page: the role's desks on top, its back-office pages below. */
export function StaffSidebar({ user, collapsed, onToggleCollapsed, dark, onToggleTheme, onHelp, onNavigate }: StaffSidebarProps) {
  const workspaces = getAccessibleWorkspaces(user.role);
  const sections = menuFor(user.role);
  const hasDesk = workspaces.some((ws) => ws !== 'admin');
  const toggleLabel = collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên';

  const linkClass = ({ isActive }: { isActive: boolean }) =>
    cn(
      'flex h-10 items-center gap-3 rounded-lg text-sm',
      collapsed ? 'justify-center' : 'px-2.5',
      isActive
        ? 'bg-(--ws-raised) font-semibold text-(--ws-ink) shadow-[inset_0_0_0_1px_var(--ws-line)]'
        : 'font-medium text-(--ws-ink-2) hover:bg-(--ws-raised) hover:text-(--ws-ink)',
    );

  return (
    <div className="flex h-full flex-col">
      <div className={cn('flex shrink-0 items-center gap-2 pb-2 pt-5', collapsed ? 'flex-col px-2' : 'px-4')}>
        <Link
          to={homePathFor(user.role)}
          onClick={onNavigate}
          aria-label={collapsed ? 'Pet Care' : undefined}
          className="flex min-w-0 flex-1 items-center gap-3"
        >
          <img src="/imgs/CatSticker.svg" alt="" className="h-9 w-9 shrink-0" />
          {!collapsed && (
            <span className="min-w-0">
              <span className="block font-bold leading-tight">Pet Care</span>
              <span className="block truncate text-xs text-(--ws-ink-3)">{formatToday()}</span>
            </span>
          )}
        </Link>
        {onToggleCollapsed && (
          <button
            type="button"
            onClick={onToggleCollapsed}
            aria-expanded={!collapsed}
            aria-label={toggleLabel}
            title={toggleLabel}
            className={ICON_BUTTON}
          >
            {collapsed ? <PanelLeft className="h-4 w-4" /> : <PanelLeftClose className="h-4 w-4" />}
          </button>
        )}
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto px-2 pb-3">
        {workspaces.length > 0 && (
          <nav aria-label="Bàn làm việc">
            {!collapsed && <p className={GROUP_LABEL}>Bàn làm việc</p>}
            <ul className="flex flex-col gap-0.5">
              {workspaces.map((ws, i) => {
                const Icon = ICONS[ws];
                return (
                  <li key={ws}>
                    <NavLink
                      to={WORKSPACE_PATHS[ws]}
                      onClick={onNavigate}
                      aria-label={WORKSPACE_LABELS[ws]}
                      aria-keyshortcuts={`Alt+${i + 1}`}
                      title={collapsed ? `${WORKSPACE_LABELS[ws]} (Alt ${i + 1})` : undefined}
                      className={linkClass}
                    >
                      <span className="ws-swatch" data-zone={ws} aria-hidden>
                        <Icon className="h-4 w-4" />
                      </span>
                      {!collapsed && (
                        <>
                          <span className="flex-1 truncate">{WORKSPACE_LABELS[ws]}</span>
                          <span className="text-[11px] text-(--ws-ink-3)" aria-hidden>
                            Alt {i + 1}
                          </span>
                        </>
                      )}
                    </NavLink>
                  </li>
                );
              })}
            </ul>
          </nav>
        )}

        {sections.length > 0 && (
          <nav aria-label="Quản trị">
            {sections.map((section) => (
              <div key={section.section} role="group" aria-label={section.section}>
                {collapsed ? <hr className="mx-2 my-2 border-(--ws-line)" /> : <p className={GROUP_LABEL}>{section.section}</p>}
                <ul className="flex flex-col gap-0.5">
                  {section.items.map((item) => (
                    <li key={item.path}>
                      <NavLink
                        to={item.path}
                        onClick={onNavigate}
                        aria-label={collapsed ? item.label : undefined}
                        title={collapsed ? item.label : undefined}
                        className={linkClass}
                      >
                        <item.icon className="h-[18px] w-[18px] shrink-0" aria-hidden />
                        {!collapsed && <span className="truncate">{item.label}</span>}
                      </NavLink>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </nav>
        )}
      </div>

      {hasDesk && !collapsed && <ClinicToday />}

      <SidebarFooter
        user={user}
        collapsed={collapsed}
        canResetDemo={workspaces.length > 0}
        dark={dark}
        onToggleTheme={onToggleTheme}
        onHelp={onHelp}
        onNavigate={onNavigate}
      />
    </div>
  );
}

/** Live counts for the whole clinic, for the roles that work a desk. */
function ClinicToday() {
  const headingId = useId();
  const arrivals = useArrivals();
  const visits = useTodayVisits();
  const pending = usePendingOrders();

  const count = (status: 'WAITING' | 'IN_PROGRESS') => visits.data?.filter((v) => v.status === status).length;
  const today = [
    { label: 'Chờ tiếp nhận', value: arrivals.data?.length },
    { label: 'Đang chờ', value: count('WAITING') },
    { label: 'Đang làm', value: count('IN_PROGRESS') },
    { label: 'Chờ thu tiền', value: pending.data?.length },
  ];

  return (
    <section aria-labelledby={headingId} className="mx-3 mb-3 shrink-0 rounded-lg border border-(--ws-line) px-3 py-2.5">
      <h2 id={headingId} className="mb-1 text-xs font-semibold text-(--ws-ink-3)">
        Cả phòng khám hôm nay
      </h2>
      <dl>
        {today.map((row) => (
          <div key={row.label} className="flex items-baseline justify-between py-1 text-sm">
            <dt className="text-(--ws-ink-2)">{row.label}</dt>
            <dd className="ws-num font-semibold">{row.value ?? '–'}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

function SidebarFooter({
  user,
  collapsed,
  canResetDemo,
  dark,
  onToggleTheme,
  onHelp,
  onNavigate,
}: {
  user: SessionUser;
  collapsed: boolean;
  canResetDemo: boolean;
  dark: boolean;
  onToggleTheme: () => void;
  onHelp: () => void;
  onNavigate?: () => void;
}) {
  const navigate = useNavigate();
  const logout = useSession((s) => s.logout);
  const reset = useResetDemo();
  const [confirmReset, setConfirmReset] = useState(false);
  const themeLabel = dark ? 'Chế độ sáng' : 'Chế độ tối';

  useEffect(() => {
    if (!confirmReset) return;
    const id = window.setTimeout(() => setConfirmReset(false), 4000);
    return () => window.clearTimeout(id);
  }, [confirmReset]);

  return (
    <div className="shrink-0 border-t border-(--ws-line) p-3">
      {!collapsed && (
        <>
          <p className="truncate text-sm font-semibold">{user.name}</p>
          <p className="truncate text-xs text-(--ws-ink-3)">{ROLE_LABELS[user.role]}</p>
        </>
      )}
      <div className={cn('flex items-center gap-1', collapsed ? 'flex-col' : 'mt-2')}>
        <Link to="/admin/profile" onClick={onNavigate} className={ICON_BUTTON} aria-label="Hồ sơ cá nhân" title="Hồ sơ cá nhân">
          <UserRound className="h-4 w-4" />
        </Link>
        <button type="button" className={ICON_BUTTON} onClick={onToggleTheme} aria-label={themeLabel} title={themeLabel}>
          {dark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
        </button>
        <button type="button" className={ICON_BUTTON} onClick={onHelp} aria-label="Phím tắt" title="Phím tắt (?)">
          <Keyboard className="h-4 w-4" />
        </button>
        {canResetDemo && (
          <button
            type="button"
            className={cn(ICON_BUTTON, confirmReset && 'bg-(--ws-urgent-bg) text-(--ws-urgent-ink)')}
            onClick={() => {
              if (!confirmReset) return setConfirmReset(true);
              setConfirmReset(false);
              reset.mutate();
            }}
            aria-label={confirmReset ? 'Bấm lần nữa để đặt lại dữ liệu demo' : 'Đặt lại dữ liệu demo'}
            title="Đặt lại dữ liệu demo"
          >
            <RotateCcw className="h-4 w-4" />
          </button>
        )}
        <button
          type="button"
          className={cn(ICON_BUTTON, !collapsed && 'ml-auto', 'hover:text-(--ws-urgent-ink)')}
          onClick={async () => {
            await logout();
            navigate(ROUTES.staffLogin);
          }}
          aria-label="Đăng xuất"
          title="Đăng xuất"
        >
          <LogOut className="h-4 w-4" />
        </button>
      </div>
      {confirmReset && !collapsed && (
        <p role="status" className="mt-1 text-xs text-(--ws-urgent-ink)">
          Bấm lần nữa để đặt lại dữ liệu demo hôm nay.
        </p>
      )}
    </div>
  );
}

/** Phones and tablets: switch desk from the bottom of the screen. */
export function WorkspaceTabBar({ workspaces }: { workspaces: Workspace[] }) {
  return (
    <nav
      aria-label="Chuyển bàn làm việc"
      className="fixed inset-x-0 bottom-0 z-30 grid border-t border-(--ws-line) bg-(--ws-surface) pb-[env(safe-area-inset-bottom)] lg:hidden"
      style={{ gridTemplateColumns: `repeat(${workspaces.length}, minmax(0, 1fr))` }}
    >
      {workspaces.map((ws) => {
        const Icon = ICONS[ws];
        return (
          <NavLink
            key={ws}
            to={WORKSPACE_PATHS[ws]}
            className="flex h-14 flex-col items-center justify-center gap-0.5 text-[11px] font-medium text-(--ws-ink-3) aria-[current=page]:text-(--ws-accent-ink)"
          >
            <Icon className="h-5 w-5" aria-hidden />
            {WORKSPACE_LABELS[ws]}
          </NavLink>
        );
      })}
    </nav>
  );
}
```

- [ ] **Step 4: Chạy, xác nhận xanh + lint**

Run: `npx vitest run src/components/staff/StaffSidebar.test.tsx && npx eslint src/components/staff/StaffSidebar.tsx --max-warnings 0`
Expected: PASS (6 tests), eslint không cảnh báo.

- [ ] **Step 5: Commit** (nếu được phép)

```bash
git add src/components/staff/StaffSidebar.tsx src/components/staff/StaffSidebar.test.tsx
git commit -m "FE: StaffSidebar — bàn làm việc + menu quản trị theo role, rail, thanh đáy điện thoại"
```

---

### Task 4: `StaffShell` thay hai layout cũ

**Files:**
- Create: `FE/src/components/staff/StaffShell.tsx`
- Modify: `FE/src/app/App.tsx` (import dòng 46–53, `FRONT_LINE_ROLES` dòng 92–93, route dòng 163–201)
- Modify: `FE/src/components/staff/workspace.css` (thêm khối trỏ token cuối tệp)
- Modify: `FE/src/index.css` (bỏ biến `--admin-*` ở `:root` và `.dark`, bỏ khối `ADMIN LAYOUT`)
- Delete: `FE/src/components/staff/WorkspaceLayout.tsx`, `FE/src/components/admin/AdminLayoutWrapper.tsx`, `FE/src/components/admin/AdminHeader.tsx`, `FE/src/components/admin/AdminLayout.tsx`
- Test: `FE/src/app/App.shell.test.tsx`, `FE/e2e/shell.spec.ts`

**Interfaces:**
- Consumes: `StaffSidebar`, `WorkspaceTabBar`, `StaffSidebarProps` (Task 3); `pageLabel`, `rolesForPath` (Task 1); `useTheme` (Task 2); `useClinicSync`, `useHandoffNotices(workspace: Workspace | null, userId: string)` (`shared/hooks/useWorkspaceSignals.ts`); `useHotkeys`; `ShortcutHelp`, `LiveRegion`, `WorkspaceErrorBoundary`, `RowsSkeleton`; `track`, `observeWebVitals(): void`.
- Produces: `StaffShell()` — layout route (render `<Outlet />`); `AdminGuard()` trong `App.tsx`.

- [ ] **Step 1: Viết test tích hợp (đỏ)**

`FE/src/app/App.shell.test.tsx`:

```tsx
import { act, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, useNavigate, type NavigateFunction } from 'react-router-dom';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { apiClient } from '../shared/api/axios';
import { MOCK_PASSWORD } from '../shared/api/mock/identity.mock';
import { installMockApi } from '../shared/api/mock/mock-api';
import { useSession } from '../shared/stores/session.store';
import { App } from './App';

// Khung chung khu nhân viên — docs/superpowers/specs/2026-10-13-staff-shell-design.md §9.

beforeAll(() => installMockApi(apiClient));
beforeEach(() => {
  useSession.getState().clear();
  document.documentElement.classList.remove('dark');
});

const signInAs = (email: string) => useSession.getState().login({ email, password: MOCK_PASSWORD });

let navigateTo: NavigateFunction;
function Navigator() {
  navigateTo = useNavigate();
  return null;
}

function open(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
      <Navigator />
    </MemoryRouter>,
  );
}

const sidebar = () => screen.getByRole('complementary', { name: 'Thanh bên' });
const forbidden = () => screen.findByRole('heading', { name: 'Bạn không có quyền vào trang này' });

describe('staff shell', () => {
  it('keeps the same sidebar when the desk opens the overview', async () => {
    await signInAs('reception@store1.vn');
    open('/staff/reception');
    await screen.findByRole('heading', { name: 'Quầy lễ tân' });
    const before = sidebar();

    await userEvent.click(within(before).getByRole('link', { name: 'Tổng quan' }));

    expect(await screen.findByRole('heading', { name: 'Bảng điều khiển' })).toBeInTheDocument();
    expect(sidebar()).toBe(before);
  });

  it('still opens a page hidden from the menu by its URL', async () => {
    await signInAs('reception@store1.vn');
    open('/admin/queue');
    expect(await screen.findByRole('heading', { name: 'Hàng chờ walk-in' })).toBeInTheDocument();
  });

  it('shows 403 inside the frame, sidebar included', async () => {
    await signInAs('doctor@store1.vn');
    open('/admin/pos');
    expect(await forbidden()).toBeInTheDocument();
    expect(sidebar()).toBeInTheDocument();
  });

  it('keeps the technical admin out of the dashboard, without a desk bar', async () => {
    await signInAs('admin@petcare.vn');
    open('/admin/dashboard');
    expect(await forbidden()).toBeInTheDocument();
    expect(screen.queryByRole('navigation', { name: 'Chuyển bàn làm việc' })).not.toBeInTheDocument();
  });

  it('remembers the rail after a reload', async () => {
    await signInAs('doctor@store1.vn');
    const first = open('/staff/doctor');
    await userEvent.click(await screen.findByRole('button', { name: 'Thu gọn thanh bên' }));
    expect(localStorage.getItem('sidebar-collapsed')).toBe('true');

    first.unmount();
    open('/staff/doctor');

    expect(await screen.findByRole('button', { name: 'Mở rộng thanh bên' })).toBeInTheDocument();
  });

  it('keeps the rail usable when storage is blocked', async () => {
    await signInAs('doctor@store1.vn');
    const getItem = Storage.prototype.getItem;
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(function (this: Storage, key: string) {
      if (key === 'sidebar-collapsed') throw new Error('blocked');
      return getItem.call(this, key);
    });
    const setItem = Storage.prototype.setItem;
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(function (this: Storage, key: string, value: string) {
      if (key === 'sidebar-collapsed') throw new Error('blocked');
      setItem.call(this, key, value);
    });
    open('/staff/doctor');

    await userEvent.click(await screen.findByRole('button', { name: 'Thu gọn thanh bên' }));

    expect(screen.getByRole('button', { name: 'Mở rộng thanh bên' })).toBeInTheDocument();
  });

  it('does not switch desks while a dialog is open', async () => {
    await signInAs('reception@store1.vn');
    open('/staff/reception');
    await screen.findByRole('heading', { name: 'Quầy lễ tân' });
    await userEvent.click(within(sidebar()).getByRole('button', { name: 'Phím tắt' }));
    await screen.findByRole('dialog');

    await userEvent.keyboard('{Alt>}2{/Alt}');

    expect(screen.getByRole('heading', { name: 'Quầy lễ tân', hidden: true })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Bảng điều khiển', hidden: true })).not.toBeInTheDocument();
  });

  it('closes the phone menu once a page is picked', async () => {
    await signInAs('reception@store1.vn');
    open('/staff/reception');
    await userEvent.click(await screen.findByRole('button', { name: 'Mở menu' }));
    const drawer = await screen.findByRole('dialog');

    await userEvent.click(within(drawer).getByRole('link', { name: 'Lịch hẹn' }));

    expect(await screen.findByRole('heading', { name: 'Quản lý lịch hẹn' })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('leaves no staff theme behind on customer pages', async () => {
    localStorage.setItem('theme', 'dark');
    await signInAs('doctor@store1.vn');
    open('/staff/doctor');
    await screen.findByRole('heading', { name: 'Phòng khám' });
    expect(document.documentElement).toHaveClass('dark');
    expect(document.documentElement).toHaveAttribute('data-staff-shell');

    act(() => navigateTo('/help'));

    expect(document.documentElement).not.toHaveClass('dark');
    expect(document.documentElement).not.toHaveAttribute('data-staff-shell');
  });
});
```

`FE/e2e/shell.spec.ts`:

```ts
import { expect, test } from '@playwright/test';
import { MANAGER, signIn } from './session';

test('the sidebar stays put between the desk and the overview', async ({ page }) => {
  await signIn(page, MANAGER);
  await page.goto('/staff/reception');
  await expect(page.getByRole('heading', { name: 'Quầy lễ tân' })).toBeVisible();
  const sidebar = page.getByRole('complementary', { name: 'Thanh bên' });
  const atDesk = await sidebar.boundingBox();

  await page.keyboard.press('Alt+2');
  await expect(page).toHaveURL(/\/admin\/dashboard$/);
  await expect(page.getByRole('heading', { name: 'Bảng điều khiển' })).toBeVisible();
  expect(await sidebar.boundingBox()).toEqual(atDesk);

  await page.keyboard.press('Alt+1');
  await expect(page).toHaveURL(/\/staff\/reception$/);
  expect(await sidebar.boundingBox()).toEqual(atDesk);
});
```

- [ ] **Step 2: Chạy, xác nhận đỏ**

Run: `npx vitest run src/app/App.shell.test.tsx`
Expected: FAIL ở 7 test (không có `complementary` "Thanh bên", không có nút "Thu gọn thanh bên", drawer không có "Lịch hẹn", không có `data-staff-shell`). Hai test xanh ngay — "still opens a page hidden…", "keeps the technical admin out…" — là test giữ hành vi cũ qua lần đổi `rolesForPath`.

Run: `npx playwright test shell`
Expected: FAIL — không tìm thấy `complementary` "Thanh bên".

- [ ] **Step 3: Viết `StaffShell.tsx`**

`FE/src/components/staff/StaffShell.tsx`:

```tsx
import { Suspense, useEffect, useLayoutEffect, useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Menu } from 'lucide-react';
import './workspace.css';
import { cn } from '../../lib/utils';
import { Sheet, SheetContent, SheetTitle } from '../ui/sheet';
import { pageLabel } from '../../shared/constants/staff-menu';
import { WORKSPACE_PATHS, getAccessibleWorkspaces, workspaceForPath } from '../../shared/constants/workspaces';
import { useHotkeys } from '../../shared/hooks/useHotkeys';
import { useTheme } from '../../shared/hooks/useTheme';
import { useClinicSync, useHandoffNotices } from '../../shared/hooks/useWorkspaceSignals';
import { useSessionUser } from '../../shared/stores/session.store';
import type { SessionUser } from '../../shared/types/auth';
import { observeWebVitals, track } from '../../shared/utils/telemetry';
import { LiveRegion } from './LiveRegion';
import { ShortcutHelp } from './ShortcutHelp';
import { StaffSidebar, WorkspaceTabBar } from './StaffSidebar';
import { WorkspaceErrorBoundary } from './WorkspaceErrorBoundary';
import { RowsSkeleton } from './ui';

const COLLAPSED_KEY = 'sidebar-collapsed';

function readCollapsed(): boolean {
  try {
    return localStorage.getItem(COLLAPSED_KEY) === 'true';
  } catch {
    return false; // storage blocked: start open
  }
}

/** One frame for every staff page, /staff/* and /admin/*: the sidebar mounts once and stays put. Guarded by RequireRole. */
export function StaffShell() {
  const user = useSessionUser();
  return user && <Shell user={user} />;
}

function Shell({ user }: { user: SessionUser }) {
  const location = useLocation();
  const navigate = useNavigate();
  const workspaces = getAccessibleWorkspaces(user.role);
  const current = workspaceForPath(location.pathname);
  // Reception, exam room and grooming fill the screen and scroll per column; every other page scrolls as a page.
  const zone = current === 'admin' ? null : current;
  const [helpOpen, setHelpOpen] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(readCollapsed);
  const theme = useTheme();

  useClinicSync();
  useHandoffNotices(current, user.id);

  // Before paint: back-office colours follow the workspace palette (workspace.css), each desk gets its zone colour.
  useLayoutEffect(() => {
    const root = document.documentElement;
    root.dataset.staffShell = '';
    if (zone) root.dataset.wsZone = zone;
    return () => {
      delete root.dataset.staffShell;
      delete root.dataset.wsZone;
    };
  }, [zone]);

  useEffect(() => {
    if (current) track('workspace_open', { workspace: current });
  }, [current]);

  useEffect(() => {
    observeWebVitals();
  }, []);

  useHotkeys({
    '?': () => setHelpOpen(true),
    ...Object.fromEntries(workspaces.map((ws, i) => [`alt+${i + 1}`, () => navigate(WORKSPACE_PATHS[ws])])),
  });

  const toggleCollapsed = () => {
    const next = !collapsed;
    setCollapsed(next);
    try {
      localStorage.setItem(COLLAPSED_KEY, String(next));
    } catch {
      // storage blocked: the rail lasts for this page only
    }
  };

  const sidebar = { user, dark: theme.dark, onToggleTheme: theme.toggle, onHelp: () => setHelpOpen(true) };

  return (
    <div className="ws flex h-dvh flex-col overflow-hidden lg:flex-row">
      <a
        href="#ws-main"
        className="sr-only rounded-md bg-(--ws-surface) px-3 py-2 text-sm font-semibold focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50"
      >
        Bỏ qua đến nội dung chính
      </a>

      <aside
        aria-label="Thanh bên"
        className={cn(
          'hidden shrink-0 overflow-hidden border-r border-(--ws-line) bg-(--ws-surface) transition-[width] duration-200 motion-reduce:transition-none lg:block',
          collapsed ? 'w-16' : 'w-60',
        )}
      >
        <StaffSidebar {...sidebar} collapsed={collapsed} onToggleCollapsed={toggleCollapsed} />
      </aside>

      <header className="flex h-12 shrink-0 items-center gap-2 border-b border-(--ws-line) bg-(--ws-surface) px-2 lg:hidden">
        <button
          type="button"
          onClick={() => setMenuOpen(true)}
          aria-label="Mở menu"
          className="inline-flex h-9 w-9 items-center justify-center rounded-lg text-(--ws-ink-2) hover:bg-(--ws-raised)"
        >
          <Menu className="h-5 w-5" />
        </button>
        <span className="truncate font-semibold">{pageLabel(location.pathname)}</span>
      </header>

      <main
        id="ws-main"
        tabIndex={-1}
        className={cn(
          'min-h-0 min-w-0 flex-1 overflow-y-auto outline-none',
          workspaces.length > 0 && 'pb-16 lg:pb-0',
          zone && 'lg:overflow-hidden',
        )}
      >
        <WorkspaceErrorBoundary resetKey={location.pathname}>
          <Suspense fallback={<RowsSkeleton rows={6} />}>
            {zone ? (
              <Outlet />
            ) : (
              <div className="p-4 lg:p-6">
                <Outlet />
              </div>
            )}
          </Suspense>
        </WorkspaceErrorBoundary>
      </main>

      {workspaces.length > 0 && <WorkspaceTabBar workspaces={workspaces} />}

      <Sheet open={menuOpen} onOpenChange={setMenuOpen}>
        <SheetContent side="left" className="ws-portal w-[264px] border-(--ws-line) bg-(--ws-surface) p-0 text-(--ws-ink)">
          <SheetTitle className="sr-only">Menu</SheetTitle>
          <StaffSidebar {...sidebar} collapsed={false} onNavigate={() => setMenuOpen(false)} />
        </SheetContent>
      </Sheet>

      <ShortcutHelp open={helpOpen} onOpenChange={setHelpOpen} workspace={current} />
      <LiveRegion />
    </div>
  );
}
```

- [ ] **Step 4: Nối route trong `App.tsx`**

`FE/src/app/App.tsx`:

1. Dòng 2: `import { Routes, Route, Navigate } from 'react-router-dom';` → `import { Routes, Route, Navigate, useLocation } from 'react-router-dom';`
2. Thay khối import dòng 45–47:

```tsx
// Staff area: one frame (StaffShell) for the workspaces and the back office; workspaces are lazy chunks
import { StaffShell } from '../components/staff/StaffShell';
import { rolesForPath } from '../shared/constants/staff-menu';
import { WORKSPACE_PATHS, WORKSPACE_ROLES, homePathFor } from '../shared/constants/workspaces';
```

3. Xóa dòng `import { AdminLayout } from '../components/admin/AdminLayoutWrapper';` (giữ dòng comment `// Admin imports`).
4. Thay khối `FRONT_LINE_ROLES` (comment + hằng, dòng 92–93) bằng:

```tsx
/** Trang /admin/*: role theo ADMIN_MENU (rolesForPath); 403 hiện trong khung, thanh bên vẫn còn. */
function AdminGuard() {
  const { pathname } = useLocation();
  return <RequireRole roles={rolesForPath(pathname)} loginPath={ROUTES.staffLogin} />;
}
```

5. Thay toàn bộ từ `{/* Staff workspaces */}` tới hết `</Route>` của nhóm admin (dòng 163–201) bằng:

```tsx
        {/* Khu nhân viên: một khung StaffShell cho bàn làm việc và trang quản trị */}
        <Route path="/staff" element={staffOnly(STAFF_ROLES, <StaffHome />)} />
        <Route path="/admin" element={staffOnly(STAFF_ROLES, <StaffHome />)} />
        <Route path={ROUTES.staffLogin} element={<AdminLoginPage />} />
        <Route element={staffOnly(STAFF_ROLES, <StaffShell />)}>
          <Route path={WORKSPACE_PATHS.reception} element={staffOnly(WORKSPACE_ROLES.reception, <ReceptionWorkspacePage />)} />
          <Route path={WORKSPACE_PATHS.doctor} element={staffOnly(WORKSPACE_ROLES.doctor, <DoctorWorkspacePage />)} />
          <Route path={WORKSPACE_PATHS.grooming} element={staffOnly(WORKSPACE_ROLES.grooming, <GroomingWorkspacePage />)} />
          <Route element={<AdminGuard />}>
            <Route path="/admin/dashboard" element={<AdminDashboardPage />} />
            <Route path="/admin/profile" element={<StaffProfilePage />} />
            <Route path="/admin/catalog/:tab?" element={<AdminCatalogPage />} />
            <Route path="/admin/branches" element={<AdminBranchesPage />} />
            <Route path="/admin/branches/:branchId/:tab?" element={<AdminBranchDetailPage />} />
            <Route path="/admin/pos" element={<AdminPOSPage />} />
            <Route path="/admin/appointments" element={<AdminAppointmentsPage />} />
            <Route path="/admin/queue" element={<AdminQueuePage />} />
            <Route path="/admin/exam" element={<AdminExamPage />} />
            <Route path="/admin/vaccination" element={<AdminVaccinationPage />} />
            <Route path="/admin/grooming" element={<AdminGroomingPage />} />
            <Route path="/admin/orders" element={<AdminOrdersPage />} />
            <Route path="/admin/invoices" element={<AdminInvoicesPage />} />
            <Route path="/admin/payments" element={<AdminPaymentsPage />} />
            <Route path="/admin/refunds" element={<AdminRefundsPage />} />
            <Route path="/admin/promotions" element={<AdminPromotionsPage />} />
            <Route path="/admin/membership" element={<AdminMembershipPage />} />
            <Route path="/admin/warehouse" element={<AdminWarehousePage />} />
            <Route path="/admin/purchasing" element={<AdminPurchasingPage />} />
            <Route path="/admin/vaccines" element={<AdminVaccinesPage />} />
            <Route path="/admin/workforce" element={<AdminWorkforcePage />} />
            <Route path="/admin/incidents" element={<AdminIncidentsPage />} />
            <Route path="/admin/reports" element={<AdminReportsPage />} />
            <Route path="/admin/audit" element={<AdminAuditPage />} />
            <Route path="/admin/users" element={<AdminUsersPage />} />
            <Route path="/admin/ai" element={<AdminAIPage />} />
          </Route>
        </Route>
```

- [ ] **Step 5: Thêm khối trỏ token vào `workspace.css`**

Cuối `FE/src/components/staff/workspace.css`:

```css
/* Inside the staff shell, back-office pages draw with the workspace palette, light and dark.
   On :root so portalled dialogs follow; (0,2,0) beats `.dark`, and --ws-* switch with `.dark` by themselves. */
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

- [ ] **Step 6: Chạy test shell, xác nhận xanh**

Run: `npx vitest run src/app/App.shell.test.tsx src/app/App.routes.test.tsx src/app/App.theme.test.tsx`
Expected: PASS hết (9 + route guards + 2).

- [ ] **Step 7: Xóa layout cũ và CSS chết**

```bash
rm src/components/staff/WorkspaceLayout.tsx src/components/admin/AdminLayoutWrapper.tsx src/components/admin/AdminHeader.tsx src/components/admin/AdminLayout.tsx
```

`FE/src/index.css`:
- Trong `:root`, xóa 7 dòng từ `/* Admin Theme */` tới `--admin-header-bg: #ffffff;`.
- Trong `.dark`, xóa dòng trống trước và 6 dòng `--admin-sidebar-bg: #1a1d27;` … `--admin-header-bg: #1a1d27;`.
- Xóa cả khối từ comment `/* ADMIN LAYOUT */` (gồm 3 dòng khung `/* ===== */`) tới hết rule `.admin-header { … }` — dừng ngay trước khung comment `/* CARDS */`.

Kiểm không còn tham chiếu:

Run: `grep -rn "WorkspaceLayout\|AdminLayoutWrapper\|AdminHeader\|components/admin/AdminLayout\|admin-sidebar\|admin-header\|--admin-" src`
Expected: không có dòng nào.

- [ ] **Step 8: Chạy toàn bộ kiểm tra**

Run: `npx tsc --noEmit -p tsconfig.json && npm run lint && npm test`
Expected: tsc thoát 0; lint không lỗi/cảnh báo; vitest xanh hết (414 cũ + 7 Task 1 + 1 Task 2 + 6 Task 3 + 9 Task 4).

Run: `npx playwright test`
Expected: xanh hết (16 cũ + 1 shell), 5 skipped (`screens`).

- [ ] **Step 9: Commit** (nếu được phép)

```bash
git add -A src e2e/shell.spec.ts
git commit -m "FE: StaffShell — một khung cho /staff/* và /admin/*, sidebar không remount; gỡ layout admin cũ"
```

---

### Task 5: Ảnh soát mắt, tài liệu, kiểm chứng cuối

**Files:**
- Modify: `FE/e2e/screens.spec.ts:1-24`
- Modify: `CLAUDE.md:152` (gốc repo)
- Modify: `docs/time.md` (hàng T5, T57)

**Interfaces:**
- Consumes: mọi thứ của Task 1–4.
- Produces: ảnh review trong `SCREENS_DIR`; tài liệu khớp code.

- [ ] **Step 1: Thêm trang admin + chế độ tối vào bộ chụp**

`FE/e2e/screens.spec.ts` — thay dòng 1–24 (import tới hết vòng `for (const size of sizes)`) bằng:

```ts
import { test } from '@playwright/test';
import { CARETAKER, DESK, MANAGER, VET, signIn, switchTo } from './session';

// Visual review only: SCREENS_DIR=<folder> npx playwright test screens
const dir = process.env.SCREENS_DIR;
test.skip(!dir, 'set SCREENS_DIR to capture review screenshots');

const sizes = [
  { name: 'desktop', width: 1440, height: 900 },
  { name: 'laptop', width: 1100, height: 760 },
  { name: 'phone', width: 390, height: 844 },
];

const PAGES = [
  ['reception', DESK, '/staff/reception'],
  ['doctor', VET, '/staff/doctor'],
  ['grooming', CARETAKER, '/staff/grooming'],
  ['dashboard', MANAGER, '/admin/dashboard'],
  ['branches', MANAGER, '/admin/branches'],
] as const;

for (const size of sizes) {
  for (const theme of ['light', 'dark'] as const) {
    test(`staff pages at ${size.name}, ${theme}`, async ({ page }) => {
      await page.addInitScript((t) => localStorage.setItem('theme', t), theme);
      await page.setViewportSize({ width: size.width, height: size.height });
      for (const [name, owner, path] of PAGES) {
        await switchTo(page, owner, path);
        await page.waitForTimeout(900);
        await page.screenshot({ path: `${dir}/${name}-${size.name}-${theme}.png` });
      }
    });
  }
}
```

(Giữ nguyên hai test `vet view, dark, with a dialog` và `groomer dragging a card` phía dưới.)

- [ ] **Step 2: Chụp và soát mắt**

Run (PowerShell): `$env:SCREENS_DIR="$env:TEMP\staff-shell"; mkdir $env:SCREENS_DIR -Force; npx playwright test screens`
Expected: 8 test chụp xong. Mở ảnh, soát: sidebar cùng vị trí ở mọi trang; trang admin cùng tông xám xanh với bàn làm việc; chế độ tối không còn mảng trắng của khung cũ; điện thoại có thanh trên + thanh đáy.

- [ ] **Step 3: Cập nhật `CLAUDE.md`**

Trong `CLAUDE.md` (gốc repo), dòng 152, thay đoạn:

```
staff workspaces (`WORKSPACE_ROLES`), admin (`rolesForPath` from `ADMIN_MENU` in `components/admin/AdminLayout.tsx`, roles taken from the UC actors;
```

bằng:

```
staff area — one `components/staff/StaffShell.tsx` frame (sidebar `StaffSidebar.tsx`, mounted once; `data-staff-shell` on `<html>` maps the admin colour tokens to `--ws-*` in `workspace.css`) for the workspaces `/staff/*` (`WORKSPACE_ROLES`) and the back office `/admin/*` (`AdminGuard` → `rolesForPath` from `ADMIN_MENU` in `shared/constants/staff-menu.ts`, roles taken from the UC actors; `hidden: true` items stay routable but out of the sidebar — the five old pages a workspace replaces, removed at T57;
```

- [ ] **Step 4: Cập nhật `docs/time.md`**

Hàng T5, thay `| 06/10 | **DONE** | _(commit \`92c0d8a\`)_` bằng:

```
| 06/10 | **DONE** | _(commit `92c0d8a`; 13/10 khung nhân viên gộp thành `StaffShell` — `docs/superpowers/specs/2026-10-13-staff-shell-design.md`)_
```

Hàng T57, thay `| **NOT_STARTED** | Có UI cũ chạy mock (ghi chú đầu mục) |` (đi sau `gỡ các trang cũ ngoài phạm vi | FE-1 | 02–13/11 `) bằng:

```
| **NOT_STARTED** | Có UI cũ chạy mock (ghi chú đầu mục); 13/10: 5 trang trùng bàn làm việc (`/admin/queue`, `/pos`, `/exam`, `/vaccination`, `/grooming`) đã ẩn khỏi menu (`hidden` trong `shared/constants/staff-menu.ts`), route còn |
```

- [ ] **Step 5: Kiểm chứng cuối**

Run: `npx tsc --noEmit -p tsconfig.json && npm run lint && npm test && npx playwright test`
Expected: tsc 0, lint sạch, vitest xanh hết, Playwright xanh hết (5 skipped `screens` khi không đặt `SCREENS_DIR`).

- [ ] **Step 6: Commit** (nếu được phép)

```bash
git add e2e/screens.spec.ts ../CLAUDE.md ../docs/time.md
git commit -m "docs: StaffShell trong CLAUDE.md, time.md; chụp soát mắt thêm trang admin và chế độ tối"
```
