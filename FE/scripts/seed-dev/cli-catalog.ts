// Seed dev làm giàu catalog + kho (đợt 1, 24/11/2026): danh mục, ~126 sản phẩm mới (thức ăn, bánh thưởng, đồ chơi, vệ sinh, phụ kiện, ổ nằm, thực phẩm chức năng, thuốc,
// vaccine), nhà cung cấp, phiếu nhập (xác nhận, bổ sung hàng, nháp, đã hủy), tồn tối thiểu và phiếu điều chỉnh. Mọi thứ qua HTTP API của BE. Chạy SAU seed giai đoạn 1 (cli.ts):
//   cd FE && SEED_API_URL=http://localhost:8083 npx vite-node scripts/seed-dev/cli-catalog.ts
// Chạy lại được nhiều lần: sản phẩm khóa theo SKU, danh mục / nhà cung cấp theo tên, phiếu nhập và phiếu điều chỉnh theo thẻ `[seed-catalog:…]` trong ghi chú. Thêm sản phẩm
// vào data-catalog.ts SAU lần chạy đầu thì chỉ tạo được sản phẩm, muốn nhập kho cho nó phải thêm phiếu mới (đổi thẻ). Chỉ nhập kho ở chi nhánh 1 (chi nhánh 2 không có quản lý).
// Mã thoát: 0 xong và khớp kỳ vọng; 1 lỗi giữa chừng (chạy lại để làm tiếp); 3 xong nhưng số đếm khác kỳ vọng.
import axios, { isAxiosError } from 'axios';
import { DEV_PASSWORD, SEED } from './data';
import {
  CATALOG, CATEGORY_IMAGE, COST_RATIO, NEW_CATEGORIES, RETIRED_SUPPLIER, SUPPLIER_RECEIPT_DAYS_AGO, SUPPLIERS, TOPUP_DAYS_AGO, TRACKS_EXPIRY, type Cat, type Row, type SupKey,
} from './data-catalog';

const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 60_000 });
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;
const log = (line: string) => console.log(line);

const vnToday = () => new Date(Date.now() + 7 * 3_600_000).toISOString().slice(0, 10);
const addDays = (iso: string, n: number) => new Date(Date.parse(`${iso}T00:00:00Z`) + n * 86_400_000).toISOString().slice(0, 10);
const hash = (s: string) => [...s].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7);

async function call<T>(token: string | null, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  try {
    const res = await client.request({ method, url: path, data: body, params, headers: token ? { Authorization: `Bearer ${token}` } : undefined });
    return res.data.data as T;
  } catch (e) {
    if (isAxiosError(e)) throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    throw e;
  }
}
const login = async (email: string) => (await call<{ accessToken: string }>(null, 'POST', '/api/auth/login', { email, password })).accessToken;

/** Danh sách có thể là mảng trần hoặc trang `{content, totalPages}`: gom hết các trang. */
async function listAll<T>(token: string, path: string, params: object = {}): Promise<T[]> {
  const out: T[] = [];
  for (let page = 0; ; page++) {
    const r = await call<T[] | { content: T[]; totalPages: number }>(token, 'GET', path, undefined, { ...params, page, size: 100 });
    if (Array.isArray(r)) return r;
    out.push(...r.content);
    if (page + 1 >= r.totalPages) return out;
  }
}

interface Product { productId: number; sku: string; imageUrl?: string | null }
interface Lot { stockLotId: number; lotNumber: string; quantity: number; expired: boolean }
interface ReceiptLine { productId: number; quantity: number; unitCost: number; lotNumber?: string; expiryDate?: string }
interface PlannedReceipt { tag: string; supplier: string; daysAgo: number; note: string; lines: { sku: string; qty: number; lot?: string; expiryInDays?: number }[]; fate: 'CONFIRM' | 'DRAFT' | 'CANCEL' }

const all = CATALOG.flatMap(({ cat, rows }) => rows.map((row) => ({ cat, row })));
const productType = (cat: Cat) => (cat === 'Vaccine' ? 'VACCINE' : cat === 'Thuốc' ? 'DRUG' : 'GOODS');
const imageOf = (cat: Cat, row: Row) => (row.rx || row.vaccine ? undefined : CATEGORY_IMAGE[cat]);
const unitCost = (cat: Cat, row: Row) => Math.max(500, Math.round((row.price * COST_RATIO[cat]) / 100) * 100);
/** Hạn dùng mặc định (số ngày kể từ hôm nay) của lô thường, ổn định theo SKU. */
function normalExpiry(cat: Cat, sku: string): number {
  const h = hash(sku) % 120;
  return cat === 'Thức ăn' ? 300 + h : cat === 'Bánh thưởng & snack' ? 200 + h : cat === 'Thực phẩm chức năng' ? 360 + h : cat === 'Thuốc' ? 400 + h : 150 + h;
}

