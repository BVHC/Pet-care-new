// Lõi seed dev giai đoạn 2: dựng dữ liệu demo "vận hành" (khách và thú thêm, lịch hẹn, tiếp nhận, khám, tiêm, kê đơn, thu tiền, lưu trú,
// nhật ký chăm sóc, bài viết, nội dung trang) lên DB đã seed giai đoạn 1, QUA CHÍNH HTTP API của BE (BE tự áp mọi business rule).
// Nhận AxiosInstance từ ngoài và không đụng import.meta.env, store phiên, localStorage hay mock, nên chạy được bằng vite-node (cli-phase2.ts)
// lẫn trong Vitest (test dry run).
//
// Mọi bản ghi mang NGÀY HÔM NAY: BE tạo thời điểm bằng Clock của chính nó, script không backdate được (không ghi SQL). Báo cáo cửa sổ nhiều
// tháng vì vậy sẽ thưa (xem README-phase2.md).
//
// Thứ tự gọi: mọi điều kiện kiểm TRƯỚC khi ghi bất cứ thứ gì (đăng nhập 8 nhân viên → từ chối nếu đã có dữ liệu giai đoạn 2 → kiểm giờ mở cửa
// VN → tra danh mục), rồi mới chạy các giai đoạn con (STAGES). Mỗi giai đoạn con có dấu hiệu "đã có" riêng, nên sau lỗi giữa chừng có thể
// chạy tiếp phần còn lại bằng `--only` (công cụ phục hồi, không phải đường chạy thường).
import { isAxiosError, type AxiosInstance } from 'axios';
import { DEV_PASSWORD, SEED, SEED_EMAIL_DOMAIN, type Species } from './data';
import { PHASE2, STAFF_KEYS, type PageKey, type RetailOrderSeed, type StaffKey, type VisitKey, type VisitSeed } from './data-phase2';
import type { OtpSource } from './otp';

export type StageName = 'protocols' | 'customers' | 'kennels' | 'content' | 'appointments' | 'bookings' | 'today' | 'stay' | 'feedback' | 'close-shift';

/** Thứ tự chạy chuẩn. */
export const ALL_STAGES: readonly StageName[] = ['protocols', 'customers', 'kennels', 'content', 'appointments', 'bookings', 'today', 'stay', 'feedback', 'close-shift'];
/** Mặc định chạy trọn bộ trừ hai giai đoạn con tùy chọn (`--with-feedback`, `--close-shift`). */
export const DEFAULT_STAGES: readonly StageName[] = ALL_STAGES.filter((s) => s !== 'feedback' && s !== 'close-shift');
/** Cần chi nhánh đang mở cửa lúc chạy (BR-CN-05 tiếp nhận, BR-LT-04 nhận / trả thú, BR-TG-05 mở ca thường). */
export const CLOCK_BOUND_STAGES: readonly StageName[] = ['today', 'stay'];

/** Còn ít hơn số phút này tới giờ đóng cửa của khoảng đang mở thì từ chối: luồng chính cần vài chục giây tới vài phút. */
export const DEFAULT_MARGIN_MINUTES = 10;

export interface Phase2Options {
  client: AxiosInstance;
  log: (line: string) => void;
  /** Thời điểm hiện tại; mọi ngày và giờ tính từ đây theo giờ VN (Asia/Ho_Chi_Minh), không theo múi giờ máy. */
  now: Date;
  /** Mật khẩu chung của 8 nhân viên giai đoạn 1; mặc định DEV_PASSWORD. */
  password?: string;
  /** Mặc định DEFAULT_STAGES. Luôn chạy theo thứ tự ALL_STAGES. */
  stages?: readonly StageName[];
  /** Bỏ chu trình trả thú Tom (nhận → bắt đầu trả → thu → giao). */
  skipCheckoutCycle?: boolean;
  marginMinutes?: number;
  /** Chỉ chạy các bước kiểm (đăng nhập, dấu hiệu đã có dữ liệu, giờ mở cửa, tra danh mục), không ghi gì. */
  checkOnly?: boolean;
  /** Giai đoạn con `close-shift`: số tiền mặt thực đếm. Vắng thì lấy `expectedCash` của ca, hoặc tiền mặt đã thu trong chính lần chạy này. */
  countedCash?: number;
  /** Chỉ cần khi chạy giai đoạn con `feedback`. */
  otp?: OtpSource;
}

export interface Phase2Summary {
  stages: StageName[];
  /** Từng nhóm dữ liệu đã tạo, mỗi dòng một bản ghi. */
  sections: Record<string, string[]>;
  cashCollected: number;
  /** Việc cần làm tiếp / hướng dẫn in ở cuối. */
  notes: string[];
}

/** Một bước gọi API thất bại: `message` đã gồm method, path, HTTP status, errorCode và message của BE. */
export class Phase2Error extends Error {
  constructor(
    readonly step: string,
    message: string,
    readonly status?: number,
    readonly errorCode?: string,
    /** Đã có dữ liệu được ghi vào DB trước khi lỗi. */
    readonly partial = false,
    /** Những gì đã tạo tới lúc lỗi (không dọn). */
    readonly created: Record<string, string[]> = {},
  ) {
    super(message);
    this.name = 'Phase2Error';
  }
}

/** DB đã có dữ liệu giai đoạn 2: dừng ngay, không làm gì. */
export class Phase2AlreadySeededError extends Error {
  constructor(
    message: string,
    readonly hits: string[],
  ) {
    super(message);
    this.name = 'Phase2AlreadySeededError';
  }
}

/** Ngoài giờ mở cửa (hoặc sắp đóng cửa): luồng hôm nay không dựng được, chưa ghi gì. */
export class Phase2ClosedError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'Phase2ClosedError';
  }
}

// ─── Giờ VN và giờ mở cửa ───

const VN_ZONE = 'Asia/Ho_Chi_Minh';

/** Ngày theo giờ nghiệp vụ Asia/Ho_Chi_Minh (không dùng múi giờ máy chạy), dạng yyyy-MM-dd. */
export function vnDate(now: Date): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: VN_ZONE, year: 'numeric', month: '2-digit', day: '2-digit' }).format(now);
}

/** Cộng / trừ ngày trên chuỗi yyyy-MM-dd (theo lịch UTC để không phụ thuộc múi giờ máy). */
export function addDays(isoDate: string, days: number): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
}

/** Thứ trong tuần theo ISO: 1 = Hai … 7 = Chủ nhật. */
export function isoWeekday(isoDate: string): number {
  const [y, m, d] = isoDate.split('-').map(Number);
  const day = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
  return day === 0 ? 7 : day;
}

/** Số phút kể từ 00:00 theo giờ VN. */
export function vnMinutes(now: Date): number {
  const parts = new Intl.DateTimeFormat('en-GB', { timeZone: VN_ZONE, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).formatToParts(now);
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value ?? '0');
  return get('hour') * 60 + get('minute');
}

