# T33 FE — Lịch hẹn (UC39, UC40) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Xây dựng FE lịch hẹn: đặt lịch (chọn khung trống 30 phút), lịch hẹn của tôi (khách), lễ tân đặt hộ / đổi / hủy, gỡ hạn chế đặt online, BRANCH_MANAGER xem lịch, thú mất/chuyển chủ hủy lịch.

**Architecture:** Mock-driven với contract từ `docs/api/appointment-v1.md`. Một nguồn dữ liệu lịch hẹn dùng chung cho branch mock (danh sách ảnh hưởng khi thêm ngày nghỉ / đổi giờ) và T33. Dùng `shared/` convention (types → api → hooks → mock). Wizard 5 bước cho trang đặt của khách. CRUD trên `/admin/appointments`.

**Tech Stack:** React 18 + Vite + TypeScript, React Query, Zustand store, shadcn/ui (modal-templates), sonner toasts. Mock adapter axios.

**Spec:**
- `docs/api/appointment-v1.md` (9 endpoint: slots, book, list, get, reschedule, cancel, restriction × 3)
- `docs/api/branch-v1.md` #15–19 (quota defaults/slots)
- `docs/api/catalog-v1.md` #19–22 (public services)
- `docs/02-business-rules.md` BR-LH-01…12, BR-LH-09 (restriction), BR-KH-05/08 (thú mất/chuyển chủ)
- `docs/03-state-machines.md` #3 Lịch hẹn (FSM BOOKED → CHECKED_IN/COMPLETED/CANCELLED/NO_SHOW)
- `docs/05-erd.md` §5 appointments

## Global Constraints

- Ngày theo ISO `yyyy-MM-dd`, giờ theo `HH:mm`, datetime với timezone `+07:00`
- ID numeric (`int64`), mã hiển thị `LH-yyMMdd-nnnn`
- Enum ASCII: `BOOKED`, `CHECKED_IN`, `COMPLETED`, `CANCELLED`, `NO_SHOW`, `MEDICAL`, `GROOMING`, `ONLINE`, `COUNTER`, `CUSTOMER`, `STAFF`, `CLINIC`
- Service group từ `services.group` (MEDICAL = Khám/Tiêm, GROOMING = Thẩm mỹ)
- Branch chỉ ACTIVE mới sinh khung giờ
- Lỗi: 400 BR-LH-* với message kèm mã rule, 403, 404, 409
- Reset mock: xóa localStorage `petcare-mock-appointment` và `petcare-mock-branch`

## Review Focus

1. **Quota FULL**: Khung đã đủ quota hiển thị "Hết chỗ", không cho đặt (BR-LH-03)
2. **Thú mất/chuyển chủ**: Khi mark-deceased hoặc transfer-owner, lịch BOOKED của thú bị hủy nguồn CLINIC (BR-KH-05, BR-LH-10)
3. **Hạn chế online**: Khách bị hạn chế (BR-LH-09) thì /booking ẩn, chỉ lễ tân đặt được
4. **Đổi/hủy muộn**: <12h trước giờ hẹn đổi/hủy → lateCancel=true, tính vi phạm
5. **Slot bắt đầu rồi**: Lễ tân không đặt được vào khung đã bắt đầu (BR-LH-04)

---

## Task Structure

11 task, mỗi task một deliverable test được độc lập. Thứ tự phụ thuộc: 1 → 2 → 3 → 4/5/6 → 7/8 → 9 → 10 → 11.

---

### Task 1: Types + API Layer

**Files:**
- Create: `FE/src/shared/types/appointment.ts`
- Modify: `FE/src/shared/api/appointment.api.ts` (new file)

**Interfaces:**
- Produces: `appointmentApi` object với 9 hàm khớp contract:
  - `listAvailableSlots(branchId, serviceId, date) → Slot[]`
  - `bookAppointment(petId, branchId, serviceId, slotDate, slotStart, note?) → Appointment`
  - `listAppointments(filters) → Page<Appointment>`
  - `getAppointment(id) → Appointment`
  - `rescheduleAppointment(id, slotDate, slotStart) → Appointment`
  - `cancelAppointment(id, reason?) → Appointment`
  - `getMyBookingRestriction() → RestrictionStatus`
  - `getCustomerBookingRestriction(customerId) → RestrictionStatus`
  - `liftBookingRestriction(customerId, reason) → RestrictionStatus`