function planReceipts(): PlannedReceipt[] {
  const bySupplier = new Map<SupKey, PlannedReceipt>();
  const topup: PlannedReceipt['lines'] = [];
  for (const { cat, row } of all) {
    if (!row.qty) continue;
    const tracked = TRACKS_EXPIRY.has(cat) || row.rx || !!row.vaccine;
    const expiryInDays = row.flag === 'near' ? 12 + (hash(row.sku) % 14) : row.flag === 'expired' ? -(6 + (hash(row.sku) % 6)) : normalExpiry(cat, row.sku);
    let receipt = bySupplier.get(row.sup);
    if (!receipt) {
      const name = SUPPLIERS.find((s) => s.key === row.sup)!.name;
      receipt = { tag: `R-${row.sup}`, supplier: name, daysAgo: SUPPLIER_RECEIPT_DAYS_AGO[row.sup], note: `Nhập hàng từ ${name}`, lines: [], fate: 'CONFIRM' };
      bySupplier.set(row.sup, receipt);
    }
    receipt.lines.push({ sku: row.sku, qty: row.qty, ...(tracked ? { lot: `${row.sku.slice(0, 40)}-A`, expiryInDays } : {}) });
    if (row.flag === 'top' || row.flag === 'near' || row.flag === 'expired') {
      topup.push({ sku: row.sku, qty: Math.max(8, Math.round(row.qty * 0.6)), lot: `${row.sku.slice(0, 40)}-B`, expiryInDays: normalExpiry(cat, row.sku) + 90 });
    }
  }
  const supplierOf = (key: SupKey) => SUPPLIERS.find((s) => s.key === key)!.name;
  return [
    ...[...bySupplier.values()],
    { tag: 'TOPUP', supplier: supplierOf('petpro'), daysAgo: TOPUP_DAYS_AGO, note: 'Bổ sung hàng bán chạy và thay lô cận hạn', lines: topup, fate: 'CONFIRM' },
    {
      tag: 'DRAFT', supplier: supplierOf('petpro'), daysAgo: 0, note: 'Đặt hàng đợt tới, chưa xác nhận', fate: 'DRAFT',
      lines: [{ sku: 'ANF-ORGANIC-PUPPY-2KG', qty: 12, lot: 'ANF-ORGANIC-PUPPY-2KG-C', expiryInDays: 420 }, { sku: 'SH-SENIOR-3KG', qty: 10, lot: 'SH-SENIOR-3KG-C', expiryInDays: 380 }],
    },
    { tag: 'CANCELLED', supplier: supplierOf('thaiviet'), daysAgo: 20, note: 'Nhập nhầm sản phẩm, đã hủy', fate: 'CANCEL', lines: [{ sku: 'SNK-CATNIP-BISCUIT', qty: 20, lot: 'SNK-CATNIP-BISCUIT-A', expiryInDays: 240 }] },
  ];
}

