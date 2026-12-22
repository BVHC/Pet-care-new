// Lõi seed dev giai đoạn 1: đổ dữ liệu demo vào DB TRỐNG qua chính HTTP API của BE (BE tự áp mọi business rule).
// Nhận AxiosInstance và TempPasswordSource từ ngoài; KHÔNG import import.meta.env, store phiên của FE, localStorage hay
// file mock nào, nên chạy được bằng vite-node (cli.ts) lẫn trong Vitest với lớp mock (dry run).
//
// Thứ tự gọi tuân BR-QT-01 và các ràng buộc của contract (đã đối chiếu docs/api/*-v1.md và code BE):
//   ADMIN ─ tạo SUPER_MANAGER
//   SUPER_MANAGER ─ danh mục, chi nhánh DRAFT, tạo BRANCH_MANAGER
//   BRANCH_MANAGER ─ giờ mở cửa, bật dịch vụ, quota (branch-v1 mục D: chỉ BRANCH_MANAGER của chi nhánh được ghi)
//   SUPER_MANAGER ─ kích hoạt chi nhánh (BR-CN-01 cần BRANCH_MANAGER + giờ mở cửa, nên bước này sau hai bước trên)
//   SUPER_MANAGER ─ tạo lễ tân / bác sĩ / chăm sóc    BRANCH_MANAGER ─ kho    RECEPTIONIST ─ khách và thú cưng
import { isAxiosError, type AxiosInstance } from 'axios';
import { DEV_PASSWORD, SEED, type StaffRole, type StaffSeed } from './data';
import type { TempPasswordSource } from './mailbox';

export interface SeedOptions {
  client: AxiosInstance;
  mailbox: TempPasswordSource;
  log: (line: string) => void;
  /** Thời điểm hiện tại; mọi ngày (giờ mở cửa, hạn lô, ngày nhập) tính từ đây theo giờ VN. */
  now: Date;
  adminEmail: string;
  adminPassword: string;
  /** Mặc định DEV_PASSWORD. */
  devPassword?: string;
}

export interface CreatedAccount {
  accountId: number;
  email: string;
  fullName: string;
  role: StaffRole;
  branchName: string | null;
}

export interface SeedSummary {
  accounts: CreatedAccount[];
  devPassword: string;
}

/** Một bước gọi API thất bại: `message` đã gồm method, path, HTTP status, errorCode và message của BE. */
export class SeedError extends Error {
  constructor(
    readonly step: string,
    message: string,
    readonly status?: number,
    readonly errorCode?: string,
    /** Đã có dữ liệu được ghi vào DB trước khi lỗi (từ bước tạo SUPER_MANAGER trở đi). */
    readonly partial = false,
  ) {
    super(message);
    this.name = 'SeedError';
  }
}

/** DB đã có dữ liệu seed: dừng ngay, không tạo thêm gì (seed chỉ chạy trên DB trống). */
export class AlreadySeededError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'AlreadySeededError';
  }
}

interface Envelope<T> {
  data: T;
}
interface ErrorBody {
  errorCode?: string;
  message?: string;
}
interface Page<T> {
  content: T[];
}
interface LoginData {
  accessToken: string;
  account: { id: number; email: string; role: string; mustChangePassword: boolean };
}
interface StaffData {
  accountId: number;
  email: string;
  role: StaffRole;
}

/** Ngày hôm nay theo giờ nghiệp vụ Asia/Ho_Chi_Minh (không dùng múi giờ máy chạy), dạng yyyy-MM-dd. */
function vnDate(now: Date): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).format(now);
}

/** Cộng / trừ ngày trên chuỗi yyyy-MM-dd (tính theo lịch UTC để không phụ thuộc múi giờ máy). */
function addDays(isoDate: string, days: number): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
}