- Ngoài ra, file này export thêm `publicApi` (khách đăng nhập cũng dùng được) với 3 hàm:
  - `listPublicBranches() → PublicBranch[]`
  - `getPublicBranch(branchId) → PublicBranch`
  - `listPublicServices(params?: {group?, branchId?}) → PublicService[]`
  - Lý do tách riêng: `GET /api/branches` và `GET /api/services` trong mock chỉ cho staff; khách cần endpoint public (BR-CK-01).

- Types cần export (khớp chính xác `docs/api/appointment-v1.md` §Schema):
  - `AppointmentStatus = 'BOOKED' | 'CHECKED_IN' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW'`
  - `SlotStatus = 'AVAILABLE' | 'FULL'`
  - `AppointmentChannel = 'ONLINE' | 'COUNTER'`
  - `CancelSource = 'CUSTOMER' | 'STAFF' | 'CLINIC'`
  - `Slot = {slotStart: string; slotEnd: string; quota: number; booked: number; status: SlotStatus}`
  - `BookAppointmentRequest = {petId: number; branchId: number; serviceId: number; slotDate: string; slotStart: string; note?: string}`
  - `Appointment = {appointmentId: number; code: string; customerId: number; customerName: string; petId: number; petName: string; branchId: number; branchName: string; serviceId: number; serviceName: string; serviceGroup: 'MEDICAL' | 'GROOMING'; slotDate: string; slotStart: string; status: AppointmentStatus; channel: AppointmentChannel; rescheduleCount: number; lateCancel: boolean; cancelSource?: CancelSource; cancelReason?: string; cancelledAt?: string; note?: string; visitId?: number; canReschedule: boolean; canCancel: boolean}`
  - `RescheduleRequest = {slotDate: string; slotStart: string}`
  - `CancelAppointmentRequest = {reason?: string}`
  - `BookingRestriction = {restrictionId: number; customerId: number; startsAt: string; endsAt: string; violationCount: number}`
  - `RestrictionStatus = {restricted: boolean; restriction?: BookingRestriction}`
  - `LiftRestrictionRequest = {reason: string}`
  - `AppointmentFilters = {branchId?, date?, from?, to?, status?, petId?, customerId?, checkInReady?, page?, size?}`
  - `PublicBranch`, `PublicService` (theo `catalog-v1.md` / `branch-v1.md`: `PublicBranch {branchId, name, address, phone, latitude, longitude, acceptsAfterHoursEmergency, weeklyHours}`, `PublicService {serviceId, name, group, price, priceIsFrom, description?, kennelType?, branchIds}`)

- Consumes: `BranchQuota`, `SlotQuota` từ `branch.ts`; `Service` từ `catalog.ts`

- [ ] **Step 1.1: Tạo `FE/src/shared/types/appointment.ts`**
  - Export tất cả types trên, đặt đúng tên theo contract.

- [ ] **Step 1.2: Tạo `FE/src/shared/api/appointment.api.ts`**
  - 9 hàm gọi axios, unwrap `ApiResponse.data`.
  - Dùng `PageResponse<T>` cho list.

- [ ] **Step 1.3: Commit**
  ```
  git add FE/src/shared/types/appointment.ts FE/src/shared/api/appointment.api.ts
  git commit -m "feat(T33): add appointment types and API layer"
  ```

---

### Task 2: Mock Module (Appointment + Shared State)

**Files:**
- Create: `FE/src/shared/api/mock/appointment-store.ts` (kho dữ liệu lịch hẹn, không chứa handler)
- Create: `FE/src/shared/api/mock/appointment.mock.ts` (9 handler)
- Modify: `FE/src/shared/api/mock/mock-api.ts` (thêm import + merge)
- Modify: `FE/src/shared/api/mock/branch.mock.ts` (đọc chung store, xóa seed cũ)

