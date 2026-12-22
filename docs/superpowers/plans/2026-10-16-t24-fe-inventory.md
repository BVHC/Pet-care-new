# T24 FE Kho (UC73–76) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Trang `/admin/warehouse/:tab?` cho kho chi nhánh: nhà cung cấp (UC73), phiếu nhập kho DRAFT → CONFIRMED / CANCELLED (UC74), tồn theo lô / hạn dùng và tồn tối thiểu (UC75), phiếu điều chỉnh tồn (UC76) — đủ 17 endpoint của `inventory-v1.md`, chạy trên mock theo hợp đồng (BE T18 chưa bắt đầu).

**Architecture:** Theo khuôn T20–T22 (không theo `src/domains/` của T23): kiểu ở `shared/types/inventory.ts`, client `shared/api/inventory.api.ts` (`/api/...`, đọc `.data.data`), hook `shared/hooks/useInventory.ts` (khóa gốc `['inventory']`, lệnh ghi làm mới cả gốc như `useCatalog.ts`), mock `shared/api/mock/inventory.mock.ts` cùng thứ tự kiểm và câu báo như BE. Một mục menu "Kho hàng" (BRANCH_MANAGER, RECEPTIONIST); bốn tab trong trang, lọc theo role ngay trong trang. Hai trang cũ `/admin/purchasing`, `/admin/vaccines` (mô hình đơn mua cũ) chuyển `hidden` và chuyển hướng sang tab mới.

**Tech Stack:** React 18, React Router 6, TanStack Query 5, Tailwind v4, `components/admin/form-ui.tsx` + `components/ui/modal-templates.tsx` (`FormModal`, `ConfirmModal`, `DetailModal`, `StatusBadge`), Vitest 3 + Testing Library.