async function main(): Promise<void> {
  const today = vnToday();
  const sm = await login(SEED.superManager.email);
  const bm = await login(SEED.branchManager.email);
  log(`Seed catalog + kho: BE ${client.defaults.baseURL}, hôm nay ${today}`);

  // 1. Danh mục.
  const categories = new Map((await call<{ categoryId: number; name: string }[]>(sm, 'GET', '/api/product-categories')).map((c) => [c.name, c.categoryId]));
  for (const name of NEW_CATEGORIES) {
    if (categories.has(name)) continue;
    categories.set(name, (await call<{ categoryId: number }>(sm, 'POST', '/api/product-categories', { name })).categoryId);
    log(`  danh mục: tạo "${name}"`);
  }

  // 2. Sản phẩm.
  const vaccineTypes = new Map((await call<{ vaccineTypeId: number; name: string; species: string }[]>(sm, 'GET', '/api/vaccine-types')).map((v) => [`${v.name}|${v.species}`, v.vaccineTypeId]));
  const products = new Map((await listAll<Product>(sm, '/api/products')).map((p) => [p.sku, p]));
  let created = 0;
  for (const { cat, row } of all) {
    if (products.has(row.sku)) continue;
    const type = row.vaccine ? SEED.vaccineTypes.find((v) => v.key === row.vaccine) : undefined;
    const vaccineTypeId = type ? vaccineTypes.get(`${type.name}|${type.species}`) : undefined;
    if (row.vaccine && vaccineTypeId === undefined) throw new Error(`Không thấy loại vaccine "${row.vaccine}" cho ${row.sku}`);
    const body = {
      categoryId: categories.get(cat)!, sku: row.sku, name: row.name, productType: productType(cat), isPrescription: !!row.rx, tracksExpiry: TRACKS_EXPIRY.has(cat) || !!row.rx || !!row.vaccine,
      ...(vaccineTypeId === undefined ? {} : { vaccineTypeId }), unit: row.unit, price: row.price, ...(row.description ? { description: row.description } : {}), ...(imageOf(cat, row) ? { imageUrl: imageOf(cat, row) } : {}),
    };
    const p = await call<Product>(sm, 'POST', '/api/products', body);
    products.set(row.sku, p);
    created++;
  }
  // Sản phẩm của seed đầu chưa có ảnh: gắn ảnh theo danh mục.
  const legacyImages: [string, Cat][] = [['RC-MINI-2KG', 'Thức ăn'], ['WK-PATE-85', 'Thức ăn'], ['VONG-CO-S', 'Phụ kiện'], ['VITA-PET', 'Thuốc']];
  let imaged = 0;
  for (const [sku, cat] of legacyImages) {
    const p = products.get(sku);
    if (p && !p.imageUrl) { await call(sm, 'PATCH', `/api/products/${p.productId}`, { imageUrl: CATEGORY_IMAGE[cat] }); imaged++; }
  }
  log(`  sản phẩm: ${created} mới (tổng ${products.size} theo danh sách), ${imaged} sản phẩm cũ được gắn ảnh`);
  const id = (sku: string) => products.get(sku)?.productId ?? (() => { throw new Error(`Không có sản phẩm ${sku}`); })();

  // 3. Nhà cung cấp.
  const suppliers = new Map((await listAll<{ supplierId: number; name: string }>(bm, '/api/suppliers')).map((s) => [s.name, s.supplierId]));
  for (const s of SUPPLIERS) {
    if (suppliers.has(s.name)) continue;
    suppliers.set(s.name, (await call<{ supplierId: number }>(bm, 'POST', '/api/suppliers', { name: s.name, phone: s.phone, address: s.address })).supplierId);
    log(`  nhà cung cấp: tạo "${s.name}"`);
  }
  if (!suppliers.has(RETIRED_SUPPLIER.name)) {
    const retired = await call<{ supplierId: number }>(bm, 'POST', '/api/suppliers', RETIRED_SUPPLIER);
    await call(bm, 'PATCH', `/api/suppliers/${retired.supplierId}`, { isActive: false });
    suppliers.set(RETIRED_SUPPLIER.name, retired.supplierId);
    log(`  nhà cung cấp: tạo "${RETIRED_SUPPLIER.name}" (đã ngừng hợp tác)`);
  }

  // 4. Phiếu nhập: tìm thẻ đã có trong ghi chú.
  const seenTags = new Set<string>();
  for (const r of await listAll<{ receiptId: number }>(bm, '/api/stock-receipts')) {
    const detail = await call<{ note?: string | null }>(bm, 'GET', `/api/stock-receipts/${r.receiptId}`);
    const tag = detail.note?.match(/\[seed-catalog:([^\]]+)\]/)?.[1];
    if (tag) seenTags.add(tag);
  }
  let receipts = 0;
  for (const plan of planReceipts()) {
    if (seenTags.has(plan.tag)) continue;
    const lines: ReceiptLine[] = plan.lines.map((l) => {
      const { cat, row } = all.find((a) => a.row.sku === l.sku)!;
      return { productId: id(l.sku), quantity: l.qty, unitCost: unitCost(cat, row), ...(l.lot ? { lotNumber: l.lot, expiryDate: addDays(today, l.expiryInDays!) } : {}) };
    });
    const draft = await call<{ receiptId: number }>(bm, 'POST', '/api/stock-receipts', {
      supplierId: suppliers.get(plan.supplier)!, receiptDate: addDays(today, -plan.daysAgo), note: `${plan.note} [seed-catalog:${plan.tag}]`, lines,
    });
    if (plan.fate !== 'DRAFT') await call(bm, 'POST', `/api/stock-receipts/${draft.receiptId}/confirm`);
    if (plan.fate === 'CANCEL') await call(bm, 'POST', `/api/stock-receipts/${draft.receiptId}/cancel`, { reason: 'Nhập nhầm sản phẩm, trả lại nhà cung cấp.' });
    receipts++;
    log(`  phiếu nhập ${plan.tag}: ${lines.length} dòng, ${plan.fate === 'CONFIRM' ? 'đã xác nhận' : plan.fate === 'DRAFT' ? 'nháp' : 'đã hủy'}`);
  }

  // 5. Tồn tối thiểu: tồn thấp (cờ low) đặt cao hơn tồn để có cảnh báo, còn lại bằng khoảng một phần tư lượng nhập.
  const inventory = new Map((await listAll<{ productId: number; minQuantity: number }>(bm, '/api/inventory')).map((i) => [i.productId, i.minQuantity]));
  let mins = 0;
  for (const { row } of all) {
    if (!row.qty) continue;
    const want = row.flag === 'low' ? 10 : Math.max(2, Math.round(row.qty / 4));
    const pid = id(row.sku);
    if (inventory.get(pid) === want) continue;
    await call(bm, 'PUT', `/api/inventory/${pid}/min-quantity`, { minQuantity: want });
    mins++;
  }
  log(`  tồn tối thiểu: ${mins} sản phẩm`);

  // 6. Phiếu điều chỉnh tồn: hỏng, hết hạn, lệch kiểm kê.
  const adjustmentsSeen = new Set<string>();
  for (const a of await listAll<{ adjustmentId: number }>(bm, '/api/stock-adjustments')) {
    const note = (await call<{ note?: string | null }>(bm, 'GET', `/api/stock-adjustments/${a.adjustmentId}`)).note;
    const tag = note?.match(/\[seed-catalog:([^\]]+)\]/)?.[1];
    if (tag) adjustmentsSeen.add(tag);
  }
  const lotsOf = (sku: string) => call<Lot[]>(bm, 'GET', `/api/inventory/${id(sku)}/lots`);
  const adjustments: { tag: string; reason: 'DAMAGED' | 'EXPIRED' | 'COUNT_MISMATCH'; note: string; sku: string; pick: (lots: Lot[]) => Lot | undefined; delta: (lot: Lot) => number }[] = [
    { tag: 'ADJ-1', reason: 'DAMAGED', note: 'Móp hộp khi vận chuyển', sku: 'PED-POUCH-BEEF-130G', pick: (l) => l.find((x) => !x.expired), delta: () => -3 },
    { tag: 'ADJ-2', reason: 'EXPIRED', note: 'Hủy lô đã hết hạn', sku: 'MG-MINI-ADULT-800G', pick: (l) => l.find((x) => x.expired && x.quantity > 0), delta: (l) => -l.quantity },
    { tag: 'ADJ-3', reason: 'COUNT_MISMATCH', note: 'Kiểm kê thấy dư 2 gói', sku: 'WIPE-80', pick: (l) => l.find((x) => !x.expired), delta: () => 2 },
  ];
  let adjusted = 0;
  for (const a of adjustments) {
    if (adjustmentsSeen.has(a.tag)) continue;
    const lot = a.pick(await lotsOf(a.sku));
    if (!lot) { log(`  điều chỉnh ${a.tag}: bỏ qua, không thấy lô phù hợp của ${a.sku}`); continue; }
    await call(bm, 'POST', '/api/stock-adjustments', { reason: a.reason, note: `${a.note} [seed-catalog:${a.tag}]`, lines: [{ stockLotId: lot.stockLotId, quantityDelta: a.delta(lot) }] });
    adjusted++;
  }
  log(`  phiếu nhập mới: ${receipts}; phiếu điều chỉnh mới: ${adjusted}`);

  // 7. Tự kiểm: số sản phẩm hiện ở cửa hàng chi nhánh 1 và số dòng dưới mức tối thiểu.
  const branchId = (await call<{ content?: { branchId: number }[] } | { branchId: number }[]>(null, 'GET', '/api/public/branches'));
  const firstBranch = (Array.isArray(branchId) ? branchId : (branchId.content ?? []))[0]?.branchId;
  const shop = await call<{ totalElements: number }>(null, 'GET', '/api/public/products', undefined, { branchId: firstBranch, size: 1 });
  const expectedShop = 7 + all.filter(({ row }) => row.qty && !row.rx).length;
  const below = (await listAll<{ belowMin: boolean }>(bm, '/api/inventory', { belowMin: true })).length;
  const expectedBelow = all.filter(({ row }) => row.flag === 'low').length;
  log(`\nCửa hàng chi nhánh ${firstBranch}: ${shop.totalElements} sản phẩm hiện (kỳ vọng ${expectedShop}); dòng tồn dưới mức tối thiểu: ${below} (kỳ vọng ít nhất ${expectedBelow})`);
  if (shop.totalElements !== expectedShop || below < expectedBelow) {
    log('Số đếm khác kỳ vọng: dữ liệu đã bị sửa tay hoặc seed chạy trên DB không còn nguyên trạng.');
    process.exitCode = 3;
  } else log('Xong, khớp kỳ vọng.');
}

main().catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp (script bỏ qua phần đã có).`);
  process.exitCode = 1;
});