**Interfaces:**
- `appointment-store.ts` exports:
  - `type AppointmentRecord` = Appointment + `customerId`, `petId`, `serviceId`, `branchId` (id đầy đủ, khác `AffectedAppointment` của branch mock)
  - `loadAppointments(): AppointmentRecord[]`
  - `saveAppointments(list: AppointmentRecord[]): void`
  - `cancelAppointmentsForPet(petId: number, reason: string): void` — hủy mọi lịch `BOOKED` của thú, `cancelSource: 'CLINIC'`, `lateCancel: false`
  - `listBookedForPet(petId: number): AppointmentRecord[]`
  - `STATE_KEY = 'petcare-mock-appointment'`
- `branch.mock.ts` dùng `loadAppointments()` cho `hoursImpact` / `holidayImpact`; `cancel()` chuyển sang `CANCELLED` thay vì xóa hẳn.
- `customer-pet.mock.ts` gọi `cancelAppointmentsForPet()` trong `mark-deceased` và `transfer-owner` (Lịch hẹn#5, BR-KH-05/08) — nhờ vậy **không** có import cycle: `appointment-store.ts` không import lại file nào.
- Quyền + thứ tự kiểm tra chép từ BE module appointment: vào → quyền → tồn tại → rule (400) → trạng thái (409).

- [ ] **Step 2.1: Tạo `appointment-store.ts`**
  - State: `{seq, appointments: AppointmentRecord[], restrictions: BookingRestriction[]}`
  - `seed()`: 3 lịch BOOKED tại chi nhánh 1 — thứ Ba 09:00 (Mochi, pet 1 của customer 1 Nguyễn Thu Trang), thứ Ba 18:30 (pet 2 Bim của customer 1), thứ Năm 14:00 (Miu, pet 5 của customer 4 Lê Thị Hoa). Mã `LH-yyMMdd-nnnn` theo `code()` của branch mock.
  - `loadAppointments` đọc localStorage, không có thì `seed()`.

- [ ] **Step 2.2: Tạo `appointment.mock.ts`** — 9 handler theo contract
  - `GET /api/branches/:branchId/available-slots`: lấy khung từ `slotsOn(hours, holidays, date)`; quota = slotQuota override ?? quotaDefault ?? 1; booked = đếm lịch `BOOKED|CHECKED_IN|COMPLETED` cùng branch × group × slot; `status: booked >= quota ? 'FULL' : 'AVAILABLE'`.
  - `POST /api/appointments`: validate theo thứ tự BR-LH-01 → 02 → 04 → 09 → BR-TK-19 → BR-KH-05 → 03 → 05; `channel` = 'ONLINE' nếu role CUSTOMER, 'COUNTER' nếu RECEPTIONIST; `code` sinh từ seq.
  - `GET /api/appointments`: lọc `branchId/date/from/to/status/petId/customerId/checkInReady`, phân trang `page` (0-based) `size` (mặc định 20, tối đa 100); CUSTOMER chỉ thấy lịch của mình, staff chỉ thấy chi nhánh mình. BRANCH_MANAGER (A05) được xem danh sách + chi tiết (contract B), lễ tân (A06) xem + đặt/đổi/hủy.
  - `GET /api/appointments/:appointmentId`
  - `POST /api/appointments/:appointmentId/reschedule`: 409 nếu không còn `BOOKED`; BR-LH-06 (khách đổi khi còn <12h → lỗi; đã đổi 3 lần → lỗi hết lượt); khung mới phải hợp lệ theo BR-LH-03/04/05; **cùng chi nhánh, cùng thú, cùng dịch vụ** — muốn đổi khác thì hủy rồi đặt lại; `rescheduleCount += 1`, giữ nguyên `code`.
  - `POST /api/appointments/:appointmentId/cancel`: 409 nếu không còn `BOOKED`; **400 "Đã qua giờ hẹn"** nếu giờ hẹn đã qua; `lateCancel = true` nếu còn <12h; `cancelSource` = 'CUSTOMER' (khách) | 'STAFF' (lễ tân).
  - `GET /api/me/booking-restriction` — theo account → customer
  - `GET /api/customers/:customerId/booking-restriction`
  - `POST /api/customers/:customerId/booking-restriction/lift` — 409 "Khách không đang bị hạn chế"; ghi audit (BR-QT-15)
  - Sau mỗi lần hủy muộn / NO_SHOW: cộng `violationCount`; **đạt 3 lần trong 90 ngày → hạn chế 30 ngày** (BR-LH-09). Lịch đã đặt trước đó giữ nguyên.
  - Mọi response `Appointment` có `canReschedule` / `canCancel` do mock tính sẵn (khách: còn ≥12h và <3 lần đổi; lễ tân: không giới hạn 12h) — FE không tự suy luận.

- [ ] **Step 2.3: Thêm endpoint public cho khách chọn chi nhánh / dịch vụ**
  - `GET /api/public/branches` → mảng `PublicBranch {branchId, name, address, phone, latitude, longitude, acceptsAfterHoursEmergency, weeklyHours}`; chỉ chi nhánh `ACTIVE` (BR-CK-01).
  - `GET /api/public/branches/:branchId` → chi tiết; chi nhánh DRAFT trả 404.
  - `GET /api/public/services?group=&branchId=` → mảng `PublicService {serviceId, name, group, price, priceIsFrom, description?, branchIds}`; chỉ dịch vụ đang kinh doanh và bật ở ≥1 chi nhánh ACTIVE (BR-CK-01).
  - Những route này **không cần đăng nhập** — `mock-api.ts` đã xử lý `/api/public/*` không cần token, ở đó `req.account` là `null`.
  - Đặt trong `appointment.mock.ts` (cùng file) để tránh thêm file mới; hoặc tách `public.mock.ts` nếu file quá dài.

- [ ] **Step 2.4: Tích hợp vào mock-api.ts**
  - Import `appointmentRoutes` và spread vào `ROUTES`

- [ ] **Step 2.5: Cập nhật branch mock dùng chung store**
  - Xóa `appointments` khỏi `State` và seed của branch.mock.ts
  - `hoursImpact` / `holidayImpact` map từ `loadAppointments()` sang `AffectedAppointment`
  - `cancel()` gọi hàm hủy của appointment store (status CANCELLED, source CLINIC) thay vì filter xóa

- [ ] **Step 2.6: Commit**
  ```
  git add FE/src/shared/api/mock/appointment-store.ts FE/src/shared/api/mock/appointment.mock.ts FE/src/shared/api/mock/mock-api.ts FE/src/shared/api/mock/branch.mock.ts
  git commit -m "feat(T33): add appointment mock module and share booking state with branch mock"
  ```

---

### Task 3: React Query Hooks

**Files:**
- Create: `FE/src/shared/hooks/useAppointment.ts`
- Modify: `FE/src/shared/constants/queryKeys.ts` (thêm keys nếu cần)

**Interfaces:**
- Consumes: `appointmentApi` từ Task 1
- Produces:
  - `useAvailableSlots(branchId, serviceId, date)`
  - `useAppointments(filters)` → `Page<Appointment>`
  - `useAppointment(id)`
  - `useBookAppointment()` → mutation
  - `useRescheduleAppointment()` → mutation
  - `useCancelAppointment()` → mutation
  - `useMyBookingRestriction()`
  - `useCustomerBookingRestriction(customerId)`
  - `useLiftBookingRestriction()`

- [ ] **Step 3.1: Tạo hooks**
  - Dùng `useQuery` / `useMutation` từ `@tanstack/react-query`
  - Query keys: `['appointments', 'slots', branchId, serviceId, date]`, v.v.
  - Invalidates sau mutation: `['appointments']`

- [ ] **Step 3.2: Commit**
  ```
  git add FE/src/shared/hooks/useAppointment.ts
  git commit -m "feat(T33): add appointment React Query hooks"
  ```

---

### Task 4: Trang /booking — Wizard 5 Bước (Khách)

**Files:**
- Create: `FE/src/pages/customer/BookingPage.tsx` (viết lại)
- Create: `FE/src/pages/customer/BookingPage.module.css`
- Create: `FE/src/components/customer/booking/` (các step components)

**Step Components:**
1. **BranchStep**: Chọn chi nhánh (chỉ ACTIVE, hiển thị tên/địa chỉ/giờ mở cửa)
2. **ServiceStep**: Chọn dịch vụ (MEDICAL/GROOMING, chỉ enabled tại branch)
3. **PetStep**: Chọn thú cưng (của khách đang login, chưa mất)
4. **SlotStep**: Chọn ngày + khung giờ (gọi `listAvailableSlots`, hiển thị AVAILABLE/FULL)
5. **ConfirmStep**: Xác nhận (pet đã chọn, service, branch, slot, ghi chú tùy chọn)

**Interfaces:**
- Consumes: `useAvailableSlots`, `useMyPets` (T23), `publicApi.listPublicBranches`, `publicApi.listPublicServices`
- Produces: Submit → `useBookAppointment()`

**Logic per BR:**
- BR-CK-01: Chỉ hiện chi nhánh `ACTIVE`; chỉ hiện dịch vụ đang bật tại chi nhánh đã chọn
- BR-LH-01: Lọc service đang bật tại branch + chỉ nhóm MEDICAL/GROOMING
- BR-LH-02: Hiển thị slot 30 phút từ giờ mở cửa
- BR-LH-03: Slot FULL hiển "Hết chỗ", disable chọn
- BR-LH-04: Chỉ cho chọn ngày trong [hôm nay + 24h, hôm nay + 30 ngày]
- BR-LH-05: Thú ≤2 lịch BOOKED, không trùng nhóm trong ngày, không trùng slot
- BR-LH-09: Nếu bị hạn chế → hiển thị lý do + ngày hết hạn chế, ẩn nút đặt, hướng khách liên hệ chi nhánh
- BR-TK-19: Hồ sơ còn chờ quyết định liên kết → không cho đặt

- [ ] **Step 4.1: Tạo component structure**
  - `BookingPage.tsx` quản wizard state (step 1-5)
  - `FE/src/components/customer/booking/BranchStep.tsx`, `ServiceStep.tsx`, `PetStep.tsx`, `SlotStep.tsx`, `ConfirmStep.tsx`
  - CSS module cho styling

- [ ] **Step 4.2: Implement từng step**
  - Bước 1: `publicApi.listPublicBranches()` → lọc `ACTIVE`
  - Bước 2: `publicApi.listPublicServices({branchId})` → lọc `enabled` theo `branchIds` + nhóm MEDICAL/GROOMING
  - Bước 3: `useMyPets()` → filter `deceased`
  - Bước 4: `useAvailableSlots(branchId, serviceId, date)` → render grid, ẩn slot FULL
  - Bước 5: Form confirm + submit

- [ ] **Step 4.3: Xử lý BR-LH-09 restriction**
  - Gọi `useMyBookingRestriction()` → nếu `restricted` hiển thị `NoticeBar` (role="alert") với lý do + ngày hết hạn, ẩn nút đặt

- [ ] **Step 4.4: Bỏ phần spec cũ**
  - Gỡ: nhập tay tên thú/chủ/SĐT, khung giờ theo tiếng (chỉ còn HH:mm), "Chi phí dự kiến", "bác sĩ sẽ liên hệ xác nhận", dịch vụ "spa"

- [ ] **Step 4.4: Commit**
  ```
  git add FE/src/pages/customer/BookingPage.tsx FE/src/pages/customer/BookingPage.module.css
  git commit -m "feat(T33): rewrite /booking as 5-step wizard"
  ```

---

### Task 5: Trang /appointments — Danh sách Của Tôi (Khách)

**Files:**
- Modify: `FE/src/pages/customer/AppointmentsPage.tsx` (viết lại)

**Interfaces:**
- Consumes: `useAppointments({customerId})` — lọc theo customer đang login
- Produces: List + detail modal + reschedule modal + cancel modal

**UI:**
- Tabs: Sắp tới / Đã hoàn thành / Đã hủy
- Card mỗi lịch: mã, ngày giờ, thú, dịch vụ, trạng thái
- Nút "Đổi lịch" / "Hủy" theo `canReschedule`, `canCancel`
- Reschedule modal: chọn ngày + slot mới (gọi `listAvailableSlots`)
- Cancel modal: lý do (optional), xác nhận

**Logic:**
- BR-LH-06: Đổi tối đa 3 lần, <12h thì không cho đổi (khách)
- BR-LH-07: Hủy → lateCancel nếu <12h

- [ ] **Step 5.1: Rewrite AppointmentsPage.tsx**
  - Dùng `useAppointments` với filter `{customerId}`
  - Tab navigation + pagination
  - Detail/Reschedule/Cancel modals

- [ ] **Step 5.2: Commit**
  ```
  git commit -m "feat(T33): rewrite /appointments page with real API"
  ```

---

### Task 6: Trang /admin/appointments — Lễ Tân + BRANCH_MANAGER

**Files:**
- Modify: `FE/src/pages/admin/AdminAppointmentsPage.tsx` (viết lại)
- Modify: `FE/src/shared/constants/staff-menu.ts` (thêm BRANCH_MANAGER)

**Interfaces:**
- Consumes: `useAppointments({branchId})` cho staff, `useCustomerBookingRestriction`, `useLiftBookingRestriction`
- Produces: List + detail + book-on-behalf + reschedule + cancel + lift restriction

**UI:**
- Filters: ngày, trạng thái, khách, thú
- Book on behalf: form với chọn khách (search), chọn thú của khách, branch, service, slot
- Reschedule/Cancel: như khách nhưng lễ tân không bị giới hạn 12h
- Lift restriction: button + reason input

**BR:**
- BR-LH-04: Lễ tân đặt được mọi khung **chưa bắt đầu** (không áp dụng mốc 24h của khách)
- BR-LH-09: Lễ tân và BRANCH_MANAGER xem restriction của khách, gỡ sớm (ghi audit BR-QT-15)
- Quyền theo contract B: A05 (BRANCH_MANAGER) xem danh sách + chi tiết + gỡ hạn chế; A06 (RECEPTIONIST) xem + đặt/đổi/hủy + đặt hộ + gỡ hạn chế. VET/CARETAKER (A07/A08) xem chi tiết.

- [ ] **Step 6.1: Rewrite AdminAppointmentsPage.tsx**
  - Dùng shadcn/ui components (modal-templates)
  - Filter bar
  - Table/List view
  - Action modals — ẩn nút theo `canReschedule`/`canCancel` và theo role

- [ ] **Step 6.2: Thêm BRANCH_MANAGER vào menu**
  - `staff-menu.ts`: thêm role `'BRANCH_MANAGER'` vào entry `/admin/appointments`
  - Cập nhật `staff-menu.test.ts`: nhãn của RECEPTIONIST giữ nguyên, thêm case BRANCH_MANAGER có 'Lịch hẹn'

- [ ] **Step 6.3: Commit**
  ```
  git commit -m "feat(T33): rewrite /admin/appointments with full CRUD"
  ```

---

### Task 7: Lối Tắt Đặt Lịch Trong Bàn Lễ Tân

**Files:**
- Modify: `FE/src/components/staff/reception/customers/CustomerDetailDialog.tsx` (thêm nút)
- Create: `FE/src/components/staff/reception/booking/BookOnBehalfDialog.tsx` (new)

**Interfaces:**
- Consumes: `useBookAppointment`, `useAvailableSlots`, `customerPets(customerId)`
- Khi mở: truyền `customerId` sẵn, branch = branchId của receptionist đang login

- [ ] **Step 7.1: Thêm nút "Đặt lịch hộ"**
  - Trong CustomerDetailDialog, thêm button mở BookOnBehalfDialog

- [ ] **Step 7.2: Tạo BookOnBehalfDialog**
  - Chọn thú (của khách đang xem), service, ngày, slot, ghi chú
  - Submit → `useBookAppointment()`

- [ ] **Step 7.3: Commit**
  ```
  git commit -m "feat(T33): add book-on-behalf shortcut in reception"
  ```

---

### Task 8: Tích Hợp Thú Mất / Chuyển Chủ → Hủy Lịch

**Files:**
- Modify: `FE/src/shared/api/mock/customer-pet.mock.ts` (`mark-deceased`, `transfer-owner`)

**BR:**
- BR-KH-05: Thú đánh dấu mất → lịch `BOOKED` bị hủy nguồn CLINIC (Lịch hẹn#5, BR-LH-10)
- BR-KH-08: Chuyển chủ → lịch `BOOKED` bị hủy nguồn CLINIC
- Lịch hủy theo cách này **không** tính hủy muộn, không tính vào số lần đổi (BR-LH-10)

**Flow (phía mock, đúng như BE sẽ làm):**
- Sau khi `mark-deceased` hoặc `transfer-owner` thành công → gọi `cancelAppointmentsForPet(petId, reason)` của `appointment-store.ts`
- FE không cần gọi API lịch hẹn; mutation của T23 tự invalidate lại dữ liệu

- [ ] **Step 8.1: Gọi `cancelAppointmentsForPet` trong `mark-deceased`**
  - Lý do: `Thú cưng đã được đánh dấu mất (BR-KH-05)`

- [ ] **Step 8.2: Gọi `cancelAppointmentsForPet` trong `transfer-owner`**
  - Lý do: `Chuyển chủ thú cưng (BR-KH-08)`

- [ ] **Step 8.3: Test trong `customer-pet.mock.test.ts`**
  - Đặt 1 lịch BOOKED cho pet 1 → đánh dấu mất → lịch đó thành `CANCELLED`, `cancelSource: 'CLINIC'`, `lateCancel: false`

- [ ] **Step 8.4: Commit**
  ```
  git add FE/src/shared/api/mock/customer-pet.mock.ts FE/src/shared/api/mock/customer-pet.mock.test.ts
  git commit -m "feat(T33): cancel booked appointments when a pet is deceased or transferred"
  ```

---

### Task 9: Seed Data Cho Restriction Demo

**Files:**
- Modify: `FE/src/shared/api/mock/appointment-store.ts`

**Cơ chế (BR-LH-09):** khách có tổng cộng **3 lần** `NO_SHOW` hoặc hủy muộn trong **90 ngày** → bị hạn chế đặt online **30 ngày**; trong thời gian này chỉ đặt được qua lễ tân. Lịch đã đặt trước đó giữ nguyên.

**Seed:**
- Customer 2 (Lê Hoàng Long, `khachmoi@petcare.vn`) — chưa bị hạn chế, còn 2 vi phạm. Thêm 1 lần hủy muộn nữa → bị hạn chế → `/booking` ẩn nút đặt, lễ tân vẫn đặt hộ được.
- Hệ thống đếm vi phạm theo bảng riêng `violations: {customerId, occurredAt, kind: 'NO_SHOW' | 'LATE_CANCEL'}[]` trong store, không suy ra từ lịch đã hủy (lịch hủy nguồn CLINIC không tính vi phạm).

- [ ] **Step 9.1: Thêm `violations` vào state**
  - Interface: `{customerId: number, occurredAt: string, kind: 'NO_SHOW' | 'LATE_CANCEL'}[]`
  - `seed()`: 2 vi phạm `LATE_CANCEL` của customer 2, `occurredAt` trong 90 ngày gần nhất

- [ ] **Step 9.2: Nối bộ đếm vào handler hủy**
  - Khi `lateCancel = true` → thêm 1 vi phạm `LATE_CANCEL` cho `customerId` của lịch
  - Hàm `restrictionFor(customerId)`: đếm vi phạm trong 90 ngày; ≥3 → trả restriction active 30 ngày từ lần vi phạm thứ 3

- [ ] **Step 9.3: Test trong `appointment.mock.test.ts`**
  - Hủy muộn 1 lần của customer 2 → `GET /api/me/booking-restriction` trả `restricted: true`
  - `POST /api/appointments` của khách bị hạn chế → 400 BR-LH-09
  - `POST /api/appointments` bằng token lễ tân cho khách bị hạn chế → 201 (lễ tân vẫn đặt được)

- [ ] **Step 9.4: Commit**
  ```
  git add FE/src/shared/api/mock/appointment-store.ts FE/src/shared/api/mock/appointment.mock.test.ts
  git commit -m "feat(T33): track booking violations and restriction window"
  ```

---

### Task 10: Test và Verification

**Files:**
- Create: `FE/src/shared/api/mock/appointment.mock.test.ts`
- Modify: `FE/src/shared/api/mock/branch.mock.test.ts` (cập nhật assertions)
- Modify: `FE/src/pages/admin/AdminAppointmentsPage.test.tsx` (new)
- Modify: `FE/src/pages/customer/BookingPage.test.tsx` (new)

**Coverage:**
- Mock test: CRUD appointment, restriction, quota FULL, BR-LH-09 restriction
- Page test: wizard flow, booking success, validation errors
- Integration: branch hours impact đọc appointment mock

- [ ] **Step 10.1: Viết mock test**
  - `appointment.mock.test.ts`: các case BR-LH-*,
  - Cập assertions trong `branch.mock.test.ts` (Lucky/Huy → Mochi/Miu hoặc tên mới)

- [ ] **Step 10.2: Viết page tests**
  - BookingPage wizard flow
  - AdminAppointmentsPage CRUD

- [ ] **Step 10.3: Chạy verification**
  ```bash
  cd FE && npx tsc --noEmit
  npm run lint
  npm run test
  npm run build
  ```

- [ ] **Step 10.4: Commit**
  ```
  git commit -m "test(T33): add appointment tests"
  ```

---

### Task 11: Cập Nhật Docs

**Files:**
- Create: `docs/testcases/T33-fe.md`
- Modify: `docs/time.md` (cập nhật row T33, dòng 102)

**Content:**
- Tương tự `T24-fe.md`: chuẩn bị, pages, test case tables, open points
- Ghi chú: mock giữ 3 lịch BOOKED từ branch mock, test T20 cập nhật tên

- [ ] **Step 11.1: Tạo testcases doc**
- [ ] **Step 11.2: Update time.md**
- [ ] **Step 11.3: Commit**
  ```
  git commit -m "docs(T33): add testcase documentation"
  ```

---

## Execution Summary

| Task | Files | Approx LOC |
|------|-------|------------|
| 1. Types + API | 2 | ~150 |
| 2. Mock | 4 | ~400 |
| 3. Hooks | 1 | ~150 |
| 4. Booking Wizard | 5 | ~500 |
| 5. My Appointments | 1 | ~250 |
| 6. Admin Appointments | 2 | ~350 |
| 7. Book On Behalf | 2 | ~200 |
| 8. Pet Lifecycle | 1 | ~50 |
| 9. Seed | 1 | ~30 |
| 10. Tests | 4 | ~400 |
| 11. Docs | 2 | ~200 |
| **Total** | | **~2680** |

**Dependencies:** Task 1 → 2 → 3 → 4/5/6 → 7/8 → 9 → 10 → 11

---

## Review Focus Coverage

| Focus | Task |
|-------|------|
| Quota FULL (BR-LH-03) | Task 2 (mock), Task 4 (slot UI) |
| Thú mất/chuyển chủ → hủy (BR-KH-05, BR-LH-10) | Task 8 |
| Hạn chế online (BR-LH-09) | Task 4, 5, 6 |
| Đổi/hủy muộn <12h (BR-LH-06, 07) | Task 5, 6 |
| Slot đã bắt đầu (BR-LH-04) | Task 2 (available-slots) |