**Spec:** `docs/api/inventory-v1.md` (+ `openapi/inventory-v1.yaml`), `docs/02-business-rules.md` BR-KO-01…07, BR-SP-05, `docs/03-state-machines.md` §9 Phiếu nhập kho (#1–#4), `docs/05-erd.md` §9 (thực tế L850–965). Tóm tắt đầy đủ: báo cáo đặc tả trong phiên 2026-10-16.

Mọi lệnh chạy trong `FE/`.

## Global Constraints

- Đường dẫn gọi API = `/api` + đường dẫn hợp đồng; đọc `response.data.data`. Mọi test hook/màn hình đi qua `installMockApi(apiClient)` và module API thật (bài học T23: sai tiền tố `/api` không bị test giả bắt).
- Quyền (inventory-v1 mục B, D): ghi (nhà cung cấp, phiếu nhập, tồn tối thiểu, điều chỉnh) chỉ BRANCH_MANAGER; `GET /inventory`, `/inventory/{id}` cho A05–A08; `/inventory/{id}/lots` cho A05, A06; SUPER_MANAGER / ADMIN không có màn kho (không có tham số `branchId`).
- Chi nhánh luôn lấy từ người gọi (mock: `branchIdOf(req.account!.id)`); phiếu / điều chỉnh của chi nhánh khác → 403 `ACCESS_DENIED_SCOPE_MISMATCH`. Nhà cung cấp dùng chung toàn chuỗi.
- Thứ tự kiểm của mock: dữ liệu vào (400 `VALIDATION_FAILED`) → quyền (403) → tồn tại (404) → rule (400 `BR-…`) → trạng thái (409 `INVALID_STATE_TRANSITION`).
- FSM phiếu nhập chép đúng 03 §9: `—→DRAFT`, `DRAFT→CONFIRMED`, `DRAFT→CANCELLED`, `CONFIRMED→CANCELLED`; mọi chuyển khác 409.
- SĐT nhà cung cấp `^0[0-9]{9,10}$`, tên ≤ 200, địa chỉ ≤ 300, số lô ≤ 50, lý do hủy ≤ 300 (YAML). Tiền là số nguyên VND, hiện bằng `formatCurrency`.
- Seed mock dùng ngày tương đối `localIsoDate()` / `addDays()` (`shared/utils/branch-schedule.ts`) để trạng thái "sắp hết hạn / đã hết hạn" không lệch theo ngày chạy test.
- Hộp thoại: dùng `FormModal` / `ConfirmModal` / `DetailModal` như T20–T22. Không dùng Radix `DialogContent` trần (thiếu `bg-background`).
- Lọc "sắp hết hạn" mặc định 30 ngày ở FE (`EXPIRY_WARNING_DAYS_DEFAULT`): [CFG] `stock.expiry_warning_days` chỉ ADMIN đọc được.
- File `.tsx` chỉ export component (`react-refresh/only-export-components`); chữ trên UI tiếng Việt.

## Quyết định đã chọn mặc định (cần bạn xác nhận khi duyệt plan)

1. **Bố cục:** một mục menu "Kho hàng" → `/admin/warehouse/:tab?` với tab `stock` (A05, A06 chỉ xem), `receipts`, `adjustments`, `suppliers` (A05). `/admin/purchasing` → chuyển hướng `/admin/warehouse/receipts`; `/admin/vaccines` → `/admin/warehouse/stock?productType=VACCINE`; cả hai `hidden: true` tới T57.
2. **Điểm hợp đồng bỏ ngỏ — mock chọn như sau và gửi BE-2 (T18) chốt:**
   - M1 `GET /inventory` chỉ liệt kê sản phẩm đã có dòng `inventory_items` ở chi nhánh.
   - M2 `GET /inventory/{productId}` với sản phẩm có trong danh mục nhưng chưa có dòng tồn: trả mục số 0 (không 404); 404 chỉ khi sản phẩm không tồn tại.
   - M3 `PUT …/min-quantity` tạo dòng tồn nếu chưa có.
   - M4 Lô hết hạn khi `expiryDate < hôm nay` (giờ VN); FE chỉ đọc cờ `expired` / `availableQuantity` của BE.
   - M5 `/lots` trả mọi lô của sản phẩm (kể cả số lượng 0), thứ tự hạn dùng tăng dần, lô mặc định cuối.
   - M6 Lưu nháp chỉ kiểm kiểu dữ liệu; đủ trường (số lượng > 0, số lô, hạn dùng sau ngày nhập, có ít nhất một dòng) kiểm khi xác nhận (BR-KO-03). Nhà cung cấp ngừng hợp tác bị từ chối cả khi tạo / sửa nháp và khi xác nhận (BR-KO-02).
   - M7 `expiringWithinDays` = có lô chưa hết hạn, còn hàng, hạn ≤ hôm nay + N.
   - M8 Mã phiếu `PN-yyMMdd-nnnn`, `DC-yyMMdd-nnnn` (hợp đồng chỉ ghi "dãy số liên tục").
3. **Tiến độ:** T24 hạn 16/10 (hôm nay). Ước lượng 8 task ≈ 1 ngày làm; thực tế xong 17/10 nếu bắt đầu ngay.

## Review Focus

1. Hai dòng cùng một lô trên một phiếu: hủy phiếu CONFIRMED phải cộng dồn theo lô rồi mới so với tồn hiện tại (BR-KO-04) — test ở Task 3.
2. Nhập lại cùng số lô + cùng hạn phải cộng vào lô cũ, không sinh lô mới (ERD `uq_stock_lots_lot`) — test ở Task 3.
3. Lô hết hạn tính vào `totalQuantity`, `expiredQuantity`, không tính vào `availableQuantity`; `belowMin` so trên tồn khả dụng — test ở Task 2.
4. Lễ tân mở thẳng `/admin/warehouse/receipts` chỉ thấy tab Tồn kho, không có nút sửa tồn tối thiểu — test ở Task 5.
5. Điều chỉnh sản phẩm không quản lý hạn dùng dùng lô mặc định (A4); giảm quá tồn của lô bị chặn cả FE lẫn mock (BR-KO-06) — test ở Task 4 và Task 7.

---

## File map

| File | Việc |
|---|---|
| `src/shared/types/inventory.ts` (mới) | Kiểu hợp đồng + nhãn tiếng Việt |
| `src/shared/api/inventory.api.ts` (mới) | 17 hàm `inventoryApi` |
| `src/shared/hooks/useInventory.ts` (mới) | Query + `useInventoryMutation` |
| `src/shared/api/mock/inventory.mock.ts` (mới) + `.test.ts` | Mock 17 endpoint |
| `src/shared/api/mock/catalog.mock.ts` | Thêm `export const catalogProducts = () => load().products` |
| `src/shared/api/mock/mock-api.ts` | Gộp `inventoryRoutes` |
| `src/pages/admin/AdminWarehousePage.tsx` (viết lại) + `.test.tsx` (mới) | Khung tab theo role |
| `src/pages/admin/warehouse/StockTab.tsx`, `SuppliersTab.tsx`, `ReceiptsTab.tsx`, `ReceiptForm.tsx`, `AdjustmentsTab.tsx`, `AdjustmentForm.tsx` (mới) | Bốn tab |
| `src/app/App.tsx` | Route `/admin/warehouse/:tab?`, hai chuyển hướng |
| `src/shared/constants/staff-menu.ts` + `.test.ts`, `src/app/App.routes.test.tsx` | Menu, guard |
| `docs/testcases/T24-fe.md` (mới), `docs/time.md`, `CLAUDE.md` | Tài liệu |

---

### Task 1: Hợp đồng kho — kiểu, client, hook, nền mock + nhà cung cấp (UC73)

**Files:**
- Create: `src/shared/types/inventory.ts`, `src/shared/api/inventory.api.ts`, `src/shared/hooks/useInventory.ts`, `src/shared/api/mock/inventory.mock.ts`, `src/shared/api/mock/inventory.mock.test.ts`
- Modify: `src/shared/api/mock/mock-api.ts`, `src/shared/api/mock/catalog.mock.ts`

**Interfaces:**
- Produces: `inventoryApi` (17 hàm dưới đây), các hook `useSuppliers`, `useReceipts`, `useReceipt`, `useInventoryItems`, `useStockLots`, `useAdjustments`, `useInventoryMutation`; trong mock: `State`, `load`, `save`, `branchOf(req)`, `productOf(id)`, `inventoryRoutes`.

- [ ] **Step 1: Viết kiểu** `src/shared/types/inventory.ts`

```ts
// Kho (UC73–76) theo docs/api/inventory-v1.md (mục Schema). Trường `?` có thể vắng hoặc null.
import type { ProductType } from './catalog';

export type ReceiptStatus = 'DRAFT' | 'CONFIRMED' | 'CANCELLED';
export type AdjustmentReason = 'DAMAGED' | 'EXPIRED' | 'COUNT_MISMATCH' | 'OTHER';

export const RECEIPT_STATUS_LABELS: Record<ReceiptStatus, string> = { DRAFT: 'Nháp', CONFIRMED: 'Đã nhập kho', CANCELLED: 'Đã hủy' };
export const ADJUSTMENT_REASON_LABELS: Record<AdjustmentReason, string> = {
  DAMAGED: 'Hỏng',
  EXPIRED: 'Hết hạn',
  COUNT_MISMATCH: 'Lệch kiểm đếm',
  OTHER: 'Khác',
};
/** [CFG] stock.expiry_warning_days mặc định 30, chỉ ADMIN đọc được nên FE dùng hằng này cho bộ lọc. */
export const EXPIRY_WARNING_DAYS_DEFAULT = 30;

export interface Supplier { supplierId: number; name: string; phone: string; address?: string | null; isActive: boolean }
export interface SupplierRequest { name: string; phone: string; address?: string }
/** `isActive = false` là ngừng hợp tác (BR-KO-02). */
export type UpdateSupplierRequest = Partial<SupplierRequest> & { isActive?: boolean };
export interface SupplierQuery { isActive?: boolean; q?: string }

export interface ReceiptLineRequest { productId: number; quantity: number; unitCost: number; lotNumber?: string; expiryDate?: string }
export interface StockReceiptRequest { supplierId: number; receiptDate: string; note?: string; lines: ReceiptLineRequest[] }
export interface ReceiptLine {
  lineId: number; productId: number; productName: string; quantity: number; unitCost: number;
  lotNumber?: string | null; expiryDate?: string | null; stockLotId?: number | null;
}
export interface StockReceipt {
  receiptId: number; code: string; branchId: number; supplierId: number; supplierName: string; receiptDate: string;
  status: ReceiptStatus; note?: string | null; lines: ReceiptLine[]; createdBy: number;
  confirmedBy?: number | null; confirmedAt?: string | null; cancelledBy?: number | null; cancelledAt?: string | null; cancelReason?: string | null;
}
export interface StockReceiptSummary {
  receiptId: number; code: string; supplierName: string; receiptDate: string; status: ReceiptStatus; lineCount: number; totalCost: number;
}
export interface ReceiptQuery { status?: ReceiptStatus; from?: string; to?: string; supplierId?: number; page?: number; size?: number }
export interface CancelReceiptRequest { reason?: string }

export interface InventoryItem {
  productId: number; productName: string; sku: string; unit: string; productType: ProductType; tracksExpiry: boolean;
  totalQuantity: number; availableQuantity: number; minQuantity: number; belowMin: boolean;
  nearestExpiryDate?: string | null; expiredQuantity: number;
}
export interface InventoryQuery { q?: string; productType?: ProductType; belowMin?: boolean; expiringWithinDays?: number; page?: number; size?: number }
export interface StockLot { stockLotId: number; lotNumber?: string | null; expiryDate?: string | null; quantity: number; isDefault: boolean; expired: boolean }

export interface AdjustmentLineRequest { stockLotId: number; quantityDelta: number }
export interface StockAdjustmentRequest { reason: AdjustmentReason; note?: string; lines: AdjustmentLineRequest[] }
export interface AdjustmentLine {
  stockLotId: number; productId: number; productName: string; lotNumber?: string | null; quantityDelta: number; balanceAfter: number;
}
export interface StockAdjustment {
  adjustmentId: number; code: string; branchId: number; reason: AdjustmentReason; note?: string | null;
  lines: AdjustmentLine[]; createdBy: number; createdAt: string;
}
export interface AdjustmentQuery { from?: string; to?: string; page?: number; size?: number }
```

- [ ] **Step 2: Viết client** `src/shared/api/inventory.api.ts`

```ts
// Kho (UC73–76) theo docs/api/inventory-v1.md #1–17. Ghi: BRANCH_MANAGER; xem tồn: A05–A08; lô: A05, A06.
// Chi nhánh lấy từ người gọi (không có tham số branchId); nhà cung cấp dùng chung toàn chuỗi.
import type { PageResponse } from '../types';
import type {
  AdjustmentQuery, CancelReceiptRequest, InventoryItem, InventoryQuery, ReceiptQuery, StockAdjustment, StockAdjustmentRequest,
  StockLot, StockReceipt, StockReceiptRequest, StockReceiptSummary, Supplier, SupplierQuery, SupplierRequest, UpdateSupplierRequest,
} from '../types/inventory';
import { apiClient } from './axios';

const get = async <T>(url: string, params?: object): Promise<T> => (await apiClient.get(url, { params })).data.data;
const post = async <T>(url: string, body?: object): Promise<T> => (await apiClient.post(url, body)).data.data;
const put = async <T>(url: string, body: object): Promise<T> => (await apiClient.put(url, body)).data.data;
const patch = async <T>(url: string, body: object): Promise<T> => (await apiClient.patch(url, body)).data.data;

export const inventoryApi = {
  listSuppliers: (query: SupplierQuery = {}) => get<Supplier[]>('/api/suppliers', query),
  createSupplier: (body: SupplierRequest) => post<Supplier>('/api/suppliers', body),
  updateSupplier: (supplierId: number, body: UpdateSupplierRequest) => patch<Supplier>(`/api/suppliers/${supplierId}`, body),
  deleteSupplier: async (supplierId: number): Promise<void> => {
    await apiClient.delete(`/api/suppliers/${supplierId}`);
  },

  listReceipts: (query: ReceiptQuery) => get<PageResponse<StockReceiptSummary>>('/api/stock-receipts', query),
  createReceipt: (body: StockReceiptRequest) => post<StockReceipt>('/api/stock-receipts', body),
  getReceipt: (receiptId: number) => get<StockReceipt>(`/api/stock-receipts/${receiptId}`),
  updateReceipt: (receiptId: number, body: StockReceiptRequest) => put<StockReceipt>(`/api/stock-receipts/${receiptId}`, body),
  confirmReceipt: (receiptId: number) => post<StockReceipt>(`/api/stock-receipts/${receiptId}/confirm`),
  /** YAML: body bắt buộc dù mọi trường tùy chọn → luôn gửi object. */
  cancelReceipt: (receiptId: number, body: CancelReceiptRequest = {}) => post<StockReceipt>(`/api/stock-receipts/${receiptId}/cancel`, body),

  listInventory: (query: InventoryQuery) => get<PageResponse<InventoryItem>>('/api/inventory', query),
  getInventoryItem: (productId: number) => get<InventoryItem>(`/api/inventory/${productId}`),
  listLots: (productId: number) => get<StockLot[]>(`/api/inventory/${productId}/lots`),
  setMinQuantity: (productId: number, minQuantity: number) =>
    put<InventoryItem>(`/api/inventory/${productId}/min-quantity`, { minQuantity }),

  createAdjustment: (body: StockAdjustmentRequest) => post<StockAdjustment>('/api/stock-adjustments', body),
  listAdjustments: (query: AdjustmentQuery) => get<PageResponse<StockAdjustment>>('/api/stock-adjustments', query),
  getAdjustment: (adjustmentId: number) => get<StockAdjustment>(`/api/stock-adjustments/${adjustmentId}`),
};
```

- [ ] **Step 3: Viết hook** `src/shared/hooks/useInventory.ts`

```ts
// React Query cho kho (UC73–76): khóa gốc ['inventory']; lệnh ghi làm mới cả gốc (như useCatalog.ts).
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { inventoryApi } from '../api/inventory.api';
import type { AdjustmentQuery, InventoryQuery, ReceiptQuery, SupplierQuery } from '../types/inventory';

export const useSuppliers = (query: SupplierQuery = {}) =>
  useQuery({ queryKey: ['inventory', 'suppliers', query], queryFn: () => inventoryApi.listSuppliers(query) });
export const useReceipts = (query: ReceiptQuery) =>
  useQuery({ queryKey: ['inventory', 'receipts', query], queryFn: () => inventoryApi.listReceipts(query), placeholderData: keepPreviousData });
export const useReceipt = (receiptId: number | null) =>
  useQuery({ queryKey: ['inventory', 'receipt', receiptId], queryFn: () => inventoryApi.getReceipt(receiptId!), enabled: receiptId != null });
export const useInventoryItems = (query: InventoryQuery) =>
  useQuery({ queryKey: ['inventory', 'items', query], queryFn: () => inventoryApi.listInventory(query), placeholderData: keepPreviousData });
export const useStockLots = (productId: number | null) =>
  useQuery({ queryKey: ['inventory', 'lots', productId], queryFn: () => inventoryApi.listLots(productId!), enabled: productId != null });
export const useAdjustments = (query: AdjustmentQuery) =>
  useQuery({ queryKey: ['inventory', 'adjustments', query], queryFn: () => inventoryApi.listAdjustments(query), placeholderData: keepPreviousData });

export function useInventoryMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({ mutationFn: fn, onSuccess: () => queryClient.invalidateQueries({ queryKey: ['inventory'] }) });
}
```

- [ ] **Step 4: Test nhà cung cấp (đỏ)** — `src/shared/api/mock/inventory.mock.test.ts`, khuôn `catalog.mock.test.ts` (`client = axios.create(); installMockApi(client)`, `as(email)`, `failure()`, `ruleOf()`); `manager = as('manager@store1.vn')`, `manager2 = as('manager2@store2.vn')`, `desk = as('reception@store1.vn')`, `vet = as('doctor@store1.vn')`. Ca test:

```ts
describe('nhà cung cấp (UC73, BR-KO-02)', () => {
  it('quản lý chi nhánh xem cả nhà cung cấp ngừng hợp tác, lọc được isActive; lễ tân 403', async () => {
    const all = await client.get('/api/suppliers', await manager());
    expect(all.data.data.map((s: { supplierId: number }) => s.supplierId)).toEqual([1, 2, 3, 4]);
    const active = await client.get('/api/suppliers', { params: { isActive: true }, ...(await manager()) });
    expect(active.data.data.every((s: { isActive: boolean }) => s.isActive)).toBe(true);
    expect((await failure(client.get('/api/suppliers', await desk()))).status).toBe(403);
  });
  it('thêm: SĐT sai mẫu → 400 theo trường; sửa ngừng hợp tác', async () => {
    const bad = await failure(client.post('/api/suppliers', { name: 'NCC mới', phone: '12345' }, await manager()));
    expect(bad.data.message).toContain('phone:');
    const res = await client.patch('/api/suppliers/2', { isActive: false }, await manager());
    expect(res.data.data.isActive).toBe(false);
  });
  it('xóa nhà cung cấp đã có phiếu nhập → BR-KO-02; chưa có → 204', async () => {
    expect(ruleOf(await failure(client.delete('/api/suppliers/1', await manager())))).toBe('BR-KO-02');
    expect((await client.delete('/api/suppliers/4', await manager())).status).toBe(204);
  });
});
```

Run: `npx vitest run src/shared/api/mock/inventory.mock.test.ts` — Expected: FAIL ("Chưa có mock cho GET /api/suppliers").

- [ ] **Step 5: Nền mock + 4 handler nhà cung cấp** — `inventory.mock.ts` theo đúng khuôn `customer-pet.mock.ts` (state + `seed()` + `load()`/`save()` khóa `petcare-mock-inventory`, `bodyOf`, `isReply`). Nền chung:

```ts
const BM: readonly Role[] = ['BRANCH_MANAGER'];
const STOCK_READ: readonly Role[] = ['BRANCH_MANAGER', 'RECEPTIONIST', 'VET', 'CARETAKER'];
const LOT_READ: readonly Role[] = ['BRANCH_MANAGER', 'RECEPTIONIST'];
const allow = (roles: readonly Role[], h: MockHandler): MockHandler => (req) => (roles.includes(req.account!.role) ? h(req) : denied());
const branchOf = (req: MockRequest) => branchIdOf(req.account!.id)!;
const productOf = (productId: number) => catalogProducts().find((p) => p.productId === productId);
const SUPPLIER_PHONE = /^0[0-9]{9,10}$/;

interface ItemRow { id: number; branchId: number; productId: number; minQuantity: number }
interface LotRow { id: number; itemId: number; lotNumber: string | null; expiryDate: string | null; quantity: number; isDefault: boolean }
interface LineRow { lineId: number; productId: number; quantity: number; unitCost: number; lotNumber: string | null; expiryDate: string | null; stockLotId: number | null }
interface ReceiptRow {
  receiptId: number; code: string; branchId: number; supplierId: number; receiptDate: string; status: ReceiptStatus; note: string | null;
  lines: LineRow[]; createdBy: number; confirmedBy: number | null; confirmedAt: string | null;
  cancelledBy: number | null; cancelledAt: string | null; cancelReason: string | null;
}
interface State { seq: number; suppliers: Supplier[]; items: ItemRow[]; lots: LotRow[]; receipts: ReceiptRow[]; adjustments: StockAdjustment[] }
```

Seed (ngày tương đối, `today = localIsoDate()`):
- Nhà cung cấp: #1 "Công ty Royal Canin Việt Nam" (đang hợp tác, có phiếu), #2 "Dược phẩm Thú y Hanvet" (đang hợp tác, có phiếu), #3 "Pet Mart phân phối" (ngừng hợp tác), #4 "Virbac Việt Nam" (đang hợp tác, chưa có phiếu).
- Tồn chi nhánh 1 (sản phẩm theo `catalog.mock`): #1 Royal Canin lô mặc định 12, min 5 · #2 Pate Whiskas lô mặc định 3, min 20 (dưới ngưỡng) · #3 Amoxicillin lô `AMX2405` hạn `addDays(today, 20)` SL 200 và `AMX2501` hạn `addDays(today, 400)` SL 500, min 100 · #5 Rabisin lô `RB2401` hạn `addDays(today, 260)` SL 15 (phiếu #1 nhập 18, đã tiêm 3) và `RB2309` hạn `addDays(today, -16)` SL 2 (hết hạn), min 10 · #6 Vanguard lô `VG2402` hạn `addDays(today, 160)` SL 4, min 5 (dưới ngưỡng).
- Tồn chi nhánh 2: #1 Royal Canin lô mặc định 7.
- Phiếu chi nhánh 1: #1 CONFIRMED (NCC #2: Amoxicillin `AMX2501` 500 × 5 000; Rabisin `RB2401` 18 × 110 000) · #2 DRAFT (NCC #1: Royal Canin 10 × 380 000; Vanguard 10 × 140 000 **chưa có số lô / hạn**) · #3 CANCELLED (NCC #2, nháp bị hủy).
- Điều chỉnh: #1 `DAMAGED`, Royal Canin lô mặc định −1, `balanceAfter` 12.

Handler: `GET /api/suppliers` (lọc `isActive`, `q` theo tên / SĐT bằng `foldVi`), `POST` (kiểm `name` bắt buộc ≤ 200, `phone` theo `SUPPLIER_PHONE`, `address` ≤ 300 → 201), `PATCH /:supplierId` (từng trường; `isActive` boolean), `DELETE /:supplierId` (có phiếu nhập ở bất kỳ chi nhánh → `ruleFail('BR-KO-02', 'Nhà cung cấp đã có phiếu nhập, chỉ chuyển ngừng hợp tác được')`; không → 204). Tất cả bọc `allow(BM, …)`. Thêm `export const catalogProducts = (): Product[] => load().products;` vào `catalog.mock.ts`, gộp `...inventoryRoutes` vào `ROUTES` ở `mock-api.ts`.

- [ ] **Step 6:** Run `npx vitest run src/shared/api/mock/inventory.mock.test.ts` — Expected: PASS.
- [ ] **Step 7: Commit** `git add FE/src/shared && git commit -m "T24 FE kho: kiểu, client, hook, mock nhà cung cấp (UC73)"`

### Task 2: Mock tồn kho theo lô, tồn tối thiểu (UC75, BR-KO-01, 07)

**Files:** Modify `inventory.mock.ts`, `inventory.mock.test.ts`
**Interfaces:** Consumes nền Task 1. Produces `itemView(s, item, today)`, `isExpired(lot, today)`.

- [ ] **Step 1: Test (đỏ)**

```ts
describe('tồn kho (UC75)', () => {
  it('tính tồn khả dụng bỏ lô hết hạn; dưới ngưỡng so trên tồn khả dụng (BR-KO-01, 07)', async () => {
    const res = await client.get('/api/inventory', { params: { q: 'rabisin' }, ...(await desk()) });
    expect(res.data.data.content[0]).toMatchObject({ productId: 5, totalQuantity: 17, availableQuantity: 15, expiredQuantity: 2, minQuantity: 10, belowMin: false });
    const below = await client.get('/api/inventory', { params: { belowMin: true }, ...(await manager()) });
    expect(below.data.data.content.map((i: { productId: number }) => i.productId)).toEqual([2, 6]);
  });
  it('lọc sắp hết hạn trong 30 ngày; chi nhánh 2 chỉ thấy tồn của mình', async () => {
    const soon = await client.get('/api/inventory', { params: { expiringWithinDays: 30 }, ...(await manager()) });
    expect(soon.data.data.content.map((i: { productId: number }) => i.productId)).toEqual([3]);
    const other = await client.get('/api/inventory', await manager2());
    expect(other.data.data.content).toMatchObject([{ productId: 1, totalQuantity: 7 }]);
  });
  it('lô theo FEFO kèm cờ hết hạn; bác sĩ xem tồn nhưng không xem lô; SUPER_MANAGER 403', async () => {
    const lots = await client.get('/api/inventory/5/lots', await desk());
    expect(lots.data.data.map((l: { lotNumber: string; expired: boolean }) => [l.lotNumber, l.expired])).toEqual([['RB2309', true], ['RB2401', false]]);
    expect((await client.get('/api/inventory/5', await vet())).data.data.availableQuantity).toBe(15);
    expect((await failure(client.get('/api/inventory/5/lots', await vet()))).status).toBe(403);
    expect((await failure(client.get('/api/inventory', await as('chuoi@petcare.vn')))).status).toBe(403);
  });
  it('đặt tồn tối thiểu: quản lý được, số âm 400, lễ tân 403, sản phẩm lạ 404; sản phẩm chưa có tồn thì tạo dòng (M3)', async () => {
    const res = await client.put('/api/inventory/4/min-quantity', { minQuantity: 6 }, await manager());
    expect(res.data.data).toMatchObject({ productId: 4, totalQuantity: 0, minQuantity: 6, belowMin: true });
    expect((await failure(client.put('/api/inventory/4/min-quantity', { minQuantity: -1 }, await manager()))).status).toBe(400);
    expect((await failure(client.put('/api/inventory/4/min-quantity', { minQuantity: 1 }, await desk()))).status).toBe(403);
    expect((await failure(client.put('/api/inventory/999/min-quantity', { minQuantity: 1 }, await manager()))).status).toBe(404);
  });
});
```

- [ ] **Step 2:** Run test — Expected FAIL (route chưa có).
- [ ] **Step 3: Cài** lõi tính tồn và 4 handler:

```ts
/** M4: lô hết hạn khi hạn dùng trước hôm nay (giờ VN); lô mặc định không hết hạn. */
const isExpired = (lot: LotRow, today: string) => lot.expiryDate != null && lot.expiryDate < today;
const sum = (xs: number[]) => xs.reduce((a, b) => a + b, 0);

function itemView(s: State, item: ItemRow, today: string): InventoryItem {
  const p = productOf(item.productId)!;
  const lots = s.lots.filter((l) => l.itemId === item.id);
  const total = sum(lots.map((l) => l.quantity));
  const expired = sum(lots.filter((l) => isExpired(l, today)).map((l) => l.quantity));
  const nearest = lots.filter((l) => l.quantity > 0 && l.expiryDate && !isExpired(l, today)).map((l) => l.expiryDate!).sort()[0] ?? null;
  return {
    productId: p.productId, productName: p.name, sku: p.sku, unit: p.unit, productType: p.productType, tracksExpiry: p.tracksExpiry,
    totalQuantity: total, availableQuantity: total - expired, minQuantity: item.minQuantity,
    belowMin: total - expired < item.minQuantity, nearestExpiryDate: nearest, expiredQuantity: expired,
  };
}
```

`GET /api/inventory` (`allow(STOCK_READ)`: dòng của `branchOf(req)`, lọc `q` theo tên / SKU bằng `foldVi`, `productType`, `belowMin === 'true'`, `expiringWithinDays` theo M7; sắp theo tên; trang hóa như `catalog.mock` `listProducts`) · `GET /api/inventory/:productId` (M2) · `GET /api/inventory/:productId/lots` (`allow(LOT_READ)`, M5, mỗi lô `{ stockLotId, lotNumber, expiryDate, quantity, isDefault, expired }`) · `PUT /api/inventory/:productId/min-quantity` (`allow(BM)`; `minQuantity` nguyên ≥ 0 → `invalid`; sản phẩm lạ 404; M3).

- [ ] **Step 4:** Run — Expected PASS. **Step 5: Commit** "T24 FE kho: mock tồn theo lô, tồn tối thiểu (UC75)".

### Task 3: Mock phiếu nhập kho — FSM #9, cộng lô, hủy trừ lại (UC74, BR-KO-02, 03, 04)

**Files:** Modify `inventory.mock.ts`, `inventory.mock.test.ts`
**Interfaces:** Consumes `itemView`, `isExpired`. Produces `lotForLine`, `cancelShortages`.

- [ ] **Step 1: Test (đỏ)** — ca chính (đủ code như Task 2):
  1. Tạo nháp → 201 `status: 'DRAFT'`, `code` khớp `/^PN-\d{6}-\d{4}$/`; nháp với NCC #3 → `BR-KO-02`; sản phẩm lạ → 404.
  2. Xác nhận phiếu #2 (Vanguard thiếu số lô / hạn) → `BR-KO-03`; `PUT` bổ sung lô `VG2402` + hạn cũ → xác nhận 200 `CONFIRMED`, mọi dòng có `stockLotId`; `GET /inventory/6` tăng 10 và `/lots` **không** sinh lô mới (cộng vào `VG2402`) — Review Focus 2; Royal Canin (lô mặc định) tăng 10.
  3. Hạn dùng không sau ngày nhập → `BR-KO-03`; phiếu không có dòng nào → `BR-KO-03` (M6).
  4. `confirm` / `PUT` phiếu `CONFIRMED` → 409.
  5. Hủy phiếu #1 (`RB2401` còn 15 < 18) → `BR-KO-04`, message có "phiếu điều chỉnh"; tồn không đổi.
  6. Phiếu nhập 2 dòng cùng lô `AMX2501` (300 + 300), xác nhận, điều chỉnh −200 lô đó, hủy → `BR-KO-04` (cộng dồn 600 > tồn) — Review Focus 1.
  7. Hủy nháp → `CANCELLED`, tồn không đổi; hủy phiếu `CANCELLED` → 409; hủy phiếu `CONFIRMED` đủ tồn → tồn giảm đúng.
  8. `manager2` mở phiếu #1 → 403 `ACCESS_DENIED_SCOPE_MISMATCH`; lễ tân → 403; danh sách lọc `status=DRAFT` chỉ còn phiếu nháp, `totalCost` = Σ quantity × unitCost.
- [ ] **Step 2:** Run — FAIL.
- [ ] **Step 3: Cài** 6 handler (`allow(BM)`): `GET /api/stock-receipts` (của chi nhánh; lọc `status`, `supplierId`, `from`/`to` theo `receiptDate`; mới nhất trước; trang), `POST` (kiểm kiểu: `supplierId`, `receiptDate` yyyy-MM-dd, `lines` mảng; mỗi dòng `productId`, `quantity`, `unitCost` nguyên ≥ 0, `lotNumber` ≤ 50, `expiryDate` dạng ngày → 404 sản phẩm lạ → BR-KO-02 NCC ngừng → tạo `DRAFT`), `GET /:receiptId` (khác chi nhánh 403), `PUT /:receiptId` (như POST, thay toàn bộ dòng — A2; không còn `DRAFT` → 409), `POST /:receiptId/confirm`, `POST /:receiptId/cancel` (`reason` ≤ 300). Lõi:

```ts
/** BR-KO-03 lúc xác nhận; trả câu báo đầu tiên hoặc null. */
function confirmProblem(r: ReceiptRow): string | null {
  if (r.lines.length === 0) return 'Phiếu nhập chưa có dòng nào';
  for (const l of r.lines) {
    const p = productOf(l.productId)!;
    if (!(l.quantity > 0)) return `${p.name}: số lượng phải lớn hơn 0`;
    if (p.tracksExpiry && (!l.lotNumber || !l.expiryDate)) return `${p.name}: sản phẩm quản lý hạn dùng phải có số lô và hạn dùng`;
    if (p.tracksExpiry && l.expiryDate! <= r.receiptDate) return `${p.name}: hạn dùng phải sau ngày nhập`;
  }
  return null;
}

/** Lô nhận hàng: không quản lý hạn → lô mặc định; cùng số lô + hạn → cộng vào lô cũ ([ERD] uq_stock_lots_lot). */
function lotForLine(s: State, item: ItemRow, line: LineRow, tracksExpiry: boolean): LotRow {
  const found = s.lots.find((l) =>
    l.itemId === item.id && (tracksExpiry ? !l.isDefault && l.lotNumber === line.lotNumber && l.expiryDate === line.expiryDate : l.isDefault));
  if (found) return found;
  const lot: LotRow = { id: ++s.seq, itemId: item.id, lotNumber: tracksExpiry ? line.lotNumber! : null, expiryDate: tracksExpiry ? line.expiryDate! : null, quantity: 0, isDefault: !tracksExpiry };
  s.lots.push(lot);
  return lot;
}

/** BR-KO-04: cộng dồn số lượng theo lô rồi so với tồn hiện tại. */
function cancelShortages(s: State, r: ReceiptRow): string[] {
  const need = new Map<number, number>();
  for (const l of r.lines) need.set(l.stockLotId!, (need.get(l.stockLotId!) ?? 0) + l.quantity);
  return [...need].flatMap(([lotId, qty]) => {
    const lot = s.lots.find((x) => x.id === lotId)!;
    return lot.quantity < qty ? [`lô ${lot.lotNumber ?? 'mặc định'} còn ${lot.quantity}, cần trừ ${qty}`] : [];
  });
}
```

Xác nhận theo thứ tự: 404 → khác chi nhánh 403 → `BR-KO-02` (NCC ngừng) → `BR-KO-03` (`confirmProblem`) → trạng thái khác `DRAFT` 409 → tạo dòng tồn nếu chưa có, cộng lô, gán `stockLotId`, `confirmedBy/At`. Hủy: `CANCELLED` 409; `CONFIRMED` có thiếu → `ruleFail('BR-KO-04', 'Không hủy được: ' + thiếu.join('; ') + '. Dùng phiếu điều chỉnh tồn (BR-KO-06)')`; đủ → trừ lô; ghi `cancelledBy/At/Reason`.
- [ ] **Step 4:** PASS. **Step 5: Commit** "T24 FE kho: mock phiếu nhập kho DRAFT/CONFIRMED/CANCELLED (UC74)".

### Task 4: Mock điều chỉnh tồn (UC76, BR-KO-01, 06)

**Files:** Modify `inventory.mock.ts`, `inventory.mock.test.ts`

- [ ] **Step 1: Test (đỏ):** `OTHER` không ghi chú → `BR-KO-06`; giảm `RB2401` −16 (còn 15) → `BR-KO-06` và tồn không đổi; `quantityDelta: 0` hoặc `lines: []` → 400 `VALIDATION_FAILED`; lô của chi nhánh 2 → 404; `EXPIRED` −2 lô `RB2309` → 201, `code` `/^DC-\d{6}-\d{4}$/`, dòng có `balanceAfter: 0`, `GET /inventory/5` `expiredQuantity: 0`; Royal Canin lô mặc định +3 (A4) → tồn 15; danh sách mới nhất trước, lọc `from`/`to` theo ngày tạo; lễ tân 403.
- [ ] **Step 2:** FAIL. **Step 3: Cài** 3 handler (`allow(BM)`): kiểm `reason` thuộc enum, `lines` ≥ 1 dòng, mỗi dòng `stockLotId` nguyên, `quantityDelta` nguyên ≠ 0 → lô phải thuộc chi nhánh (404) → `OTHER` thiếu `note` → `BR-KO-06` → tính số dư mới theo từng lô (cộng dồn các dòng cùng lô); âm → `ruleFail('BR-KO-06', 'Giảm quá tồn của lô …')` → ghi lô, tạo phiếu (`createdAt = new Date().toISOString()`, `balanceAfter` theo từng dòng). `GET` danh sách / chi tiết (khác chi nhánh 403).
- [ ] **Step 4:** PASS. **Step 5: Commit** "T24 FE kho: mock điều chỉnh tồn (UC76)".

### Task 5: Trang kho — khung tab theo role, tab Tồn kho, tab Nhà cung cấp, menu và route

**Files:**
- Modify: `src/pages/admin/AdminWarehousePage.tsx` (viết lại), `src/app/App.tsx`, `src/shared/constants/staff-menu.ts`, `staff-menu.test.ts`, `src/app/App.routes.test.tsx`
- Create: `src/pages/admin/warehouse/StockTab.tsx`, `SuppliersTab.tsx`, `src/pages/admin/AdminWarehousePage.test.tsx`

**Interfaces:** Consumes hook Task 1. Produces `TABS: { key: 'stock' | 'receipts' | 'adjustments' | 'suppliers'; label: string; managerOnly: boolean }[]`.

- [ ] **Step 1: Test (đỏ)** `AdminWarehousePage.test.tsx` theo khuôn `AdminCatalogPage.test.tsx` (`renderAt(path)` với `<Route path="/admin/warehouse/:tab?">` + `Where`):

```tsx
it('lễ tân chỉ thấy tab Tồn kho, mở thẳng tab phiếu nhập bị đưa về tồn kho, không sửa tồn tối thiểu', async () => {
  await signIn('reception@store1.vn');
  renderAt('/admin/warehouse/receipts');
  expect(await screen.findByTestId('where')).toHaveTextContent('/admin/warehouse/stock');
  expect(screen.getAllByRole('tab').map((t) => t.textContent)).toEqual(['Tồn kho']);
  const row = await rowOf('Vaccine Dại Rabisin');
  expect(within(row).getByText(/15\s*\/\s*17/)).toBeInTheDocument(); // khả dụng / tổng
  expect(within(row).queryByRole('button', { name: /Tồn tối thiểu/ })).not.toBeInTheDocument();
});
it('quản lý thấy 4 tab; bộ lọc dưới ngưỡng; xem lô có cờ hết hạn; sửa tồn tối thiểu', async () => {
  await signIn('manager@store1.vn');
  const user = renderAt('/admin/warehouse');
  expect(screen.getAllByRole('tab').map((t) => t.textContent)).toEqual(['Tồn kho', 'Phiếu nhập', 'Điều chỉnh tồn', 'Nhà cung cấp']);
  await user.click(screen.getByLabelText('Chỉ hàng dưới tồn tối thiểu'));
  expect(await screen.findByText('Pate Whiskas 85g')).toBeInTheDocument();
  await user.click(within(await rowOf('Vaccine Dại Rabisin')).getByRole('button', { name: 'Xem lô' }));
  expect(within(screen.getByRole('dialog')).getByText('RB2309')).toBeInTheDocument();
});
it('nhà cung cấp: xóa nhà cung cấp đã có phiếu báo BR-KO-02; ngừng hợp tác', async () => {
  await signIn('manager@store1.vn');
  const user = renderAt('/admin/warehouse/suppliers');
  await user.click(within(await rowOf('Công ty Royal Canin Việt Nam')).getByRole('button', { name: 'Xóa' }));
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Xóa' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('chỉ chuyển ngừng hợp tác được');
  await user.click(within(await rowOf('Dược phẩm Thú y Hanvet')).getByRole('button', { name: 'Ngừng hợp tác' }));
  expect(await within(await rowOf('Dược phẩm Thú y Hanvet')).findByRole('button', { name: 'Hợp tác lại' })).toBeInTheDocument();
});
```

- [ ] **Step 2:** Run `npx vitest run src/pages/admin/AdminWarehousePage.test.tsx` — FAIL.
- [ ] **Step 3: Cài**
  - `AdminWarehousePage`: khuôn `AdminCatalogPage.tsx` (`useParams().tab`, `Tabs`, `navigate('/admin/warehouse/' + v)`); `TABS` lọc `managerOnly` theo `useAccount()?.role === 'BRANCH_MANAGER'`; tab lạ hoặc không được phép → `<Navigate to="/admin/warehouse/stock" replace />` (giữ `search`).
  - `StockTab`: thanh lọc (ô tìm `useDebounce`, `select` loại sản phẩm đọc `?productType=` ban đầu, `Checkbox` "Chỉ hàng dưới tồn tối thiểu", "Sắp hết hạn trong 30 ngày"), bảng `.table`: SKU · Sản phẩm · Loại · Khả dụng / Tổng (đơn vị) · Hết hạn · Hạn gần nhất · Tồn tối thiểu (quản lý: nút "Tồn tối thiểu …" mở `FormModal` số nguyên ≥ 0) · huy hiệu `StatusBadge` "Dưới ngưỡng" (warning), "Có lô hết hạn" (danger); nút "Xem lô" mở `DetailModal` danh sách lô (`useStockLots`). Phân trang inline như `ProductsTab`.
  - `SuppliersTab`: bảng tên · SĐT · địa chỉ · trạng thái; lọc đang hợp tác / tất cả; thêm / sửa `FormModal` (lỗi theo trường từ `fieldErrorsOf`); nút "Ngừng hợp tác" / "Hợp tác lại" (`PATCH isActive`); "Xóa" (`ConfirmModal`) → lỗi `BR-KO-02` hiện `NoticeBar`.
  - `App.tsx`: `/admin/warehouse` → `/admin/warehouse/:tab?`; `/admin/purchasing` → `<Navigate to="/admin/warehouse/receipts" replace />`; `/admin/vaccines` → `<Navigate to="/admin/warehouse/stock?productType=VACCINE" replace />`.
  - `staff-menu.ts`: hai mục cũ `hidden: true`; `staff-menu.test.ts` dòng RECEPTIONIST bỏ `'Vaccine'`.
  - `App.routes.test.tsx`: VET mở `/admin/warehouse` → 403; lễ tân mở `/admin/vaccines` → đến `/admin/warehouse/stock`.
- [ ] **Step 4:** PASS (+ `staff-menu.test`, `App.routes.test`). **Step 5: Commit** "T24 FE kho: trang kho, tồn kho, nhà cung cấp, menu".

### Task 6: Tab Phiếu nhập + form phiếu (UC74)

**Files:** Create `src/pages/admin/warehouse/ReceiptsTab.tsx`, `ReceiptForm.tsx`; Modify `AdminWarehousePage.test.tsx`

- [ ] **Step 1: Test (đỏ):**
  1. Mở phiếu nháp (`PN-…` của NCC Royal Canin) → "Xác nhận nhập kho" → `FormError` "Vaccine 5 bệnh Vanguard: sản phẩm quản lý hạn dùng phải có số lô và hạn dùng"; phiếu vẫn nháp.
  2. Sửa phiếu: nhập số lô `VG2402` + hạn → Lưu → Xác nhận → huy hiệu "Đã nhập kho"; tab Tồn kho: Vanguard khả dụng 14.
  3. Hủy phiếu đã nhập #1 → thông báo lỗi chứa "phiếu điều chỉnh" và nút "Lập phiếu điều chỉnh" chuyển sang tab `adjustments`.
  4. Tạo phiếu mới: ô nhà cung cấp chỉ liệt kê NCC đang hợp tác; thêm dòng sản phẩm quản lý hạn dùng hiện ô Số lô + Hạn dùng; Lưu nháp → dòng mới trong danh sách trạng thái "Nháp".
- [ ] **Step 2:** FAIL. **Step 3: Cài**
  - `ReceiptsTab`: lọc trạng thái / nhà cung cấp / từ – đến; bảng Mã · Ngày nhập · Nhà cung cấp · Số dòng · Tổng tiền · Trạng thái (`StatusBadge`: Nháp neutral, Đã nhập kho success, Đã hủy danger); thao tác theo trạng thái: DRAFT → Sửa, Xác nhận nhập kho, Hủy; CONFIRMED → Xem, Hủy (ô lý do ≤ 300); CANCELLED → Xem. Lỗi `BR-KO-04` → `NoticeBar` + nút "Lập phiếu điều chỉnh" (`navigate('/admin/warehouse/adjustments')`).
  - `ReceiptForm` (`FormModal size="xl"`): nhà cung cấp (`useSuppliers({ isActive: true })`), ngày nhập (mặc định `localIsoDate()`), ghi chú, bảng dòng: chọn sản phẩm (`useProducts({ q, isActive: true })` của `useCatalog`), số lượng, giá nhập, số lô + hạn dùng (chỉ hiện khi `product.tracksExpiry`), xóa dòng, tổng tiền. Lưu nháp gọi `createReceipt` / `updateReceipt`; kiểm phía FE trước khi "Xác nhận" cùng nội dung `confirmProblem` của mock (số lượng > 0, có số lô + hạn với SP có hạn, hạn sau ngày nhập).
- [ ] **Step 4:** PASS. **Step 5: Commit** "T24 FE kho: phiếu nhập kho (UC74)".

### Task 7: Tab Điều chỉnh tồn + form (UC76)

**Files:** Create `src/pages/admin/warehouse/AdjustmentsTab.tsx`, `AdjustmentForm.tsx`; Modify `AdminWarehousePage.test.tsx`

- [ ] **Step 1: Test (đỏ):** chọn lý do "Khác" không ghi chú → lỗi dưới ô Ghi chú, không gọi API; Royal Canin (không quản lý hạn) tự chọn lô mặc định — Review Focus 5; giảm 20 khi lô còn 12 → lỗi "Giảm quá tồn của lô"; lý do "Hết hạn", Rabisin lô `RB2309` −2 → phiếu `DC-…` mới đầu danh sách; tab Tồn kho: Rabisin cột Hết hạn 0.
- [ ] **Step 2:** FAIL. **Step 3: Cài**
  - `AdjustmentsTab`: lọc từ – đến; bảng Mã · Thời điểm · Lý do · Số dòng · Ghi chú; "Xem" mở `DetailModal` các dòng (sản phẩm, lô, ±, số dư sau).
  - `AdjustmentForm` (`FormModal size="lg"`): lý do (4 nhãn `ADJUSTMENT_REASON_LABELS`), ghi chú (bắt buộc khi `OTHER`), các dòng: tìm sản phẩm trong tồn chi nhánh (`useInventoryItems({ q })`), chọn lô (`useStockLots`, SP không có hạn → tự chọn `isDefault`), số tăng / giảm (≠ 0), hiện "còn N"; kiểm FE: giảm ≤ số lượng lô.
- [ ] **Step 4:** PASS. **Step 5: Commit** "T24 FE kho: điều chỉnh tồn (UC76)".

### Task 8: Tài liệu, câu hỏi cho BE-2, kiểm tra toàn bộ

**Files:** Create `docs/testcases/T24-fe.md`; Modify `docs/time.md` (dòng T24), `CLAUDE.md` (Frontend notes)

- [ ] **Step 1:** `docs/testcases/T24-fe.md` theo khuôn `T23-fe.md`: tài khoản (`manager@store1.vn`, `manager2@store2.vn`, `reception@store1.vn`, `doctor@store1.vn`), bảng dữ liệu mẫu (Task 1 Step 5), xóa `petcare-mock-inventory` để làm lại, mỗi mục UC73–76 một bảng `| # | Bước | Kỳ vọng | Test tự động |`, mục cuối "Chưa làm / giả định M1–M8".
- [ ] **Step 2:** Gửi BE-2 danh sách M1–M8 (chủ hợp đồng `inventory-v1.md`, T18) để chốt thành `A6…` trong `docs/api/generator/m_inventory.py`; ghi lại câu trả lời vào testcases.
- [ ] **Step 3:** Kiểm tra: `npx tsc --noEmit` (0 lỗi) · `npx eslint --max-warnings 0` trên các file T24 · `npx vitest run` (0 fail) · `npx vite build` (exit 0) · mở `npm run dev` đi tay mục 3–6 của testcases.
- [ ] **Step 4:** `docs/time.md` dòng T24 → DONE kèm endpoint, số test, giới hạn BE (T18 chưa có); `CLAUDE.md` thêm một câu vị trí code kho. **Commit** "T24 FE kho: test case, tài liệu".