const hhmm = (minutes: number) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
const toMinutes = (time: string) => {
  const [h, m] = time.split(':').map(Number);
  return h * 60 + m;
};
const WEEKDAY_LABEL = ['', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy', 'Chủ nhật'];

export interface OpeningVersion {
  effectiveFrom: string;
  days: { dayOfWeek: number; ranges: { open: string; close: string }[] }[];
}

export interface OpeningAssessment {
  ok: boolean;
  reason: string;
  /** Số phút còn lại tới giờ đóng của khoảng đang mở (khi đang mở). */
  minutesLeft?: number;
}

/**
 * Kiểm lúc `now` (giờ VN) chi nhánh có đang mở cửa đủ lâu để dựng luồng hôm nay không: không phải ngày nghỉ, thuộc một khoảng giờ mở cửa
 * (kể cả khi nghỉ trưa 12:00–13:30 thì KHÔNG), và còn ít nhất `marginMinutes` phút tới giờ đóng. Dùng bản giờ mở cửa hiệu lực mới nhất
 * có `effectiveFrom` không sau hôm nay (branch-v1: `GET /branches/{id}/opening-hours` trả cả bản tương lai).
 */
export function assessOpeningWindow(input: { now: Date; versions: OpeningVersion[]; holidays: string[]; marginMinutes: number }): OpeningAssessment {
  const today = vnDate(input.now);
  const minutes = vnMinutes(input.now);
  const dow = isoWeekday(today);
  const where = `${WEEKDAY_LABEL[dow]} ${today.split('-').reverse().join('/')} lúc ${hhmm(minutes)} (giờ VN)`;
  if (input.holidays.includes(today)) return { ok: false, reason: `Hôm nay (${today}) là ngày nghỉ của chi nhánh` };
  const effective = input.versions
    .filter((v) => v.effectiveFrom <= today)
    .sort((a, b) => (a.effectiveFrom < b.effectiveFrom ? 1 : -1))[0];
  if (!effective) return { ok: false, reason: `Chi nhánh chưa có giờ mở cửa hiệu lực tại ${where}` };
  const ranges = effective.days.find((d) => d.dayOfWeek === dow)?.ranges ?? [];
  if (ranges.length === 0) return { ok: false, reason: `Chi nhánh không mở cửa vào ${WEEKDAY_LABEL[dow]}` };
  const current = ranges.find((r) => toMinutes(r.open) <= minutes && minutes < toMinutes(r.close));
  const schedule = ranges.map((r) => `${r.open}–${r.close}`).join(' và ');
  if (!current) return { ok: false, reason: `Ngoài giờ mở cửa: ${where}, hôm nay chi nhánh mở ${schedule}` };
  const left = toMinutes(current.close) - minutes;
  if (left < input.marginMinutes) {
    return { ok: false, reason: `Còn ${left} phút tới giờ đóng cửa ${current.close} (${where}), không đủ thời gian dựng luồng hôm nay (cần ít nhất ${input.marginMinutes} phút)`, minutesLeft: left };
  }
  return { ok: true, reason: `Đang mở cửa (${schedule}), còn ${left} phút tới ${current.close}`, minutesLeft: left };
}

// ─── Kiểu phản hồi của BE ───

interface Envelope<T> {
  data: T;
}
interface ErrorBody {
  errorCode?: string;
  message?: string;
}
interface Page<T> {
  content: T[];
  totalElements: number;
}
interface LoginData {
  accessToken: string;
  account: { id: number; email: string; role: string; mustChangePassword: boolean };
}
interface ServiceInfo {
  serviceId: number;
  name: string;
  group: 'MEDICAL' | 'GROOMING' | 'BOARDING';
  medicalType: 'EXAM' | 'VACCINE' | null;
  isActive: boolean;
}
interface ProductInfo {
  productId: number;
  sku: string;
  name: string;
  isActive: boolean;
}
interface VaccineTypeInfo {
  vaccineTypeId: number;
  name: string;
  species: Species;
}
interface ProtocolInfo {
  protocolId: number;
  species: Species;
  vaccineTypeId: number;
  doseNumber: number;
}
interface PetInfo {
  petId: number;
  name: string;
  species: Species;
  customerId: number;
}
interface VisitData {
  visitId: number;
  code: string;
  orderId: number;
  status: string;
}
interface VaccinationOptionsData {
  protocol: { protocolId: number; doseNumber: number }[];
  suggestedProtocolId?: number | null;
  products: { productId: number; availableQuantity: number }[];
}
interface BookingData {
  bookingId: number;
  code: string;
  status: string;
}
interface KennelData {
  kennelId: number;
  code: string;
  kennelTypeId: number;
  status: string;
}
interface ShiftData {
  shiftId: number;
  status: string;
  expectedCash?: number | null;
  countedCash?: number | null;
}

class Ledger {
  readonly sections: Record<string, string[]> = {};
  cashCollected = 0;
  add(section: string, line: string): void {
    (this.sections[section] ??= []).push(line);
  }
}

const money = (amount: number) => `${amount.toLocaleString('vi-VN')}đ`;

export async function runSeedPhase2(options: Phase2Options): Promise<Phase2Summary> {
  const { client, log } = options;
  const password = options.password ?? DEV_PASSWORD;
  const margin = options.marginMinutes ?? DEFAULT_MARGIN_MINUTES;
  const selected = ALL_STAGES.filter((s) => (options.stages ?? DEFAULT_STAGES).includes(s));
  const has = (stage: StageName) => selected.includes(stage);
  const today = vnDate(options.now);
  const ledger = new Ledger();
  const notes: string[] = [];
  let stepNo = 0;
  let stepName = 'khởi động';
  let wrote = false;

  const failure = (message: string, status?: number, errorCode?: string) => new Phase2Error(stepName, message, status, errorCode, wrote, ledger.sections);
  const fail = (message: string): never => {
    throw failure(message);
  };
  const detail = (line: string) => log(`      ${line}`);

  // ─── HTTP ───

  type Actor = { token: string } | null;

  async function send(method: string, path: string, who: Actor, body?: unknown, params?: Record<string, unknown>) {
    // POST /payments/preview và đăng nhập không ghi gì; mọi lời gọi khác ngoài GET coi là đã ghi.
    if (method !== 'GET' && !path.endsWith('/payments/preview') && !path.endsWith('/auth/login')) wrote = true;
    try {
      const response = await client.request({ method, url: path, data: body, params, headers: who ? { Authorization: `Bearer ${who.token}` } : undefined });
      return { status: response.status, data: response.data as unknown };
    } catch (error) {
      if (isAxiosError(error) && error.response) return { status: error.response.status, data: error.response.data as unknown };
      const where = client.defaults.baseURL ?? '(không có baseURL)';
      const reason = isAxiosError(error) ? (error.code ?? error.message) : error instanceof Error ? error.message : String(error);
      throw failure(`${method} ${path}: không kết nối được BE tại ${where} (${reason}). BE đã chạy chưa?`);
    }
  }

  /** Gọi API, bóc envelope `{data, message, code}`; HTTP >= 400 thành Phase2Error đọc được. */
  async function call<T = void>(method: string, path: string, who: Actor, body?: unknown, params?: Record<string, unknown>): Promise<T> {
    const { status, data } = await send(method, path, who, body, params);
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
      throw error instanceof Phase2Error || error instanceof Phase2AlreadySeededError || error instanceof Phase2ClosedError
        ? error
        : failure(error instanceof Error ? error.message : String(error));
    }
  }

  // ─── Đăng nhập và tra danh mục ───

  interface Staff {
    key: StaffKey;
    email: string;
    token: string;
    accountId: number;
  }
  const ROLE_OF: Record<StaffKey, string> = {
    'ha.nguyen': 'SUPER_MANAGER',
    'hung.tran': 'BRANCH_MANAGER',
    'mai.le': 'RECEPTIONIST',
    'anh.pham': 'RECEPTIONIST',
    'khoi.vo': 'VET',
    'hang.dang': 'VET',
    'tai.bui': 'CARETAKER',
    'lan.ngo': 'CARETAKER',
  };
  const staff = {} as Record<StaffKey, Staff>;
  let branchId = 0;

  const services = new Map<string, ServiceInfo>();
  const products = new Map<string, ProductInfo>();
  let vaccineTypes: VaccineTypeInfo[] = [];
  let pets: Map<string, PetInfo> | null = null;
  let customerIds = new Map<string, number>();
  let shift: ShiftData | null = null;

  const serviceOf = (name: string) => services.get(name) ?? fail(`Danh mục không có dịch vụ "${name}" (data-phase2.ts tham chiếu theo tên; giai đoạn 1 đã chạy chưa?)`);
  const productOf = (sku: string) => products.get(sku) ?? fail(`Danh mục không có sản phẩm ${sku}`);
  const vaccineTypeOf = (name: string, species: Species) =>
    vaccineTypes.find((t) => t.name === name && t.species === species) ?? fail(`Danh mục không có loại vaccine "${name}" cho ${species}`);
  const petOf = (name: string) => pets?.get(name) ?? fail(`Chưa có thú cưng "${name}" (chạy giai đoạn con customers trước)`);
  const customerOf = (phone: string, fullName: string) => customerIds.get(`${phone}|${fullName}`) ?? fail(`Chưa có khách "${fullName}" (${phone})`);
  const unwrapVisit = (data: unknown): VisitData => ((data as { visit?: VisitData }).visit ?? data) as VisitData;

  async function ensurePets(): Promise<void> {
    if (pets) return;
    const found = new Map<string, PetInfo>();
    const ids = new Map<string, number>();
    for (const c of [...SEED.customers, ...PHASE2.customers]) {
      const list = await call<Page<{ customerId: number; fullName: string }>>('GET', '/api/customers', staff['mai.le'], undefined, { phone: c.phone, name: c.fullName });
      const hit = list.content.find((x) => x.fullName === c.fullName);
      if (!hit) continue;
      ids.set(`${c.phone}|${c.fullName}`, hit.customerId);
      const customer = await call<{ pets: { petId: number; name: string; species: Species }[] }>('GET', `/api/customers/${hit.customerId}`, staff['mai.le']);
      for (const p of customer.pets) found.set(p.name, { petId: p.petId, name: p.name, species: p.species, customerId: hit.customerId });
    }
    pets = found;
    customerIds = ids;
  }

  /** Ca thu ngân đang mở của anh.pham; chưa có thì mở ca thường (BR-TG-05: chỉ trong giờ mở cửa). */
  async function ensureShift(): Promise<ShiftData> {
    if (shift) return shift;
    const current = await call<{ open: boolean; shift?: ShiftData }>('GET', '/api/me/cashier-shift', staff['anh.pham']);
    if (current.open && current.shift) {
      shift = current.shift;
      detail(`dùng ca đang mở #${shift.shiftId} của anh.pham`);
    } else {
      shift = await call<ShiftData>('POST', '/api/cashier-shifts', staff['anh.pham'], { afterHours: false });
      ledger.add('Ca thu ngân', `ca #${shift.shiftId} của Phạm Ngọc Anh, ca thường, đang ${shift.status}`);
      detail(`anh.pham mở ca #${shift.shiftId}`);
    }
    return shift;
  }

  async function login(key: StaffKey): Promise<Staff> {
    const email = `${key}@${SEED_EMAIL_DOMAIN}`;
    try {
      const data = await call<LoginData>('POST', '/api/auth/login', null, { email, password });
      if (data.account.role !== ROLE_OF[key]) fail(`${email} có role ${data.account.role}, cần ${ROLE_OF[key]}`);
      if (data.account.mustChangePassword) fail(`${email} còn mustChangePassword = true (BR-TK-17); seed giai đoạn 1 chưa đổi mật khẩu xong?`);
      return { key, email, token: data.accessToken, accountId: data.account.id };
    } catch (error) {
      if (error instanceof Phase2Error && error.status !== undefined) {
        throw failure(`${error.message}. Dữ liệu nền (seed giai đoạn 1, README.md) đã có chưa?`, error.status, error.errorCode);
      }
      throw error;
    }
  }

  // ─── Dấu hiệu "đã có dữ liệu giai đoạn 2" (từ chối chạy) ───

  async function findPhase2Data(): Promise<string[]> {
    const hits: string[] = [];
    const total = async (path: string, who: Actor, params?: Record<string, unknown>) =>
      (await call<Page<unknown>>('GET', path, who, undefined, { size: 1, ...params })).totalElements;
    if (has('customers')) {
      for (const c of PHASE2.customers) {
        const list = await call<Page<{ fullName: string }>>('GET', '/api/customers', staff['mai.le'], undefined, { phone: c.phone, name: c.fullName });
        if (list.content.some((x) => x.fullName === c.fullName)) hits.push(`khách "${c.fullName}" (SĐT ${c.phone}) đã có`);
      }
    }
    if (has('kennels')) {
      const kennels = await call<unknown[]>('GET', '/api/kennels', staff['hung.tran']);
      if (kennels.length > 0) hits.push(`chi nhánh đã có ${kennels.length} chuồng`);
    }
    if (has('content')) {
      const categories = await call<unknown[]>('GET', '/api/article-categories', staff['ha.nguyen']);
      if (categories.length > 0) hits.push(`đã có ${categories.length} chuyên mục bài viết`);
      const articles = await total('/api/articles', staff['ha.nguyen']);
      if (articles > 0) hits.push(`đã có ${articles} bài viết`);
    }
    if (has('appointments')) {
      const n = await total('/api/appointments', staff['mai.le']);
      if (n > 0) hits.push(`chi nhánh đã có ${n} lịch hẹn`);
    }
    if (has('bookings')) {
      const n = await total('/api/boarding-bookings', staff['mai.le']);
      if (n > 0) hits.push(`chi nhánh đã có ${n} đặt chỗ lưu trú`);
    }
    if (has('stay')) {
      for (const status of ['CHECKED_IN', 'OVERDUE', 'CHECKED_OUT']) {
        const n = await total('/api/boarding-bookings', staff['mai.le'], { status });
        if (n > 0) hits.push(`đã có ${n} lượt lưu trú ở trạng thái ${status}`);
      }
    }
    if (has('today')) {
      const orders = await total('/api/orders', staff['mai.le']);
      if (orders > 0) hits.push(`chi nhánh đã có ${orders} Order`);
      const shifts = await total('/api/cashier-shifts', staff['hung.tran']);
      if (shifts > 0) hits.push(`chi nhánh đã có ${shifts} ca thu ngân`);
    }
    if (has('feedback')) {
      const n = await total('/api/feedbacks', staff['ha.nguyen']);
      if (n > 0) hits.push(`đã có ${n} feedback`);
    }
    return hits;
  }

  // ─── Kiểm trước khi ghi ───

  await step('Đăng nhập 8 nhân viên của dữ liệu nền (giai đoạn 1)', async () => {
    for (const key of STAFF_KEYS) staff[key] = await login(key);
    const me = await call<{ staffProfile: { branchId: number | null } }>('GET', '/api/me', staff['hung.tran']);
    branchId = me.staffProfile.branchId ?? fail('hung.tran (BRANCH_MANAGER) không thuộc chi nhánh nào');
    detail(`${STAFF_KEYS.length} tài khoản đăng nhập được, chi nhánh #${branchId}; giai đoạn con sẽ chạy: ${selected.join(', ')}`);
  });

  await step('Kiểm tra DB chưa có dữ liệu giai đoạn 2', async () => {
    const hits = await findPhase2Data();
    if (hits.length > 0) {
      throw new Phase2AlreadySeededError(
        `DB đã có dữ liệu giai đoạn 2 (${hits.join('; ')}). Seed giai đoạn 2 chỉ chạy một lần trên DB vừa seed nền: reset DB, chạy BE, tạo ADMIN, seed nền rồi chạy lại (README-phase2.md mục "Dựng lại").`,
        hits,
      );
    }
    detail('chưa có khách, chuồng, bài viết, lịch hẹn, đặt chỗ, Order, ca thu ngân của giai đoạn 2');
  });

  if (selected.some((s) => CLOCK_BOUND_STAGES.includes(s))) {
    await step('Kiểm tra giờ mở cửa của chi nhánh (giờ VN)', async () => {
      const versions = await call<OpeningVersion[]>('GET', `/api/branches/${branchId}/opening-hours`, staff['hung.tran']);
      const holidays = await call<{ holidayDate: string }[]>('GET', `/api/branches/${branchId}/holidays`, staff['hung.tran'], undefined, { from: today, to: today });
      const verdict = assessOpeningWindow({ now: options.now, versions, holidays: holidays.map((h) => h.holidayDate), marginMinutes: margin });
      if (!verdict.ok) {
        throw new Phase2ClosedError(
          `${verdict.reason}. Luồng hôm nay (tiếp nhận, khám, thu tiền, nhận thú lưu trú) chỉ dựng được trong giờ mở cửa nên chưa ghi gì: chạy lại trong giờ mở cửa. ` +
            'Muốn dựng riêng phần không phụ thuộc giờ (khách, chuồng, bài viết, lịch hẹn, đặt chỗ ngày mai) thì chạy với --only=protocols,customers,kennels,content,appointments,bookings.',
        );
      }
      detail(verdict.reason);
    });
  }

  await step('Tra danh mục (dịch vụ, sản phẩm, loại vaccine) và thú cưng cần dùng', async () => {
    const serviceList = await call<ServiceInfo[]>('GET', '/api/services', staff['mai.le']);
    for (const s of serviceList) if (s.isActive) services.set(s.name, s);
    const productPage = await call<Page<ProductInfo>>('GET', '/api/products', staff['mai.le'], undefined, { size: 100 });
    for (const p of productPage.content) if (p.isActive) products.set(p.sku, p);
    vaccineTypes = await call<VaccineTypeInfo[]>('GET', '/api/vaccine-types', staff['mai.le']);

    // Mọi tên mà các giai đoạn con đã chọn sẽ dùng phải có sẵn: thiếu thì dừng TRƯỚC khi ghi.
    if (has('protocols')) for (const p of PHASE2.catProtocols) vaccineTypeOf(p.vaccineTypeName, p.species);
    if (has('kennels')) for (const k of PHASE2.kennels) serviceOf(k.kennelType);
    if (has('appointments')) for (const a of PHASE2.appointments) serviceOf(a.service);
    if (has('bookings')) for (const b of PHASE2.futureBookings) serviceOf(b.kennelType);
    if (has('today')) {
      for (const v of PHASE2.visits) {
        serviceOf(v.service);
        if (v.vaccine) {
          productOf(v.vaccine.sku);
          vaccineTypeOf(v.vaccine.typeName, v.vaccine.species);
        }
        if (v.prescription) productOf(v.prescription.sku);
      }
      for (const r of PHASE2.retailOrders) for (const l of r.lines) productOf(l.sku);
    }
    if (has('stay')) {
      serviceOf(PHASE2.stay.kennelType);
      if (!options.skipCheckoutCycle) serviceOf(PHASE2.checkoutCycle.kennelType);
    }

    if (!has('customers')) {
      await ensurePets();
      const need = new Set<string>();
      if (has('appointments')) PHASE2.appointments.forEach((a) => need.add(a.pet));
      if (has('bookings')) PHASE2.futureBookings.forEach((b) => need.add(b.pet));
      if (has('today')) {
        PHASE2.visits.forEach((v) => need.add(v.pet));
        PHASE2.retailOrders.forEach((r) => customerOf(r.customerPhone, r.customerName));
      }
      if (has('stay')) {
        need.add(PHASE2.stay.pet);
        if (!options.skipCheckoutCycle) need.add(PHASE2.checkoutCycle.pet);
      }
      for (const name of need) petOf(name);
    }
    detail(`${services.size} dịch vụ, ${products.size} sản phẩm, ${vaccineTypes.length} loại vaccine`);
  });

  if (options.checkOnly) {
    notes.push('Chế độ --check: mọi điều kiện đạt, CHƯA ghi gì. Bỏ cờ --check để chạy thật.');
    return { stages: [...selected], sections: ledger.sections, cashCollected: 0, notes };
  }

  // ─── Các giai đoạn con ───

  if (has('protocols')) {
    await step('SUPER_MANAGER bổ sung phác đồ tiêm chủng cho mèo (giai đoạn 1 chỉ có phác đồ chó)', async () => {
      const existing = await call<ProtocolInfo[]>('GET', '/api/vaccination-protocols', staff['ha.nguyen']);
      let added = 0;
      for (const p of PHASE2.catProtocols) {
        const type = vaccineTypeOf(p.vaccineTypeName, p.species);
        if (existing.some((e) => e.species === p.species && e.vaccineTypeId === type.vaccineTypeId && e.doseNumber === p.doseNumber)) {
          detail(`đã có phác đồ ${p.species} ${p.vaccineTypeName} mũi ${p.doseNumber}, bỏ qua`);
          continue;
        }
        await call('POST', '/api/vaccination-protocols', staff['ha.nguyen'], {
          species: p.species,
          vaccineTypeId: type.vaccineTypeId,
          doseNumber: p.doseNumber,
          intervalDays: p.intervalDays,
          minAgeWeeks: p.minAgeWeeks,
          requiredForBoarding: p.requiredForBoarding,
        });
        ledger.add('Phác đồ mèo', `${p.vaccineTypeName} mũi ${p.doseNumber} (cách ${p.intervalDays} ngày, từ ${p.minAgeWeeks} tuần tuổi)`);
        added++;
      }
      detail(`${added} dòng phác đồ mèo mới`);
    });
  }

  if (has('customers')) {
    await step('Lễ tân tạo thêm khách tại quầy và thú cưng', async () => {
      let petCount = 0;
      for (const c of PHASE2.customers) {
        const created = await call<{ customer: { customerId: number } }>('POST', '/api/customers', staff['mai.le'], {
          fullName: c.fullName,
          phone: c.phone,
          ...(c.email === undefined ? {} : { email: c.email }),
        });
        const names: string[] = [];
        for (const pet of c.pets) {
          await call('POST', `/api/customers/${created.customer.customerId}/pets`, staff['mai.le'], pet);
          names.push(`${pet.name} (${pet.species === 'DOG' ? 'chó' : 'mèo'})`);
          petCount++;
        }
        ledger.add('Khách và thú', `${c.fullName} #${created.customer.customerId}${c.email ? '' : ' (không email)'}: ${names.join(', ')}`);
      }
      pets = null;
      await ensurePets();
      detail(`${PHASE2.customers.length} khách, ${petCount} thú cưng`);
    });
  }

  if (has('kennels')) {
    await step('BRANCH_MANAGER tạo chuồng lưu trú, đưa một chuồng sang bảo trì', async () => {
      const ids = new Map<string, number>();
      for (const k of PHASE2.kennels) {
        const kennel = await call<KennelData>('POST', '/api/kennels', staff['hung.tran'], {
          kennelTypeId: serviceOf(k.kennelType).serviceId,
          code: k.code,
          ...(k.note === undefined ? {} : { note: k.note }),
        });
        ids.set(k.code, kennel.kennelId);
        ledger.add('Chuồng', `${k.code} (${k.kennelType})`);
      }
      const maintenanceId = ids.get(PHASE2.maintenanceKennel) ?? fail(`Chuồng bảo trì ${PHASE2.maintenanceKennel} không có trong danh sách chuồng`);
      await call('POST', `/api/kennels/${maintenanceId}/start-maintenance`, staff['hung.tran']);
      ledger.add('Chuồng', `${PHASE2.maintenanceKennel} chuyển sang bảo trì`);
      detail(`${ids.size} chuồng, ${PHASE2.maintenanceKennel} đang bảo trì`);
    });
  }

  if (has('content')) {
    await step('SUPER_MANAGER soạn nội dung 4 trang tĩnh, chuyên mục và bài viết', async () => {
      const sm = staff['ha.nguyen'];
      for (const key of Object.keys(PHASE2.content.pages) as PageKey[]) {
        await call('PUT', `/api/page-contents/${key}`, sm, { content: PHASE2.content.pages[key] });
        ledger.add('Nội dung trang', key);
      }
      const categoryIds = new Map<string, number>();
      for (const c of PHASE2.content.categories) {
        const created = await call<{ categoryId: number }>('POST', '/api/article-categories', sm, { name: c.name, slug: c.slug });
        categoryIds.set(c.key, created.categoryId);
        ledger.add('Chuyên mục', `${c.name} (/${c.slug})`);
      }
      let published = 0;
      for (const a of PHASE2.content.articles) {
        const categoryId = categoryIds.get(a.category) ?? fail(`Bài "${a.title}": chuyên mục "${a.category}" không có`);
        const created = await call<{ articleId: number; status: string }>('POST', '/api/articles', sm, {
          categoryId,
          title: a.title,
          slug: a.slug,
          summary: a.summary,
          content: a.content,
          authorDisplayName: a.authorDisplayName,
        });
        if (a.publish) {
          await call('POST', `/api/articles/${created.articleId}/publish`, sm);
          published++;
        }
        ledger.add('Bài viết', `${a.publish ? 'ĐÃ XUẤT BẢN' : 'NHÁP'}: ${a.title}`);
      }
      detail(`${Object.keys(PHASE2.content.pages).length} trang, ${categoryIds.size} chuyên mục, ${PHASE2.content.articles.length} bài (${published} đã xuất bản)`);
    });
  }

  if (has('appointments')) {
    await step('Lễ tân đặt hộ lịch hẹn cho các ngày tới (khám, tiêm, thẩm mỹ)', async () => {
      for (const a of PHASE2.appointments) {
        const pet = petOf(a.pet);
        const service = serviceOf(a.service);
        let booked: { code: string; slotDate: string; slotStart: string } | null = null;
        // Gặp ngày nghỉ / hết khung thì lùi sang ngày sau (tối đa 7 ngày).
        for (let offset = a.inDays; offset <= a.inDays + 7 && !booked; offset++) {
          const slotDate = addDays(today, offset);
          const slots = await call<{ slotStart: string; status: string }[]>('GET', `/api/branches/${branchId}/available-slots`, staff['mai.le'], undefined, {
            serviceId: service.serviceId,
            date: slotDate,
          });
          const open = slots.filter((s) => s.status === 'AVAILABLE').map((s) => s.slotStart.slice(0, 5)).sort();
          const slotStart = open.find((t) => t >= a.preferredStart) ?? open[open.length - 1];
          if (slotStart === undefined) continue;
          const created = await call<{ code: string }>('POST', '/api/appointments', staff['mai.le'], {
            petId: pet.petId,
            branchId,
            serviceId: service.serviceId,
            slotDate,
            slotStart,
            ...(a.note === undefined ? {} : { note: a.note }),
          });
          booked = { code: created.code, slotDate, slotStart };
        }
        if (!booked) fail(`Không tìm được khung trống cho ${a.pet} (${a.service}) trong 8 ngày từ ngày +${a.inDays}`);
        ledger.add('Lịch hẹn', `${booked?.code}: ${a.pet} - ${a.service}, ${booked?.slotDate} ${booked?.slotStart} (BOOKED)`);
      }
      detail(`${PHASE2.appointments.length} lịch hẹn BOOKED`);
    });
  }

  if (has('bookings')) {
    await step('Lễ tân đặt chỗ lưu trú cho các ngày tới', async () => {
      for (const b of PHASE2.futureBookings) {
        const result = await call<{ booking: BookingData; vaccineWarnings: { vaccineTypeName: string }[] }>('POST', '/api/boarding-bookings', staff['mai.le'], {
          petId: petOf(b.pet).petId,
          branchId,
          kennelTypeId: serviceOf(b.kennelType).serviceId,
          checkInDate: addDays(today, b.checkInInDays),
          checkOutDate: addDays(today, b.checkOutInDays),
        });
        const warnings = result.vaccineWarnings.length > 0 ? `; cảnh báo thiếu mũi: ${result.vaccineWarnings.map((w) => w.vaccineTypeName).join(', ')}` : '';
        ledger.add('Đặt chỗ lưu trú', `${result.booking.code}: ${b.pet} (${b.kennelType}) ${addDays(today, b.checkInInDays)} → ${addDays(today, b.checkOutInDays)} ${result.booking.status}${warnings}`);
        detail(`${b.pet}: ${result.booking.code}${warnings}`);
      }
    });
  }

  if (has('today')) {
    interface Handled {
      seed: VisitSeed;
      visit: VisitData;
    }
    const handled = new Map<VisitKey, Handled>();
    const orderIds = new Map<VisitKey | RetailOrderSeed['key'], number>();

    await step(`Lễ tân tiếp nhận ${PHASE2.visits.length} lượt vãng lai`, async () => {
      for (const v of PHASE2.visits) {
        const data = await call<unknown>('POST', '/api/visits', staff['mai.le'], { petId: petOf(v.pet).petId, serviceId: serviceOf(v.service).serviceId, isEmergency: false });
        const visit = unwrapVisit(data);
        handled.set(v.key, { seed: v, visit });
        orderIds.set(v.key, visit.orderId);
        detail(`${visit.code}: ${v.pet} - ${v.service} (Order #${visit.orderId})`);
      }
    });

    await step('Lễ tân gán bác sĩ / nhân viên chăm sóc cho từng lượt', async () => {
      for (const { seed, visit } of handled.values()) {
        if (seed.assignee === null) {
          detail(`${visit.code}: ${seed.pet} để chưa gán`);
          continue;
        }
        await call('POST', `/api/visits/${visit.visitId}/assign`, staff['mai.le'], { assigneeId: staff[seed.assignee].accountId });
        detail(`${visit.code}: ${seed.pet} → ${seed.assignee}`);
      }
    });

    await step('Bác sĩ / nhân viên chăm sóc xử lý lượt: gọi, cân, bệnh án, tiêm (trừ kho FEFO), kê đơn, hoàn tất', async () => {
      for (const { seed, visit } of handled.values()) {
        const who = seed.assignee === null ? null : staff[seed.assignee];
        let status = 'WAITING';
        if (seed.stopAt !== 'WAITING' && who) {
          await call('POST', `/api/visits/${visit.visitId}/call`, who);
          status = 'IN_PROGRESS';
          if (seed.weightKg !== undefined) await call('POST', `/api/visits/${visit.visitId}/weight`, who, { weightKg: seed.weightKg });
          if (seed.record) {
            await call('PUT', `/api/visits/${visit.visitId}/medical-record`, who, {
              examination: seed.record.examination,
              diagnosis: seed.record.diagnosis,
              treatmentPlan: seed.record.treatmentPlan,
              ...(seed.record.internalNote === undefined ? {} : { internalNote: seed.record.internalNote }),
              ...(seed.record.followUpInDays === undefined ? {} : { followUpDate: addDays(today, seed.record.followUpInDays) }),
            });
          }
          if (seed.vaccine) {
            const type = vaccineTypeOf(seed.vaccine.typeName, seed.vaccine.species);
            const options = await call<VaccinationOptionsData>('GET', `/api/visits/${visit.visitId}/vaccination-options`, who, undefined, { vaccineTypeId: type.vaccineTypeId });
            const protocolId = options.suggestedProtocolId ?? options.protocol[0]?.protocolId ?? fail(`${seed.pet}: loại vaccine ${type.name} (${type.species}) chưa có phác đồ`);
            const wanted = productOf(seed.vaccine.sku).productId;
            const product = options.products.find((p) => p.productId === wanted && p.availableQuantity > 0) ?? fail(`${seed.pet}: ${seed.vaccine.sku} không còn tồn khả dụng cho loại vaccine ${type.name}`);
            const result = await call<{ vaccination: { doseNumber: number; nextDueDate: string }; warnings?: string[] }>(
              'POST',
              `/api/visits/${visit.visitId}/vaccinations`,
              who,
              { vaccineTypeId: type.vaccineTypeId, protocolId, productId: product.productId },
            );
            const v = result.vaccination;
            detail(`${seed.pet}: tiêm ${type.name} mũi ${v.doseNumber}, hẹn mũi sau ${v.nextDueDate}${result.warnings?.length ? ` (cảnh báo: ${result.warnings.join('; ')})` : ''}`);
          }
          if (seed.prescription) {
            await call('POST', `/api/visits/${visit.visitId}/prescriptions`, who, {
              productId: productOf(seed.prescription.sku).productId,
              quantity: seed.prescription.quantity,
              dosageInstructions: seed.prescription.dosageInstructions,
            });
          }
          if (seed.stopAt === 'COMPLETED') {
            await call('POST', `/api/visits/${visit.visitId}/complete`, who);
            status = 'COMPLETED';
          }
        }
        const followUp = seed.record?.followUpInDays === undefined ? '' : `, hẹn tái khám ${addDays(today, seed.record.followUpInDays)}`;
        ledger.add('Lượt khám hôm nay', `${visit.code}: ${seed.pet} - ${seed.service} - ${status}${followUp}${who ? ` (${seed.assignee})` : ' (chưa gán)'}`);
        detail(`${visit.code}: ${seed.pet} → ${status}`);
      }
    });

    await step('Lễ tân bán lẻ hàng hóa (Order bán lẻ chốt sang chờ thu)', async () => {
      for (const r of PHASE2.retailOrders) {
        const order = await call<{ orderId: number; code: string }>('POST', '/api/orders', staff['mai.le'], { customerId: customerOf(r.customerPhone, r.customerName) });
        for (const line of r.lines) {
          const added = await call<{ stockWarning?: { requested: number; available: number } | null }>('POST', `/api/orders/${order.orderId}/lines`, staff['mai.le'], {
            lineType: 'GOODS',
            productId: productOf(line.sku).productId,
            quantity: line.quantity,
          });
          if (added.stockWarning) detail(`${order.code}: cảnh báo thiếu tồn ${line.sku} (cần ${added.stockWarning.requested}, còn ${added.stockWarning.available})`);
        }
        await call('POST', `/api/orders/${order.orderId}/close`, staff['mai.le']);
        orderIds.set(r.key, order.orderId);
        ledger.add('Order bán lẻ', `${order.code}: ${r.customerName} - ${r.lines.map((l) => `${l.sku} x${l.quantity}`).join(', ')} (chờ thu)`);
        detail(`${order.code}: ${r.customerName}`);
      }
    });

    await step('Thu ngân mở ca và thu tiền (tiền mặt, chuyển khoản, thu gộp); để vài Order ở "Chờ thu"', async () => {
      const cashier = staff['anh.pham'];
      const open = await ensureShift();
      for (const p of PHASE2.payments) {
        const ids = p.orders.map((key) => orderIds.get(key) ?? fail(`Phiếu thu tham chiếu Order "${key}" chưa có`));
        const preview = await call<{ totalAmount: number; shortages: { productName: string; requested: number; available: number }[] }>('POST', '/api/payments/preview', cashier, { orderIds: ids });
        if (preview.shortages.length > 0) fail(`Thu ${p.orders.join(' + ')}: thiếu tồn ${preview.shortages.map((s) => `${s.productName} (cần ${s.requested}, còn ${s.available})`).join(', ')}`);
        const payment = await call<{ paymentId: number; code: string; amount: number }>('POST', '/api/payments', cashier, { orderIds: ids, method: p.method, amount: preview.totalAmount });
        if (p.method === 'CASH') ledger.cashCollected += payment.amount;
        ledger.add('Phiếu thu', `${payment.code}: ${money(payment.amount)} ${p.method === 'CASH' ? 'tiền mặt' : 'chuyển khoản'} - ${p.orders.join(' + ')}`);
        detail(`${payment.code}: ${money(payment.amount)} (${p.method}) cho ${ids.length} Order`);
      }
      const paidKeys = new Set<string>(PHASE2.payments.flatMap((p) => p.orders));
      const pending = [...orderIds.keys()].filter((k) => !paidKeys.has(k) && (handled.get(k as VisitKey)?.seed.stopAt ?? 'COMPLETED') === 'COMPLETED');
      detail(`ca #${open.shiftId} vẫn đang mở; Order chờ thu: ${pending.join(', ')}`);
    });

    notes.push('Chờ thu: lượt khám của Lu và Order bán lẻ của chị Trang (đăng nhập anh.pham hoặc mai.le, mục Thu tiền).');
    notes.push('Hàng đợi: Nâu đang khám (khoi.vo đã gọi), Kem còn chờ và chưa gán (mai.le gán bác sĩ ở màn Tiếp nhận).');
  }

  if (has('stay')) {
    interface StayPlan {
      pet: string;
      kennelType: string;
      kennelCode: string;
      nights: number;
      weightKg: number;
      healthCondition: string;
      belongings?: string;
      dietInstructions?: string;
      emergencyPhone: string;
    }

    /** Đặt chỗ nhận hôm nay → kiểm điều kiện nhận → nhận thú vào chuồng chỉ định. */
    const bookAndCheckIn = async (plan: StayPlan): Promise<BookingData> => {
      const desk = staff['mai.le'];
      const result = await call<{ booking: BookingData }>('POST', '/api/boarding-bookings', desk, {
        petId: petOf(plan.pet).petId,
        branchId,
        kennelTypeId: serviceOf(plan.kennelType).serviceId,
        checkInDate: today,
        checkOutDate: addDays(today, plan.nights),
      });
      const booking = result.booking;
      const readiness = await call<{ canCheckIn: boolean; vaccineGaps: { vaccineTypeName: string }[]; availableKennels: KennelData[]; withinOpeningHours: boolean }>(
        'GET',
        `/api/boarding-bookings/${booking.bookingId}/check-in-readiness`,
        desk,
      );
      if (!readiness.canCheckIn) {
        fail(
          `${plan.pet} chưa nhận được (${booking.code}): ` +
            `${readiness.vaccineGaps.length ? `thiếu mũi ${readiness.vaccineGaps.map((g) => g.vaccineTypeName).join(', ')}; ` : ''}` +
            `${readiness.availableKennels.length ? '' : 'không còn chuồng trống đúng loại; '}` +
            `${readiness.withinOpeningHours ? '' : 'ngoài giờ mở cửa'}`,
        );
      }
      const kennel = readiness.availableKennels.find((k) => k.code === plan.kennelCode) ?? fail(`Chuồng ${plan.kennelCode} không còn trống (đang ${readiness.availableKennels.map((k) => k.code).join(', ') || 'không có chuồng nào'})`);
      await call('POST', `/api/boarding-bookings/${booking.bookingId}/check-in`, desk, {
        kennelId: kennel.kennelId,
        weightKg: plan.weightKg,
        healthCondition: plan.healthCondition,
        ...(plan.belongings === undefined ? {} : { belongings: plan.belongings }),
        ...(plan.dietInstructions === undefined ? {} : { dietInstructions: plan.dietInstructions }),
        emergencyPhone: plan.emergencyPhone,
      });
      return booking;
    };

    await step(`Lễ tân nhận ${PHASE2.stay.pet} vào ${PHASE2.stay.kennelCode} (đang lưu trú ${PHASE2.stay.nights} đêm) và nhân viên ghi nhật ký chăm sóc`, async () => {
      const booking = await bookAndCheckIn(PHASE2.stay);
      for (const entry of PHASE2.careLogs) {
        const careLog = await call<{ careLogId: number }>('POST', `/api/boarding-bookings/${booking.bookingId}/care-logs`, staff[entry.by], {
          eating: entry.eating,
          drinking: entry.drinking,
          hygiene: entry.hygiene,
          activity: entry.activity,
          note: entry.note,
          photoUrls: [],
          isAbnormal: entry.isAbnormal,
        });
        if (entry.addendum) await call('POST', `/api/care-logs/${careLog.careLogId}/addenda`, staff[entry.by], { content: entry.addendum });
        ledger.add('Nhật ký chăm sóc', `${booking.code} (${PHASE2.stay.pet}) bởi ${entry.by}${entry.isAbnormal ? ' - ĐÁNH DẤU BẤT THƯỜNG' : ''}${entry.addendum ? ' (+1 bản bổ sung)' : ''}`);
      }
      ledger.add('Đặt chỗ lưu trú', `${booking.code}: ${PHASE2.stay.pet} (${PHASE2.stay.kennelType}, ${PHASE2.stay.kennelCode}) ${today} → ${addDays(today, PHASE2.stay.nights)} CHECKED_IN`);
      const abnormal = PHASE2.careLogs.filter((e) => e.isAbnormal).length;
      const addenda = PHASE2.careLogs.filter((e) => e.addendum).length;
      detail(`${booking.code}: ${PHASE2.stay.pet} đang lưu trú, ${PHASE2.careLogs.length} mục nhật ký (${abnormal} bất thường, ${addenda} bản bổ sung)`);
    });

    if (!options.skipCheckoutCycle) {
      await step(`Chu trình trả thú: nhận ${PHASE2.checkoutCycle.pet} → bắt đầu trả → thu Order lưu trú → giao thú`, async () => {
        const cycle = PHASE2.checkoutCycle;
        const method = cycle.method as 'CASH' | 'TRANSFER';
        const booking = await bookAndCheckIn(cycle);
        const started = await call<{ orderId: number; nights: number; amount: number }>('POST', `/api/boarding-bookings/${booking.bookingId}/start-checkout`, staff['mai.le']);
        await ensureShift();
        const cashier = staff['anh.pham'];
        const preview = await call<{ totalAmount: number }>('POST', '/api/payments/preview', cashier, { orderIds: [started.orderId] });
        const payment = await call<{ code: string; amount: number }>('POST', '/api/payments', cashier, { orderIds: [started.orderId], method, amount: preview.totalAmount });
        if (method === 'CASH') ledger.cashCollected += payment.amount;
        await call('POST', `/api/boarding-bookings/${booking.bookingId}/hand-over`, staff['mai.le']);
        ledger.add('Phiếu thu', `${payment.code}: ${money(payment.amount)} ${method === 'CASH' ? 'tiền mặt' : 'chuyển khoản'} - Order lưu trú ${booking.code} (${started.nights} đêm)`);
        ledger.add('Đặt chỗ lưu trú', `${booking.code}: ${cycle.pet} (${cycle.kennelType}, ${cycle.kennelCode}) ${today} CHECKED_OUT (đã trả thú, Order lưu trú ĐÃ THU trước khi giao)`);
        detail(`${booking.code}: ${started.nights} đêm = ${money(started.amount)}, thu ${payment.code}, đã giao thú`);
      });
    }
    notes.push(`Đang lưu trú: ${PHASE2.stay.pet} (${PHASE2.stay.kennelCode}, ${PHASE2.careLogs.length} mục nhật ký, có 1 mục đánh dấu bất thường nên khách và lễ tân nhận thông báo).`);
  }

  if (has('feedback')) {
    await step('Hai khách đăng ký tài khoản (OTP qua Mailpit), gửi feedback; BRANCH_MANAGER xử lý một feedback', async () => {
      const otp = options.otp ?? fail('Giai đoạn con feedback cần nguồn OTP (Mailpit)');
      const pass = PHASE2.feedback.password;
      for (const f of PHASE2.feedback.customers) {
        await call('POST', '/api/auth/register', null, { email: f.email, password: pass, fullName: f.fullName, phone: f.phone, isAdult: true, termsAccepted: true });
        const code = await otp.waitForOtp(f.email);
        const verified = await call<{ linkDecisionPending: boolean }>('POST', '/api/auth/register/verify', null, { email: f.email, code });
        if (verified.linkDecisionPending) fail(`${f.email}: SĐT ${f.phone} trùng hồ sơ tại quầy nên tài khoản chờ quyết định liên kết (BR-TK-19), không gửi feedback được`);
        const session = await call<LoginData>('POST', '/api/auth/login', null, { email: f.email, password: pass });
        const customer = { token: session.accessToken };
        const sent = await call<{ feedbackId: number }>('POST', '/api/me/feedbacks', customer, {
          topic: f.topic,
          ...(f.topic === 'BRANCH_SERVICE' ? { branchId } : {}),
          ...(f.rating === undefined ? {} : { rating: f.rating }),
          content: f.content,
        });
        ledger.add('Feedback', `#${sent.feedbackId} của ${f.fullName} (${f.email}, mật khẩu ${pass}): ${f.topic}${f.rating ? `, ${f.rating} sao` : ''}`);
        detail(`${f.fullName}: feedback #${sent.feedbackId}`);
      }
    });
  }

  if (has('close-shift')) {
    await step('Thu ngân chốt ca (đếm khớp tiền mặt), BRANCH_MANAGER đối soát', async () => {
      const cashier = staff['anh.pham'];
      const current = await call<{ open: boolean; shift?: ShiftData }>('GET', '/api/me/cashier-shift', cashier);
      if (!current.open || !current.shift) fail('anh.pham không có ca nào đang mở để chốt');
      const open = current.shift as ShiftData;
      const detailed = await call<ShiftData>('GET', `/api/cashier-shifts/${open.shiftId}`, cashier);
      const counted = options.countedCash ?? detailed.expectedCash ?? (ledger.cashCollected > 0 ? ledger.cashCollected : fail('Không xác định được tiền mặt thực đếm của ca (BE chưa trả expectedCash, lần chạy này chưa thu tiền mặt): truyền --counted-cash=<đồng>'));
      const closed = await call<ShiftData>('POST', `/api/cashier-shifts/${open.shiftId}/close`, cashier, { countedCash: counted });
      const reconciled = await call<ShiftData>('POST', `/api/cashier-shifts/${open.shiftId}/reconcile`, staff['hung.tran'], { note: 'Đối soát cuối ngày: tiền mặt thực đếm khớp với phiếu thu.' });
      ledger.add('Ca thu ngân', `ca #${open.shiftId}: ${closed.status} → ${reconciled.status}, tiền mặt thực đếm ${money(counted)}`);
      detail(`ca #${open.shiftId} đã ${reconciled.status}`);
    });
  }

  if (has('today')) {
    notes.push(
      'Care Task tái khám (Miu, khách không email): job ST04 FollowUpReminderJob chạy phút 40 hằng giờ 07-20h; muốn thấy ngay thì khởi động BE với FOLLOW_UP_REMINDER_CRON="30 * * * * *". Kiểm: đăng nhập mai.le, Care Task (GET /api/care-tasks).',
    );
  }

  return { stages: [...selected], sections: ledger.sections, cashCollected: ledger.cashCollected, notes };
}