export async function runSeed(options: SeedOptions): Promise<SeedSummary> {
  const { client, mailbox, log } = options;
  const devPassword = options.devPassword ?? DEV_PASSWORD;
  let stepNo = 0;
  let stepName = 'khởi động';

  /** Từ bước 3 (tạo SUPER_MANAGER) là đã ghi vào DB. */
  const failure = (message: string, status?: number, errorCode?: string) => new SeedError(stepName, message, status, errorCode, stepNo >= 3);

  // ─── HTTP ───

  async function send(method: string, path: string, token: string | null, body?: unknown, params?: Record<string, unknown>) {
    try {
      const response = await client.request({ method, url: path, data: body, params, headers: token ? { Authorization: `Bearer ${token}` } : undefined });
      return { status: response.status, data: response.data as unknown };
    } catch (error) {
      if (isAxiosError(error) && error.response) return { status: error.response.status, data: error.response.data as unknown };
      const where = client.defaults.baseURL ?? '(không có baseURL)';
      const reason = isAxiosError(error) ? (error.code ?? error.message) : error instanceof Error ? error.message : String(error);
      throw failure(`${method} ${path}: không kết nối được BE tại ${where} (${reason}). BE đã chạy chưa?`);
    }
  }

  /** Gọi API, bóc envelope `{data, message, code}`; HTTP >= 400 thành SeedError đọc được. */
  async function call<T = void>(method: string, path: string, token: string | null, body?: unknown, params?: Record<string, unknown>): Promise<T> {
    const { status, data } = await send(method, path, token, body, params);
    if (status >= 400) {
      const error = (data ?? {}) as ErrorBody;
      const code = error.errorCode ? ` ${error.errorCode}` : '';
      throw failure(`${method} ${path} -> HTTP ${status}${code}: ${error.message ?? '(BE không trả message)'}`, status, error.errorCode);
    }
    return (status === 204 ? undefined : (data as Envelope<T>).data) as T;
  }

  async function step<T>(name: string, work: () => Promise<T>): Promise<T> {
    stepName = name;
    log(`[${++stepNo}] ${name}`);
    try {
      return await work();
    } catch (error) {
      throw error instanceof SeedError || error instanceof AlreadySeededError ? error : failure(error instanceof Error ? error.message : String(error));
    }
  }

  const fail = (message: string): never => {
    throw failure(message);
  };
  const detail = (line: string) => log(`      ${line}`);

  // ─── Tài khoản ───

  const login = (email: string, password: string) => call<LoginData>('POST', '/api/auth/login', null, { email, password });

  async function createStaff(token: string, staff: StaffSeed, branchId?: number): Promise<StaffData> {
    const created = await call<StaffData>('POST', '/api/staff', token, {
      email: staff.email,
      phone: staff.phone,
      fullName: staff.fullName,
      role: staff.role,
      ...(branchId === undefined ? {} : { branchId }),
    });
    detail(`${staff.role} ${staff.email} (#${created.accountId}), mật khẩu tạm đã gửi qua email`);
    return created;
  }

  /**
   * Lần đăng nhập đầu của nhân viên (BR-TK-17): mật khẩu tạm lấy từ email → đăng nhập, phải còn `mustChangePassword` →
   * (tùy chọn) thử một API khác phải bị chặn BR-TK-17 → đổi mật khẩu bằng POST /api/me/password → đăng nhập lại bằng
   * mật khẩu dev, hết `mustChangePassword`. Trả token của phiên mới.
   */
  async function firstLogin(staff: StaffSeed, probeGuard = false): Promise<string> {
    const temp = await mailbox.waitForTempPassword(staff.email);
    const first = await login(staff.email, temp);
    if (!first.account.mustChangePassword) fail(`${staff.email}: đăng nhập lần đầu mà mustChangePassword = false (BR-TK-17 chờ true)`);
    if (probeGuard) {
      const blocked = await send('GET', '/api/product-categories', first.accessToken);
      const message = String((blocked.data as ErrorBody | undefined)?.message ?? '');
      if (blocked.status !== 400 || !message.trim().endsWith('(BR-TK-17)')) {
        fail(`BR-TK-17 không chặn API khác khi chưa đổi mật khẩu: GET /api/product-categories -> HTTP ${blocked.status} ${message}`);
      }
      detail('BR-TK-17: API khác bị chặn đến khi đổi mật khẩu (đã kiểm)');
    }
    await call('POST', '/api/me/password', first.accessToken, { currentPassword: temp, newPassword: devPassword });
    const next = await login(staff.email, devPassword);
    if (next.account.mustChangePassword) fail(`${staff.email}: đã đổi mật khẩu mà mustChangePassword vẫn true`);
    detail(`${staff.email} đổi mật khẩu xong`);
    return next.accessToken;
  }

  // ─── 1. ADMIN, kiểm DB trống, SUPER_MANAGER ───

  const admin = await step('ADMIN đăng nhập', async () => {
    const session = await login(options.adminEmail, options.adminPassword);
    if (session.account.role !== 'ADMIN') fail(`${options.adminEmail} có role ${session.account.role}, cần ADMIN`);
    if (session.account.mustChangePassword) {
      fail(`${options.adminEmail} còn mustChangePassword = true nên bị chặn mọi API (BR-TK-17); tạo ADMIN bằng create-admin.sql (must_change_password = false)`);
    }
    return session.accessToken;
  });

  await step('Kiểm tra DB trống (chưa có dữ liệu seed)', async () => {
    const sm = SEED.superManager;
    const staff = await call<Page<{ email: string }>>('GET', '/api/staff', admin, undefined, { q: sm.email, size: 20 });
    if (staff.content.some((s) => s.email.toLowerCase() === sm.email)) {
      throw new AlreadySeededError(`DB đã có dữ liệu seed (tài khoản ${sm.email} tồn tại). Seed chỉ chạy trên DB trống: reset bằng "docker compose down -v" rồi chạy lại từ đầu.`);
    }
    const branches = await call<{ name: string }[]>('GET', '/api/branches', admin);
    if (branches.some((b) => b.name === SEED.branch.name)) {
      throw new AlreadySeededError(`DB đã có dữ liệu seed (chi nhánh "${SEED.branch.name}" tồn tại). Seed chỉ chạy trên DB trống: reset bằng "docker compose down -v" rồi chạy lại từ đầu.`);
    }
  });

  const accounts: CreatedAccount[] = [];
  const remember = (staff: StaffSeed, created: StaffData, branchName: string | null) =>
    accounts.push({ accountId: created.accountId, email: staff.email, fullName: staff.fullName, role: staff.role, branchName });

  await step('ADMIN tạo SUPER_MANAGER', async () => {
    remember(SEED.superManager, await createStaff(admin, SEED.superManager), null);
  });

  const sm = await step('SUPER_MANAGER đăng nhập lần đầu và đổi mật khẩu', () => firstLogin(SEED.superManager, true));

  // ─── 2. Danh mục (SUPER_MANAGER, catalog-v1 mục B) ───

  const categoryIds = new Map<string, number>();
  const vaccineTypeIds = new Map<string, number>();
  await step('Danh mục sản phẩm và loại vaccine', async () => {
    for (const name of SEED.categories) {
      const category = await call<{ categoryId: number }>('POST', '/api/product-categories', sm, { name });
      categoryIds.set(name, category.categoryId);
    }
    for (const type of SEED.vaccineTypes) {
      const created = await call<{ vaccineTypeId: number }>('POST', '/api/vaccine-types', sm, { name: type.name, species: type.species });
      vaccineTypeIds.set(type.key, created.vaccineTypeId);
    }
    detail(`${categoryIds.size} danh mục, ${vaccineTypeIds.size} loại vaccine`);
  });

  const productIds = new Map<string, number>();
  await step('Sản phẩm (hàng hóa, thuốc kê đơn, vaccine gắn loại vaccine)', async () => {
    for (const p of SEED.products) {
      const categoryId = categoryIds.get(p.category) ?? fail(`Sản phẩm ${p.sku}: danh mục "${p.category}" không có trong data.ts`);
      const vaccineTypeId = p.vaccineTypeKey === undefined ? undefined : (vaccineTypeIds.get(p.vaccineTypeKey) ?? fail(`Sản phẩm ${p.sku}: loại vaccine "${p.vaccineTypeKey}" không có`));
      const created = await call<{ productId: number }>('POST', '/api/products', sm, {
        categoryId,
        sku: p.sku,
        name: p.name,
        productType: p.productType,
        isPrescription: p.isPrescription,
        tracksExpiry: p.tracksExpiry,
        // Chỉ sản phẩm VACCINE mới gửi loại vaccine (BR-SP-07): BE từ chối loại vaccine trên sản phẩm khác.
        ...(vaccineTypeId === undefined ? {} : { vaccineTypeId }),
        unit: p.unit,
        price: p.price,
        ...(p.description === undefined ? {} : { description: p.description }),
      });
      productIds.set(p.sku, created.productId);
    }
    detail(`${productIds.size} sản phẩm`);
  });

  const serviceIds: number[] = [];
  await step('Dịch vụ (khám, tiêm, thẩm mỹ, loại chuồng) và phác đồ tiêm chủng', async () => {
    for (const s of SEED.services) {
      const created = await call<{ serviceId: number }>('POST', '/api/services', sm, {
        name: s.name,
        group: s.group,
        ...(s.medicalType === undefined ? {} : { medicalType: s.medicalType }),
        price: s.price,
        priceIsFrom: s.priceIsFrom,
        ...(s.description === undefined ? {} : { description: s.description }),
        ...(s.kennelType === undefined ? {} : { kennelType: s.kennelType }),
      });
      serviceIds.push(created.serviceId);
    }
    for (const p of SEED.protocols) {
      const vaccineTypeId = vaccineTypeIds.get(p.vaccineTypeKey) ?? fail(`Phác đồ: loại vaccine "${p.vaccineTypeKey}" không có`);
      await call('POST', '/api/vaccination-protocols', sm, {
        species: p.species,
        vaccineTypeId,
        doseNumber: p.doseNumber,
        intervalDays: p.intervalDays,
        minAgeWeeks: p.minAgeWeeks,
        requiredForBoarding: p.requiredForBoarding,
      });
    }
    detail(`${serviceIds.length} dịch vụ, ${SEED.protocols.length} dòng phác đồ`);
  });

  // ─── 3. Chi nhánh: SUPER_MANAGER tạo (DRAFT) → BRANCH_MANAGER cấu hình → SUPER_MANAGER kích hoạt ───

  const today = vnDate(options.now);
  const branch = await step('SUPER_MANAGER tạo chi nhánh (DRAFT, nhận cấp cứu ngoài giờ)', async () => {
    const b = SEED.branch;
    const created = await call<{ branchId: number; status: string }>('POST', '/api/branches', sm, {
      name: b.name,
      address: b.address,
      phone: b.phone,
      latitude: b.latitude,
      longitude: b.longitude,
      acceptsAfterHoursEmergency: b.acceptsAfterHoursEmergency,
    });
    if (created.status !== 'DRAFT') fail(`Chi nhánh mới phải ở trạng thái DRAFT, BE trả ${created.status}`);
    detail(`chi nhánh #${created.branchId} "${b.name}"`);
    return created.branchId;
  });

  const branchManager = await step('SUPER_MANAGER tạo BRANCH_MANAGER của chi nhánh (được gán vào chi nhánh DRAFT, BR-QT-03)', async () => {
    remember(SEED.branchManager, await createStaff(sm, SEED.branchManager, branch), SEED.branch.name);
    return SEED.branchManager;
  });

  const bm = await step('BRANCH_MANAGER đăng nhập lần đầu và đổi mật khẩu', () => firstLogin(branchManager));

  await step('BRANCH_MANAGER đặt giờ mở cửa, bật dịch vụ, quota mặc định (điều kiện BR-CN-01)', async () => {
    // Chi nhánh DRAFT được đặt giờ hiệu lực từ hôm nay (branch-v1 A2); đủ 7 ngày, 1 = Hai … 7 = Chủ nhật (A5).
    await call('PUT', `/api/branches/${branch}/opening-hours`, bm, { effectiveFrom: today, days: SEED.branch.openingHours });
    for (const serviceId of serviceIds) await call('PUT', `/api/branches/${branch}/services/${serviceId}`, bm, { enabled: true });
    for (const [serviceGroup, defaultQuota] of Object.entries(SEED.branch.quotaDefaults)) {
      await call('PUT', `/api/branches/${branch}/quota-defaults/${serviceGroup}`, bm, { defaultQuota });
    }
    detail(`giờ mở cửa từ ${today}, ${serviceIds.length} dịch vụ được bật, quota ${JSON.stringify(SEED.branch.quotaDefaults)}`);
  });

  await step('SUPER_MANAGER kích hoạt chi nhánh', async () => {
    const activated = await call<{ status: string }>('POST', `/api/branches/${branch}/activate`, sm);
    if (activated.status !== 'ACTIVE') fail(`Kích hoạt xong mà chi nhánh ở trạng thái ${activated.status}`);
  });

  // ─── 4. Nhân viên chi nhánh: tạo hết rồi mới lấy mật khẩu, để các thư tới trong cùng một nhịp của worker ST20 ───

  await step(`SUPER_MANAGER tạo ${SEED.branchStaff.length} nhân viên chi nhánh (lễ tân, bác sĩ, chăm sóc)`, async () => {
    for (const staff of SEED.branchStaff) remember(staff, await createStaff(sm, staff, branch), SEED.branch.name);
  });

  const staffTokens = new Map<string, string>();
  await step('Nhân viên chi nhánh đăng nhập lần đầu và đổi mật khẩu', async () => {
    for (const staff of SEED.branchStaff) staffTokens.set(staff.email, await firstLogin(staff));
  });

  // ─── 5. Kho (BRANCH_MANAGER, inventory-v1 mục B) ───

  await step('BRANCH_MANAGER thêm nhà cung cấp và nhập kho (phiếu nháp → xác nhận)', async () => {
    const supplierIds: number[] = [];
    for (const s of SEED.suppliers) {
      const created = await call<{ supplierId: number }>('POST', '/api/suppliers', bm, { name: s.name, phone: s.phone, address: s.address });
      supplierIds.push(created.supplierId);
    }
    const r = SEED.receipt;
    const supplierId = supplierIds[r.supplierIndex] ?? fail(`Phiếu nhập: không có nhà cung cấp thứ ${r.supplierIndex}`);
    const lines = r.lines.map((line) => ({
      productId: productIds.get(line.sku) ?? fail(`Phiếu nhập: sản phẩm ${line.sku} không có trong data.ts`),
      quantity: line.quantity,
      unitCost: line.unitCost,
      // Chỉ sản phẩm quản lý hạn dùng mới có số lô / hạn dùng (BR-KO-03); sản phẩm khác mà có thì BE từ chối khi xác nhận.
      ...(line.lot === undefined ? {} : { lotNumber: line.lot.number, expiryDate: addDays(today, line.lot.expiryInDays) }),
    }));
    const draft = await call<{ receiptId: number; status: string }>('POST', '/api/stock-receipts', bm, {
      supplierId,
      receiptDate: addDays(today, -r.daysAgo),
      note: r.note,
      lines,
    });
    if (draft.status !== 'DRAFT') fail(`Phiếu nhập mới phải là DRAFT, BE trả ${draft.status}`);
    const confirmed = await call<{ status: string; code: string; lines: { stockLotId: number | null }[] }>('POST', `/api/stock-receipts/${draft.receiptId}/confirm`, bm);
    if (confirmed.status !== 'CONFIRMED' || confirmed.lines.some((l) => l.stockLotId === null)) {
      fail(`Xác nhận phiếu nhập xong mà phiếu ở trạng thái ${confirmed.status} hoặc còn dòng chưa vào lô`);
    }
    detail(`${supplierIds.length} nhà cung cấp; phiếu ${confirmed.code} (${lines.length} dòng) đã xác nhận, ngày nhập ${addDays(today, -r.daysAgo)}`);
  });

  // ─── 6. Khách tại quầy và thú cưng (RECEPTIONIST, customer-v1 mục B) ───

  await step('Lễ tân tạo hồ sơ khách tại quầy và thú cưng', async () => {
    const desk = SEED.branchStaff.find((s) => s.role === 'RECEPTIONIST') ?? fail('data.ts không có RECEPTIONIST');
    const token = staffTokens.get(desk.email) ?? fail(`Không có token của ${desk.email}`);
    let pets = 0;
    for (const c of SEED.customers) {
      const created = await call<{ customer: { customerId: number }; duplicatePhoneProfiles: unknown[] }>('POST', '/api/customers', token, {
        fullName: c.fullName,
        phone: c.phone,
        ...(c.email === undefined ? {} : { email: c.email }),
      });
      for (const pet of c.pets) {
        await call('POST', `/api/customers/${created.customer.customerId}/pets`, token, pet);
        pets++;
      }
      const shared = created.duplicatePhoneProfiles.length > 0 ? ` (cảnh báo BR-KH-10: SĐT trùng ${created.duplicatePhoneProfiles.length} hồ sơ khác, không chặn)` : '';
      detail(`${c.fullName}, ${c.pets.length} thú cưng${shared}`);
    }
    detail(`${SEED.customers.length} khách, ${pets} thú cưng (cân nặng thú không seed được: chỉ chủ tài khoản, bác sĩ khi khám hoặc người nhận lưu trú mới ghi được)`);
  });

  return { accounts, devPassword };
}
