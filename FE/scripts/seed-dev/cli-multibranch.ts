// Seed dev đa chi nhánh: làm giàu chi nhánh 1 (PetCare Tây Hồ) và dựng thêm 2 chi nhánh ACTIVE mới
// (PetCare Cầu Giấy, PetCare Hai Bà Trưng) qua HTTP API của BE. Chạy lại được (idempotent).
//   cd FE && SEED_API_URL=http://localhost:8085 SEED_MAILPIT_URL=http://localhost:8025 npx vite-node scripts/seed-dev/cli-multibranch.ts
import axios, { isAxiosError } from 'axios';
import { DEV_PASSWORD } from './data';
import { MailpitTempPasswordSource } from './mailbox';

const apiUrl = process.env.SEED_API_URL || 'http://localhost:8085';
const mailpitUrl = process.env.SEED_MAILPIT_URL || 'http://localhost:8025';
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;
const client = axios.create({ baseURL: apiUrl, timeout: 60_000, headers: { 'Content-Type': 'application/json' } });

const vnToday = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
const addDays = (iso: string, n: number) => {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d + n)).toISOString().slice(0, 10);
};
const mondayOf = (iso: string) => addDays(iso, -((new Date(`${iso}T00:00:00Z`).getUTCDay() + 6) % 7));
const log = (msg: string) => console.log(msg);

async function call<T = unknown>(token: string | null, method: string, path: string, body?: unknown, params?: Record<string, unknown>): Promise<T> {
  try {
    const res = await client.request({ method, url: path, data: body, params, headers: token ? { Authorization: `Bearer ${token}` } : undefined });
    return (res.status === 204 ? undefined : res.data.data) as T;
  } catch (e) {
    if (isAxiosError(e) && e.response) {
      const d = e.response.data as { errorCode?: string; message?: string } | undefined;
      throw new Error(`${method} ${path} -> ${e.response.status} ${d?.errorCode ?? ''}: ${d?.message ?? e.message}`);
    }
    throw e;
  }
}

type Page<T> = { content: T[]; totalPages: number; totalElements: number };
async function listAll<T>(token: string | null, path: string, params: Record<string, unknown> = {}): Promise<T[]> {
  const out: T[] = [];
  for (let page = 0; ; page++) {
    const r = await call<T[] | Page<T>>(token, 'GET', path, undefined, { ...params, page, size: 100 });
    if (Array.isArray(r)) return r;
    out.push(...r.content);
    if (page + 1 >= r.totalPages) return out;
  }
}

interface LoginRes { accessToken: string; account: { id: number; email: string; role: string; mustChangePassword: boolean } }
interface StaffSeedDef { email: string; phone: string; fullName: string; role: 'BRANCH_MANAGER' | 'RECEPTIONIST' | 'VET' | 'CARETAKER'; specialty?: string; bio?: string }
interface StaffCtx extends StaffSeedDef { accountId: number; token: string }
interface BranchRes { branchId: number; name: string; status: string }
interface ServiceRes { serviceId: number; name: string; group: string; medicalType: string | null; isActive: boolean }
interface ProductRes { productId: number; sku: string; name: string; productType: string; tracksExpiry: boolean; isPrescription: boolean; price: number; isActive: boolean; vaccineTypeId?: number | null }
interface VaccineTypeRes { vaccineTypeId: number; name: string; species: 'DOG' | 'CAT' | 'OTHER' }
interface PetCtx { petId: number; name: string; species: 'DOG' | 'CAT' | 'OTHER'; customerId: number; customerName: string; customerPhone: string }

async function login(email: string, pwd = password): Promise<LoginRes> {
  return call<LoginRes>(null, 'POST', '/api/auth/login', { email, password: pwd });
}

async function ensureStaffBatch(
  smToken: string,
  mailbox: MailpitTempPasswordSource,
  branchId: number,
  defs: StaffSeedDef[],
): Promise<Map<string, StaffCtx>> {
  const result = new Map<string, StaffCtx>();
  const toOnboard: StaffSeedDef[] = [];

  for (const def of defs) {
    const existing = await listAll<{ accountId: number; email: string }>(smToken, '/api/staff', { q: def.email });
    const hit = existing.find((s) => s.email.toLowerCase() === def.email.toLowerCase());
    if (hit) {
      const ses = await login(def.email);
      if (ses.account.mustChangePassword) {
        const temp = await mailbox.waitForTempPassword(def.email);
        const tmpSes = await login(def.email, temp);
        await call(tmpSes.accessToken, 'POST', '/api/me/password', { currentPassword: temp, newPassword: password });
        const fresh = await login(def.email);
        result.set(def.email, { ...def, accountId: fresh.account.id, token: fresh.accessToken });
      } else {
        result.set(def.email, { ...def, accountId: ses.account.id, token: ses.accessToken });
      }
    } else {
      await call(smToken, 'POST', '/api/staff', { email: def.email, phone: def.phone, fullName: def.fullName, role: def.role, branchId });
      toOnboard.push(def);
    }
  }

  for (const def of toOnboard) {
    const temp = await mailbox.waitForTempPassword(def.email);
    const tmpSes = await login(def.email, temp);
    await call(tmpSes.accessToken, 'POST', '/api/me/password', { currentPassword: temp, newPassword: password });
    const fresh = await login(def.email);
    result.set(def.email, { ...def, accountId: fresh.account.id, token: fresh.accessToken });
    log(`    + ${def.role} ${def.email} (#${fresh.account.id})`);
  }

  for (const def of defs) {
    if (def.role === 'VET' && def.specialty && def.bio) {
      const ctx = result.get(def.email)!;
      await call(ctx.token, 'PATCH', '/api/me/staff-profile', { specialty: def.specialty, bio: def.bio });
    }
  }
  return result;
}

interface BranchBlueprint {
  key: 'CG' | 'HBT';
  name: string;
  address: string;
  phone: string;
  latitude: number;
  longitude: number;
  acceptsAfterHoursEmergency: boolean;
  openingHours: { dayOfWeek: number; ranges: { open: string; close: string }[] }[];
  quotas: { MEDICAL: number; GROOMING: number };
  excludeServices: string[];
  manager: StaffSeedDef;
  staff: StaffSeedDef[];
  kennels: { code: string; type: string; note?: string; maintenance?: boolean }[];
  receipts: {
    tag: string;
    supplier: string;
    daysAgo: number;
    note: string;
    draft?: boolean;
    lines: { sku: string; qty: number; expiryInDays?: number }[];
  }[];
  minStockOverrides: { sku: string; minQuantity: number }[];
  shifts: { name: string; startTime: string; endTime: string }[];
  shiftPattern: [string, number[]][];
}

const BLUEPRINTS: BranchBlueprint[] = [
  {
    key: 'CG',
    name: 'PetCare Cầu Giấy',
    address: '118 Trần Duy Hưng, Trung Hòa, Cầu Giấy, Hà Nội',
    phone: '0904567891',
    latitude: 21.0074,
    longitude: 105.7996,
    acceptsAfterHoursEmergency: true,
    openingHours: [1, 2, 3, 4, 5, 6, 7].map((d) => ({
      dayOfWeek: d,
      ranges: d === 7 ? [{ open: '08:30', close: '17:00' }] : [{ open: '08:00', close: '20:00' }],
    })),
    quotas: { MEDICAL: 4, GROOMING: 3 },
    excludeServices: [],
    manager: { email: 'minh.hoang@petcare.local', phone: '0911200001', fullName: 'Hoàng Đức Minh', role: 'BRANCH_MANAGER' },
    staff: [
      { email: 'huong.nguyen@petcare.local', phone: '0911200002', fullName: 'Nguyễn Thị Hương', role: 'RECEPTIONIST' },
      { email: 'trang.trinh@petcare.local', phone: '0911200003', fullName: 'Trịnh Thu Trang', role: 'RECEPTIONIST' },
      {
        email: 'huy.phan@petcare.local',
        phone: '0911200004',
        fullName: 'BS. Phan Quang Huy',
        role: 'VET',
        specialty: 'Nội khoa & Chẩn đoán hình ảnh',
        bio: '8 năm kinh nghiệm khám nội khoa, siêu âm ổ bụng và điều trị bệnh lý hô hấp, tiêu hóa ở chó mèo.',
      },
      {
        email: 'ngoc.ly@petcare.local',
        phone: '0911200005',
        fullName: 'BS. Lý Thị Ngọc',
        role: 'VET',
        specialty: 'Tiêm phòng & Da liễu thú y',
        bio: '6 năm kinh nghiệm tư vấn phác đồ tiêm phòng, điều trị viêm da, nấm và ký sinh trùng ngoài da.',
      },
      { email: 'long.dinh@petcare.local', phone: '0911200006', fullName: 'Đinh Văn Long', role: 'CARETAKER' },
      { email: 'thao.mai@petcare.local', phone: '0911200007', fullName: 'Mai Thị Thảo', role: 'CARETAKER' },
    ],
    kennels: [
      { code: 'CG-CN-01', type: 'Chuồng chó nhỏ', note: 'Sàn lót êm, có camera theo dõi' },
      { code: 'CG-CN-02', type: 'Chuồng chó nhỏ' },
      { code: 'CG-CV-01', type: 'Chuồng chó vừa', note: 'Khu vực thoáng khí tầng 2' },
      { code: 'CG-CV-02', type: 'Chuồng chó vừa' },
      { code: 'CG-CL-01', type: 'Chuồng chó lớn', note: 'Có quạt riêng và sân vận động nhỏ' },
      { code: 'CG-CL-02', type: 'Chuồng chó lớn', maintenance: true },
      { code: 'CG-CM-01', type: 'Chuồng mèo', note: 'Khu yên tĩnh tách biệt chó' },
      { code: 'CG-CM-02', type: 'Chuồng mèo' },
      { code: 'CG-PM-01', type: 'Phòng mèo rộng', note: 'Có cây leo 3 tầng và cửa sổ nắng' },
      { code: 'CG-PM-02', type: 'Phòng mèo rộng', note: 'Có đệm sưởi mùa đông' },
    ],
    receipts: [
      {
        tag: 'MED',
        supplier: 'Dược phẩm Thú y Hanvet',
        daysAgo: 20,
        note: 'Nhập thuốc và vaccine đợt đầu chi nhánh Cầu Giấy',
        lines: [
          { sku: 'VAC-DHPPI', qty: 25, expiryInDays: 240 },
          { sku: 'VAC-FEL4', qty: 20, expiryInDays: 220 },
          { sku: 'VAC-RABISIN', qty: 30, expiryInDays: 18 },
          { sku: 'VAC-NOBIVAC-RABIES', qty: 20, expiryInDays: 300 },
          { sku: 'VAC-EURICAN-DHPPI', qty: 15, expiryInDays: 280 },
          { sku: 'AMX-250', qty: 80, expiryInDays: 15 },
          { sku: 'AMX-250', qty: 100, expiryInDays: 360 },
          { sku: 'CEPH-250', qty: 60, expiryInDays: 320 },
          { sku: 'MET-250', qty: 50, expiryInDays: 300 },
          { sku: 'DOXY-100', qty: 40, expiryInDays: 340 },
          { sku: 'VITA-PET', qty: 25, expiryInDays: 260 },
          { sku: 'TH-TICK-SPOT-S', qty: 18, expiryInDays: 310 },
          { sku: 'TH-TICK-SPOT-M', qty: 22, expiryInDays: 310 },
          { sku: 'TH-DEWORM-TAB', qty: 40, expiryInDays: 290 },
          { sku: 'TH-EYE-DROP-10', qty: 15, expiryInDays: 250 },
          { sku: 'TH-EAR-DROP-20', qty: 12, expiryInDays: 250 },
        ],
      },
      {
        tag: 'FOOD',
        supplier: 'Công ty Royal Canin Việt Nam',
        daysAgo: 14,
        note: 'Nhập thức ăn hạt và pate bán lẻ Cầu Giấy',
        lines: [
          { sku: 'RC-MINI-2KG', qty: 24, expiryInDays: 340 },
          { sku: 'WK-PATE-85', qty: 60, expiryInDays: 260 },
          { sku: 'VONG-CO-S', qty: 18 },
          { sku: 'RC-MINI-PUPPY-2KG', qty: 16, expiryInDays: 350 },
          { sku: 'RC-MEDIUM-ADULT-4KG', qty: 12, expiryInDays: 360 },
          { sku: 'RC-POODLE-ADULT-500G', qty: 20, expiryInDays: 300 },
          { sku: 'RC-INDOOR-CAT-2KG', qty: 18, expiryInDays: 330 },
          { sku: 'RC-KITTEN-2KG', qty: 14, expiryInDays: 340 },
          { sku: 'RC-STERILISED-2KG', qty: 15, expiryInDays: 320 },
          { sku: 'PED-ADULT-BEEF-1.5KG', qty: 22, expiryInDays: 290 },
          { sku: 'SH-ADULT-BEEF-3KG', qty: 14, expiryInDays: 310 },
          { sku: 'WK-ADULT-TUNA-1.2KG', qty: 25, expiryInDays: 280 },
        ],
      },
      {
        tag: 'ACC',
        supplier: 'Pet Pro Vina',
        daysAgo: 7,
        note: 'Bổ sung thức ăn đa dạng chi nhánh Cầu Giấy',
        lines: [
          { sku: 'PED-POUCH-BEEF-130G', qty: 30, expiryInDays: 240 },
          { sku: 'PED-POUCH-CHICKEN-130G', qty: 30, expiryInDays: 240 },
          { sku: 'MG-MEDIUM-ADULT-2.5KG', qty: 12, expiryInDays: 320 },
          { sku: 'RF-MEDIUM-CHICKEN-3KG', qty: 4, expiryInDays: 300 },
          { sku: 'ANF-6FREE-ADULT-2KG', qty: 3, expiryInDays: 330 },
          { sku: 'SH-SENIOR-3KG', qty: 10, expiryInDays: 310 },
          { sku: 'WK-KITTEN-1.1KG', qty: 16, expiryInDays: 290 },
          { sku: 'GA-ADULT-LAMB-3KG', qty: 12, expiryInDays: 300 },
        ],
      },
      {
        tag: 'DRAFT',
        supplier: 'Công ty Royal Canin Việt Nam',
        daysAgo: 0,
        draft: true,
        note: 'Đặt bổ sung hạt Royal Canin đợt tới',
        lines: [
          { sku: 'RC-MINI-PUPPY-2KG', qty: 10, expiryInDays: 400 },
          { sku: 'RC-INDOOR-CAT-2KG', qty: 10, expiryInDays: 400 },
        ],
      },
    ],
    minStockOverrides: [
      { sku: 'RF-MEDIUM-CHICKEN-3KG', minQuantity: 10 },
      { sku: 'ANF-6FREE-ADULT-2KG', minQuantity: 10 },
      { sku: 'VAC-DHPPI', minQuantity: 8 },
    ],
    shifts: [
      { name: 'Ca sáng', startTime: '08:00', endTime: '12:30' },
      { name: 'Ca chiều', startTime: '12:30', endTime: '17:00' },
      { name: 'Ca tối', startTime: '17:00', endTime: '20:00' },
      { name: 'Ca hành chính', startTime: '08:30', endTime: '17:30' },
    ],
    shiftPattern: [['Ca sáng', [0, 1, 2, 3, 4]], ['Ca chiều', [0, 1, 2, 3, 4]]],
  },
  {
    key: 'HBT',
    name: 'PetCare Hai Bà Trưng',
    address: '68 Bạch Mai, Cầu Dền, Hai Bà Trưng, Hà Nội',
    phone: '0904567892',
    latitude: 21.0038,
    longitude: 105.8517,
    acceptsAfterHoursEmergency: false,
    openingHours: [1, 2, 3, 4, 5, 6, 7].map((d) => ({
      dayOfWeek: d,
      ranges: d === 7 ? [{ open: '08:30', close: '12:30' }] : [{ open: '08:00', close: '12:00' }, { open: '13:00', close: '19:30' }],
    })),
    quotas: { MEDICAL: 3, GROOMING: 2 },
    excludeServices: ['Siêu âm ổ bụng', 'Xét nghiệm máu tổng quát', 'Chuồng chó lớn', 'Phòng mèo rộng'],
    manager: { email: 'tuan.le@petcare.local', phone: '0911300001', fullName: 'Lê Anh Tuấn', role: 'BRANCH_MANAGER' },
    staff: [
      { email: 'linh.vu@petcare.local', phone: '0911300002', fullName: 'Vũ Thùy Linh', role: 'RECEPTIONIST' },
      { email: 'ha.pham@petcare.local', phone: '0911300003', fullName: 'Phạm Thu Hà', role: 'RECEPTIONIST' },
      {
        email: 'nam.do@petcare.local',
        phone: '0911300004',
        fullName: 'BS. Đỗ Hải Nam',
        role: 'VET',
        specialty: 'Nha khoa & Ngoại phần mềm',
        bio: '7 năm kinh nghiệm cạo vôi răng, điều trị viêm nướu và chăm sóc vết thương phần mềm cho chó mèo.',
      },
      {
        email: 'phuong.bui@petcare.local',
        phone: '0911300005',
        fullName: 'BS. Bùi Lan Phương',
        role: 'VET',
        specialty: 'Nội khoa mèo & Dinh dưỡng',
        bio: '5 năm kinh nghiệm chăm sóc sức khỏe mèo, tư vấn chế độ ăn cho thú cưng thừa cân và nhạy cảm tiêu hóa.',
      },
      { email: 'duc.nguyen@petcare.local', phone: '0911300006', fullName: 'Nguyễn Minh Đức', role: 'CARETAKER' },
      { email: 'nhi.tran@petcare.local', phone: '0911300007', fullName: 'Trần Yến Nhi', role: 'CARETAKER' },
    ],
    kennels: [
      { code: 'HBT-CN-01', type: 'Chuồng chó nhỏ', note: 'Gần quầy trực chăm sóc' },
      { code: 'HBT-CN-02', type: 'Chuồng chó nhỏ' },
      { code: 'HBT-CV-01', type: 'Chuồng chó vừa' },
      { code: 'HBT-CV-02', type: 'Chuồng chó vừa' },
      { code: 'HBT-CM-01', type: 'Chuồng mèo', note: 'Khu yên tĩnh cách âm' },
      { code: 'HBT-CM-02', type: 'Chuồng mèo' },
    ],
    receipts: [
      {
        tag: 'MED',
        supplier: 'Dược phẩm Thú y Hanvet',
        daysAgo: 18,
        note: 'Nhập thuốc và vaccine chi nhánh Hai Bà Trưng',
        lines: [
          { sku: 'VAC-DHPPI', qty: 18, expiryInDays: 230 },
          { sku: 'VAC-FEL4', qty: 16, expiryInDays: 210 },
          { sku: 'VAC-RABISIN', qty: 20, expiryInDays: 270 },
          { sku: 'VAC-PUREVAX-FEL4', qty: 12, expiryInDays: 250 },
          { sku: 'AMX-250', qty: 70, expiryInDays: 320 },
          { sku: 'CEPH-250', qty: 50, expiryInDays: 14 },
          { sku: 'CEPH-250', qty: 60, expiryInDays: 350 },
          { sku: 'VITA-PET', qty: 15, expiryInDays: 260 },
          { sku: 'TH-DEWORM-TAB', qty: 30, expiryInDays: 290 },
          { sku: 'TH-WOUND-SPRAY-50', qty: 14, expiryInDays: 270 },
        ],
      },
      {
        tag: 'FOOD',
        supplier: 'Công ty Royal Canin Việt Nam',
        daysAgo: 12,
        note: 'Nhập thức ăn cho cửa hàng Hai Bà Trưng',
        lines: [
          { sku: 'RC-MINI-2KG', qty: 15, expiryInDays: 330 },
          { sku: 'WK-PATE-85', qty: 45, expiryInDays: 250 },
          { sku: 'VONG-CO-S', qty: 12 },
          { sku: 'PED-ADULT-BEEF-1.5KG', qty: 20, expiryInDays: 300 },
          { sku: 'PED-PUPPY-CHICKEN-1.5KG', qty: 16, expiryInDays: 300 },
          { sku: 'WK-ADULT-TUNA-1.2KG', qty: 20, expiryInDays: 280 },
          { sku: 'WK-ADULT-MACKEREL-1.2KG', qty: 18, expiryInDays: 280 },
          { sku: 'RC-PERSIAN-2KG', qty: 14, expiryInDays: 320 },
          { sku: 'RC-PUG-ADULT-1.5KG', qty: 12, expiryInDays: 320 },
        ],
      },
      {
        tag: 'ACC',
        supplier: 'Pet Pro Vina',
        daysAgo: 5,
        note: 'Nhập thêm sản phẩm chăm sóc Hai Bà Trưng',
        lines: [
          { sku: 'SH-PUPPY-3KG', qty: 4, expiryInDays: 310 },
          { sku: 'MG-MINI-ADULT-800G', qty: 3, expiryInDays: 290 },
          { sku: 'TH-TICK-SPOT-S', qty: 15, expiryInDays: 300 },
          { sku: 'RC-INDOOR-CAT-2KG', qty: 10, expiryInDays: 330 },
        ],
      },
    ],
    minStockOverrides: [
      { sku: 'SH-PUPPY-3KG', minQuantity: 10 },
      { sku: 'MG-MINI-ADULT-800G', minQuantity: 10 },
    ],
    shifts: [
      { name: 'Ca sáng', startTime: '08:00', endTime: '12:00' },
      { name: 'Ca chiều', startTime: '13:00', endTime: '17:30' },
      { name: 'Ca tối', startTime: '17:30', endTime: '19:30' },
    ],
    shiftPattern: [['Ca sáng', [0, 1, 2, 3, 4]], ['Ca chiều', [0, 1, 2, 3, 4]]],
  },
];

async function collectPets(token: string): Promise<PetCtx[]> {
  const seenCust = new Set<number>();
  const pets: PetCtx[] = [];
  for (const v of ['a', 'e', 'i', 'o', 'u', 'y']) {
    for (const c of await listAll<{ customerId: number; fullName: string }>(token, '/api/customers', { name: v })) {
      if (seenCust.has(c.customerId) || c.fullName.startsWith('[TEST')) continue;
      seenCust.add(c.customerId);
    }
  }
  for (const cid of [...seenCust].sort((a, b) => a - b)) {
    const d = await call<{ customer: { customerId: number; fullName: string; phone: string }; pets: { petId: number; name: string; species: 'DOG' | 'CAT' | 'OTHER'; deceasedOn: string | null }[] }>(
      token,
      'GET',
      `/api/customers/${cid}`,
    );
    for (const p of d.pets) {
      if (p.deceasedOn === null) {
        pets.push({ petId: p.petId, name: p.name, species: p.species, customerId: d.customer.customerId, customerName: d.customer.fullName, customerPhone: d.customer.phone });
      }
    }
  }
  return pets;
}

async function bookUpcomingAppointments(
  deskToken: string,
  branchId: number,
  services: ServiceRes[],
  pets: PetCtx[],
  today: string,
  targetBooked: number,
  cancelCount: number,
  offsetStart: number,
): Promise<{ booked: number; cancelled: number }> {
  const existing = await listAll<{ petId: number; status: string }>(deskToken, '/api/appointments', { from: today, to: addDays(today, 35) });
  const currentBooked = existing.filter((a) => a.status === 'BOOKED').length;
  if (currentBooked >= targetBooked) return { booked: 0, cancelled: 0 };

  const bookable = services.filter((s) => s.group !== 'BOARDING' && s.isActive !== false);
  const busyPets = new Set(existing.map((a) => a.petId));
  const preferredTimes = ['08:30', '09:00', '09:30', '10:00', '10:30', '14:00', '14:30', '15:00', '15:30', '16:00', '16:30'];
  const need = targetBooked - currentBooked + cancelCount;
  let made = 0;
  let cancelled = 0;

  for (let idx = 0; idx < pets.length && made < need; idx++) {
    const pet = pets[(idx + offsetStart) % pets.length];
    if (busyPets.has(pet.petId)) continue;
    const svc = bookable[(idx + offsetStart) % bookable.length];
    const startDay = 1 + (idx % 12);
    for (let d = startDay; d <= startDay + 5; d++) {
      const slotDate = addDays(today, d);
      const slots = await call<{ slotStart: string; status: string }[]>(deskToken, 'GET', `/api/branches/${branchId}/available-slots`, undefined, {
        serviceId: svc.serviceId,
        date: slotDate,
      });
      const open = slots.filter((s) => s.status === 'AVAILABLE').map((s) => s.slotStart.slice(0, 5)).sort();
      const slotStart = open.find((t) => t >= preferredTimes[idx % preferredTimes.length]) ?? open[0];
      if (!slotStart) continue;
      try {
        const created = await call<{ appointmentId: number }>(deskToken, 'POST', '/api/appointments', {
          petId: pet.petId,
          branchId,
          serviceId: svc.serviceId,
          slotDate,
          slotStart,
        });
        busyPets.add(pet.petId);
        made++;
        if (cancelled < cancelCount && made % 5 === 0) {
          await call(deskToken, 'POST', `/api/appointments/${created.appointmentId}/cancel`, { reason: 'Khách đổi kế hoạch công tác, hẹn lại tuần sau.' });
          cancelled++;
        }
        break;
      } catch {
        break; // Bỏ qua nếu khách bị hạn chế đặt lịch hoặc thú không hợp dịch vụ
      }
    }
  }
  return { booked: made - cancelled, cancelled };
}

async function seedCodOrder(
  custToken: string,
  deskToken: string,
  branchId: number,
  addressId: number,
  items: { productId: number; quantity: number }[],
  targetStatus: 'PROCESSING' | 'SHIPPED' | 'DELIVERED' | 'COMPLETED',
  carrier?: string,
  trackingCode?: string,
): Promise<string> {
  await call(custToken, 'DELETE', '/api/me/cart');
  for (const item of items) {
    await call(custToken, 'PUT', `/api/me/cart/items/${item.productId}`, { quantity: item.quantity });
  }
  const order = await call<{ onlineOrderId: number; code: string }>(custToken, 'POST', '/api/me/online-orders', {
    branchId,
    addressId,
    paymentMethod: 'COD',
  });
  if (targetStatus === 'PROCESSING') return order.code;
  await call(deskToken, 'POST', `/api/online-orders/${order.onlineOrderId}/ship`, { carrier: carrier!, trackingCode: trackingCode! });
  if (targetStatus === 'SHIPPED') return order.code;
  await call(deskToken, 'POST', `/api/online-orders/${order.onlineOrderId}/mark-delivered`);
  if (targetStatus === 'DELIVERED') return order.code;
  await call(custToken, 'POST', `/api/me/online-orders/${order.onlineOrderId}/confirm-received`);
  return order.code;
}

async function main(): Promise<void> {
  const today = vnToday();
  const thisMon = mondayOf(today);
  const mailbox = new MailpitTempPasswordSource({ baseUrl: mailpitUrl, notBefore: new Date() });
  log(`Seed đa chi nhánh: BE ${apiUrl}, Mailpit ${mailpitUrl}, hôm nay ${today}`);

  const sm = (await login('ha.nguyen@petcare.local')).accessToken;
  const allServices = await listAll<ServiceRes>(sm, '/api/services');
  const serviceByName = new Map(allServices.map((s) => [s.name, s]));
  const allProducts = await listAll<ProductRes>(sm, '/api/products');
  const productBySku = new Map(allProducts.map((p) => [p.sku, p]));
  const vaccineTypes = await call<VaccineTypeRes[]>(sm, 'GET', '/api/vaccine-types');
  const vaccineTypeOf = (name: string, species: 'DOG' | 'CAT') => vaccineTypes.find((v) => v.name === name && v.species === species)!;

  // ─── 1. Làm giàu chi nhánh #1 (Tây Hồ) ───
  log('\n[1] Làm giàu chi nhánh #1 (PetCare Tây Hồ): hồ sơ bác sĩ & lịch hẹn mới');
  const khoi = (await login('khoi.vo@petcare.local')).accessToken;
  await call(khoi, 'PATCH', '/api/me/staff-profile', {
    specialty: 'Nội khoa & Cấp cứu thú y',
    bio: '10 năm kinh nghiệm khám nội khoa, xử lý cấp cứu ngoài giờ và điều trị bệnh truyền nhiễm ở chó mèo.',
  });
  const hang = (await login('hang.dang@petcare.local')).accessToken;
  await call(hang, 'PATCH', '/api/me/staff-profile', {
    specialty: 'Tiêm phòng & Chăm sóc thú non',
    bio: '7 năm kinh nghiệm xây dựng phác đồ tiêm phòng, chăm sóc chó mèo con và tư vấn dinh dưỡng định kỳ.',
  });
  const maiToken = (await login('mai.le@petcare.local')).accessToken;
  const pets = await collectPets(maiToken);
  log(`  tìm thấy ${pets.length} thú cưng đang sống (không gồm [TEST])`);
  const b1Services = await call<ServiceRes[]>(null, 'GET', '/api/public/services', undefined, { branchId: 1 });
  const b1Appts = await bookUpcomingAppointments(maiToken, 1, b1Services, pets, today, 12, 2, 0);
  log(`  Tây Hồ: cập nhật bio/chuyên môn 2 bác sĩ, thêm ${b1Appts.booked} lịch hẹn BOOKED (${b1Appts.cancelled} đã hủy)`);

  // Customer minh.anh cho đơn hàng online COD
  let custToken: string | null = null;
  for (const pwd of ['Matkhau@2026', password]) {
    try {
      custToken = (await login('minh.anh@khach.petcare.local', pwd)).accessToken;
      break;
    } catch {
      // Thử mật khẩu tiếp theo
    }
  }
  const custAddresses = custToken ? await call<{ addressId: number }[]>(custToken, 'GET', '/api/me/addresses') : [];
  const custAddressId = custAddresses[0]?.addressId ?? null;

  // ─── 2. Tạo và vận hành 2 chi nhánh mới ───
  const allBranches = await call<BranchRes[]>(sm, 'GET', '/api/branches');
  for (const bp of BLUEPRINTS) {
    log(`\n[2.${bp.key}] Thiết lập chi nhánh "${bp.name}"`);
    let branch = allBranches.find((b) => b.name === bp.name);
    if (!branch) {
      branch = await call<BranchRes>(sm, 'POST', '/api/branches', {
        name: bp.name,
        address: bp.address,
        phone: bp.phone,
        latitude: bp.latitude,
        longitude: bp.longitude,
        acceptsAfterHoursEmergency: bp.acceptsAfterHoursEmergency,
      });
      log(`  tạo chi nhánh #${branch.branchId} (${branch.status})`);
    } else {
      log(`  dùng lại chi nhánh #${branch.branchId} (${branch.status})`);
    }
    const branchId = branch.branchId;

    const bmMap = await ensureStaffBatch(sm, mailbox, branchId, [bp.manager]);
    const bm = bmMap.get(bp.manager.email)!;

    // Giờ mở cửa, dịch vụ, quota, kích hoạt (chỉ cấu hình khi chi nhánh còn DRAFT)
    const enabledServices = allServices.filter((s) => s.isActive && !bp.excludeServices.includes(s.name));
    if (branch.status === 'DRAFT') {
      await call(bm.token, 'PUT', `/api/branches/${branchId}/opening-hours`, { effectiveFrom: today, days: bp.openingHours });
      for (const s of allServices) {
        if (!s.isActive) continue;
        await call(bm.token, 'PUT', `/api/branches/${branchId}/services/${s.serviceId}`, { enabled: !bp.excludeServices.includes(s.name) });
      }
      await call(bm.token, 'PUT', `/api/branches/${branchId}/quota-defaults/MEDICAL`, { defaultQuota: bp.quotas.MEDICAL });
      await call(bm.token, 'PUT', `/api/branches/${branchId}/quota-defaults/GROOMING`, { defaultQuota: bp.quotas.GROOMING });
      await call(sm, 'POST', `/api/branches/${branchId}/activate`);
      log(`  kích hoạt chi nhánh #${branchId} (${enabledServices.length} dịch vụ)`);
    }

    // Nhân viên chi nhánh
    const staffMap = await ensureStaffBatch(sm, mailbox, branchId, bp.staff);
    const recs = bp.staff.filter((s) => s.role === 'RECEPTIONIST').map((s) => staffMap.get(s.email)!);
    const vets = bp.staff.filter((s) => s.role === 'VET').map((s) => staffMap.get(s.email)!);
    const caretakers = bp.staff.filter((s) => s.role === 'CARETAKER').map((s) => staffMap.get(s.email)!);

    // Chuồng lưu trú
    const existingKennels = await call<{ kennelId: number; code: string; status: string }[]>(bm.token, 'GET', '/api/kennels');
    const kennelByCode = new Map(existingKennels.map((k) => [k.code, k]));
    let newKennels = 0;
    for (const k of bp.kennels) {
      let row = kennelByCode.get(k.code);
      if (!row) {
        row = await call<{ kennelId: number; code: string; status: string }>(bm.token, 'POST', '/api/kennels', {
          kennelTypeId: serviceByName.get(k.type)!.serviceId,
          code: k.code,
          ...(k.note ? { note: k.note } : {}),
        });
        kennelByCode.set(k.code, row);
        newKennels++;
      }
      if (k.maintenance && row.status === 'AVAILABLE') {
        await call(bm.token, 'POST', `/api/kennels/${row.kennelId}/start-maintenance`);
      }
    }
    log(`  chuồng: +${newKennels} (tổng ${kennelByCode.size})`);

    // Nhà cung cấp & phiếu nhập kho
    const suppliers = new Map((await listAll<{ supplierId: number; name: string }>(bm.token, '/api/suppliers')).map((s) => [s.name, s.supplierId]));
    const seenReceiptTags = new Set<string>();
    for (const r of await listAll<{ receiptId: number }>(bm.token, '/api/stock-receipts')) {
      const d = await call<{ note?: string | null }>(bm.token, 'GET', `/api/stock-receipts/${r.receiptId}`);
      const m = d.note?.match(/\[seed-mb:[^\]]+\]/)?.[0];
      if (m) seenReceiptTags.add(m);
    }
    let newReceipts = 0;
    for (const r of bp.receipts) {
      const tag = `[seed-mb:${bp.key}:${r.tag}]`;
      if (seenReceiptTags.has(tag)) continue;
      const lines = r.lines
        .map((l, idx) => {
          const prod = productBySku.get(l.sku);
          if (!prod) return null;
          const unitCost = Math.max(1000, Math.round((prod.price * 0.65) / 100) * 100);
          return {
            productId: prod.productId,
            quantity: l.qty,
            unitCost,
            ...(prod.tracksExpiry
              ? { lotNumber: `${bp.key}-${l.sku.slice(0, 28)}-${idx + 1}`, expiryDate: addDays(today, l.expiryInDays ?? 300) }
              : {}),
          };
        })
        .filter((x): x is NonNullable<typeof x> => x !== null);
      const draft = await call<{ receiptId: number }>(bm.token, 'POST', '/api/stock-receipts', {
        supplierId: suppliers.get(r.supplier)!,
        receiptDate: addDays(today, -r.daysAgo),
        note: `${r.note} ${tag}`,
        lines,
      });
      if (!r.draft) await call(bm.token, 'POST', `/api/stock-receipts/${draft.receiptId}/confirm`);
      newReceipts++;
    }
    for (const m of bp.minStockOverrides) {
      const prod = productBySku.get(m.sku);
      if (prod) await call(bm.token, 'PUT', `/api/inventory/${prod.productId}/min-quantity`, { minQuantity: m.minQuantity });
    }
    log(`  kho: +${newReceipts} phiếu nhập`);

    // Nhân sự & ca làm việc
    const shiftDefs = new Map((await call<{ shiftDefinitionId: number; name: string }[]>(bm.token, 'GET', '/api/shift-definitions')).map((d) => [d.name, d.shiftDefinitionId]));
    for (const s of bp.shifts) {
      if (shiftDefs.has(s.name)) continue;
      const created = await call<{ shiftDefinitionId: number }>(bm.token, 'POST', '/api/shift-definitions', s);
      shiftDefs.set(s.name, created.shiftDefinitionId);
    }
    for (const st of [...recs, ...vets, ...caretakers]) {
      for (const w of [1, 2]) {
        const weekStart = addDays(thisMon, 7 * w);
        const cur = await call<{ shiftCount: number }>(st.token, 'GET', `/api/me/shift-registrations/${weekStart}`);
        if (cur.shiftCount > 0) continue;
        const items = bp.shiftPattern.flatMap(([name, days]) => days.map((d) => ({ workDate: addDays(weekStart, d), shiftDefinitionId: shiftDefs.get(name)! })));
        await call(st.token, 'PUT', `/api/me/shift-registrations/${weekStart}`, { items });
      }
    }
    const existingAssigns = await listAll<{ staffId: number; workDate: string; shiftDefinitionId: number }>(bm.token, '/api/shift-assignments', {
      from: thisMon,
      to: addDays(thisMon, 20),
    });
    const haveAssign = new Set(existingAssigns.map((a) => `${a.staffId}|${a.workDate}|${a.shiftDefinitionId}`));
    let newAssigns = 0;
    for (const st of [...recs, ...vets, ...caretakers]) {
      for (const [name, days] of bp.shiftPattern) {
        const sid = shiftDefs.get(name)!;
        for (const d of days) {
          const workDate = addDays(thisMon, d);
          if (workDate < today || haveAssign.has(`${st.accountId}|${workDate}|${sid}`)) continue;
          await call(bm.token, 'POST', '/api/shift-assignments', { staffId: st.accountId, shiftDefinitionId: sid, workDate });
          newAssigns++;
        }
      }
    }
    // Yêu cầu nghỉ ca tuần tới
    const nextMon = addDays(thisMon, 7);
    const existingReqs = await listAll<{ requesterId: number; workDate: string }>(bm.token, '/api/shift-requests');
    const reqTarget = recs[1];
    const reqDate = addDays(nextMon, 2);
    if (!existingReqs.some((r) => r.requesterId === reqTarget.accountId && r.workDate === reqDate)) {
      const myNext = await call<{ shiftAssignmentId: number; workDate: string }[]>(reqTarget.token, 'GET', '/api/me/shift-assignments', undefined, {
        from: nextMon,
        to: addDays(nextMon, 6),
      });
      const hit = myNext.find((a) => a.workDate === reqDate);
      if (hit) {
        await call(reqTarget.token, 'POST', '/api/me/shift-requests', { shiftAssignmentId: hit.shiftAssignmentId, type: 'LEAVE', reason: 'Xin nghỉ ca khám sức khỏe định kỳ.' });
      }
    }
    log(`  nhân sự: ${shiftDefs.size} định nghĩa ca, +${newAssigns} phân ca tuần này`);

    // Luồng vận hành hôm nay: lượt khám, bán lẻ, ca thu ngân
    const existingVisits = await listAll<{ visitId: number }>(recs[0].token, '/api/visits', { from: today, to: today });
    const dogPets = pets.filter((p) => p.species === 'DOG');
    const catPets = pets.filter((p) => p.species === 'CAT');
    if (existingVisits.length === 0) {
      const pOffset = bp.key === 'CG' ? 2 : 8;
      const v1Pet = dogPets[pOffset % dogPets.length];
      const v2Pet = catPets[pOffset % catPets.length];
      const v3Pet = dogPets[(pOffset + 1) % dogPets.length];
      const v4Pet = dogPets[(pOffset + 2) % dogPets.length];
      const v5Pet = catPets[(pOffset + 1) % catPets.length];

      const makeVisit = async (pet: PetCtx, serviceName: string) => {
        const raw = await call<{ visit?: { visitId: number; orderId: number }; visitId?: number; orderId?: number }>(recs[0].token, 'POST', '/api/visits', {
          petId: pet.petId,
          serviceId: serviceByName.get(serviceName)!.serviceId,
          isEmergency: false,
        });
        return raw.visit ?? (raw as { visitId: number; orderId: number });
      };

      // Visit 1: Tiêm phòng (hoàn tất, thu tiền mặt)
      const v1 = await makeVisit(v1Pet, 'Tiêm phòng');
      await call(recs[0].token, 'POST', `/api/visits/${v1.visitId}/assign`, { assigneeId: vets[0].accountId });
      await call(vets[0].token, 'POST', `/api/visits/${v1.visitId}/call`);
      await call(vets[0].token, 'POST', `/api/visits/${v1.visitId}/weight`, { weightKg: 8.4 });
      const vtDog5 = vaccineTypeOf('5 bệnh', 'DOG');
      const vOpt1 = await call<{ protocol: { protocolId: number }[]; suggestedProtocolId?: number; products: { productId: number; availableQuantity: number }[] }>(
        vets[0].token,
        'GET',
        `/api/visits/${v1.visitId}/vaccination-options`,
        undefined,
        { vaccineTypeId: vtDog5.vaccineTypeId },
      );
      const vacProd1 = vOpt1.products.find((x) => x.availableQuantity > 0);
      if (vacProd1) {
        await call(vets[0].token, 'POST', `/api/visits/${v1.visitId}/vaccinations`, {
          vaccineTypeId: vtDog5.vaccineTypeId,
          protocolId: vOpt1.suggestedProtocolId ?? vOpt1.protocol[0].protocolId,
          productId: vacProd1.productId,
        });
      }
      await call(vets[0].token, 'POST', `/api/visits/${v1.visitId}/complete`);

      // Visit 2: Khám tổng quát + đơn thuốc + hẹn tái khám (hoàn tất, thu chuyển khoản)
      const v2 = await makeVisit(v2Pet, 'Khám tổng quát');
      await call(recs[0].token, 'POST', `/api/visits/${v2.visitId}/assign`, { assigneeId: vets[1].accountId });
      await call(vets[1].token, 'POST', `/api/visits/${v2.visitId}/call`);
      await call(vets[1].token, 'POST', `/api/visits/${v2.visitId}/weight`, { weightKg: 3.6 });
      await call(vets[1].token, 'PUT', `/api/visits/${v2.visitId}/medical-record`, {
        examination: 'Nhiệt độ 38.6°C, niêm mạc hồng, ăn uống hơi giảm 2 ngày nay.',
        diagnosis: 'Viêm họng nhẹ do thời tiết lạnh',
        treatmentPlan: 'Uống kháng sinh 5 ngày, giữ ấm và bổ sung nước.',
        followUpDate: addDays(today, 4),
      });
      await call(vets[1].token, 'POST', `/api/visits/${v2.visitId}/prescriptions`, {
        productId: productBySku.get('AMX-250')!.productId,
        quantity: 6,
        dosageInstructions: 'Ngày uống 2 lần, mỗi lần 1/2 viên sau ăn.',
      });
      await call(vets[1].token, 'POST', `/api/visits/${v2.visitId}/complete`);

      // Visit 3: Tắm & sấy / Cắt tỉa lông (hoàn tất, thu tiền mặt)
      const v3 = await makeVisit(v3Pet, bp.key === 'CG' ? 'Tắm & sấy' : 'Cắt tỉa lông');
      await call(recs[0].token, 'POST', `/api/visits/${v3.visitId}/assign`, { assigneeId: caretakers[0].accountId });
      await call(caretakers[0].token, 'POST', `/api/visits/${v3.visitId}/call`);
      await call(caretakers[0].token, 'POST', `/api/visits/${v3.visitId}/complete`);

      // Visit 4: Khám hoàn tất nhưng để PENDING (chờ thu) hoặc WAITING
      const v4 = await makeVisit(v4Pet, 'Khám tổng quát');
      if (bp.key === 'CG') {
        await call(recs[0].token, 'POST', `/api/visits/${v4.visitId}/assign`, { assigneeId: vets[0].accountId });
        await call(vets[0].token, 'POST', `/api/visits/${v4.visitId}/call`);
        await call(vets[0].token, 'POST', `/api/visits/${v4.visitId}/weight`, { weightKg: 11.2 });
        await call(vets[0].token, 'PUT', `/api/visits/${v4.visitId}/medical-record`, {
          examination: 'Khám da liễu định kỳ, lông mọc đều.',
          diagnosis: 'Viêm da tiếp xúc nhẹ vùng kẽ chân',
          treatmentPlan: 'Vệ sinh bàn chân khô ráo sau khi đi dạo.',
        });
        await call(vets[0].token, 'POST', `/api/visits/${v4.visitId}/complete`);
      }

      // Visit 5 (chỉ Cầu Giấy): đang khám (IN_PROGRESS)
      if (bp.key === 'CG') {
        const v5 = await makeVisit(v5Pet, 'Khám tổng quát');
        await call(recs[0].token, 'POST', `/api/visits/${v5.visitId}/assign`, { assigneeId: vets[1].accountId });
        await call(vets[1].token, 'POST', `/api/visits/${v5.visitId}/call`);
        await call(vets[1].token, 'POST', `/api/visits/${v5.visitId}/weight`, { weightKg: 4.1 });
      }

      // Đơn bán lẻ tại quầy
      const retail1 = await call<{ orderId: number }>(recs[0].token, 'POST', '/api/orders', { customerId: v1Pet.customerId });
      await call(recs[0].token, 'POST', `/api/orders/${retail1.orderId}/lines`, {
        lineType: 'GOODS',
        productId: productBySku.get('RC-MINI-2KG')!.productId,
        quantity: 1,
      });
      await call(recs[0].token, 'POST', `/api/orders/${retail1.orderId}/lines`, {
        lineType: 'GOODS',
        productId: productBySku.get('WK-PATE-85')!.productId,
        quantity: 4,
      });
      await call(recs[0].token, 'POST', `/api/orders/${retail1.orderId}/close`);

      if (bp.key === 'CG') {
        const retail2 = await call<{ orderId: number }>(recs[0].token, 'POST', '/api/orders', { customerId: v2Pet.customerId });
        await call(recs[0].token, 'POST', `/api/orders/${retail2.orderId}/lines`, {
          lineType: 'GOODS',
          productId: productBySku.get('RC-INDOOR-CAT-2KG')!.productId,
          quantity: 1,
        });
        await call(recs[0].token, 'POST', `/api/orders/${retail2.orderId}/close`);
      }
      log(`  tạo lượt khám & đơn bán lẻ hôm nay xong`);
    } else {
      log(`  lượt khám hôm nay: đã có ${existingVisits.length} lượt, bỏ qua tạo mới`);
    }

    // Ca thu ngân & thu tiền (tách riêng để chạy lại khi có order PENDING chưa thu)
    const cashier = recs[0];
    const paidOrders = await listAll<{ orderId: number }>(cashier.token, '/api/orders', { status: 'PAID' });
    let cashCollected = 0;
    const curShift = await call<{ open: boolean; shift?: { shiftId: number } }>(cashier.token, 'GET', '/api/me/cashier-shift');
    const shiftId = curShift.open && curShift.shift
      ? curShift.shift.shiftId
      : (paidOrders.length === 0 ? (await call<{ shiftId: number }>(cashier.token, 'POST', '/api/cashier-shifts', { afterHours: false })).shiftId : 0);

    if (paidOrders.length === 0) {
      const pending = (await listAll<{ orderId: number; source: string; customerId: number }>(cashier.token, '/api/orders', { status: 'PENDING' }))
        .sort((a, b) => a.orderId - b.orderId);
      const lastVisitId = bp.key === 'CG' ? [...pending].reverse().find((o) => o.source === 'VISIT')?.orderId : undefined;
      const lastRetailId = bp.key === 'CG' ? [...pending].reverse().find((o) => o.source === 'RETAIL')?.orderId : undefined;
      const toPay = pending.filter((o) => o.orderId !== lastVisitId && o.orderId !== lastRetailId);

      for (const [idx, ord] of toPay.entries()) {
        const method = idx % 2 === 0 ? 'CASH' : 'TRANSFER';
        const preview = await call<{ totalAmount: number }>(cashier.token, 'POST', '/api/payments/preview', { orderIds: [ord.orderId] });
        await call(cashier.token, 'POST', '/api/payments', { orderIds: [ord.orderId], method, amount: preview.totalAmount });
        if (method === 'CASH') cashCollected += preview.totalAmount;
      }
      log(`  thu ngân: đã thu ${toPay.length} đơn, tiền mặt ${cashCollected}đ`);
    }

    if (bp.key === 'HBT' && shiftId > 0) {
      if (cashCollected === 0) {
        const seenPay = new Set<number>();
        for (const o of await listAll<{ orderId: number }>(cashier.token, '/api/orders', { status: 'PAID' })) {
          const od = await call<{ paymentId?: number | null }>(cashier.token, 'GET', `/api/orders/${o.orderId}`);
          if (od.paymentId && !seenPay.has(od.paymentId)) {
            seenPay.add(od.paymentId);
            const p = await call<{ method: string; amount: number }>(cashier.token, 'GET', `/api/payments/${od.paymentId}`);
            if (p.method === 'CASH') cashCollected += p.amount;
          }
        }
      }
      await call(cashier.token, 'POST', `/api/cashier-shifts/${shiftId}/close`, { countedCash: cashCollected });
      await call(bm.token, 'POST', `/api/cashier-shifts/${shiftId}/reconcile`, { note: 'Đối soát cuối ca chiều: tiền mặt và chuyển khoản khớp chứng từ.' });
      log(`  thu ngân HBT: đã chốt & đối soát ca #${shiftId} (tiền mặt ${cashCollected}đ)`);
    }

    // Lưu trú (1 CHECKED_IN ở Cầu Giấy + các BOOKED tương lai ở cả 2 chi nhánh)
    const existingBoardings = await listAll<{ petId: number; status: string; checkOutDate: string }>(recs[0].token, '/api/boarding-bookings');
    if (bp.key === 'CG' && !existingBoardings.some((b) => b.status === 'CHECKED_IN')) {
      const stayCandidates = [
        ...dogPets.filter((p) => ['Gấu', 'Nâu', 'Bim'].includes(p.name)).map((p) => ({ pet: p, kennelType: 'Chuồng chó vừa', weightKg: 14.5 })),
        ...catPets.slice(0, 8).map((p) => ({ pet: p, kennelType: 'Chuồng mèo', weightKg: 4.2 })),
      ];
      for (const c of stayCandidates) {
        try {
          const res = await call<{ booking: { bookingId: number } }>(recs[0].token, 'POST', '/api/boarding-bookings', {
            petId: c.pet.petId,
            branchId,
            kennelTypeId: serviceByName.get(c.kennelType)!.serviceId,
            checkInDate: today,
            checkOutDate: addDays(today, 2),
          });
          const ready = await call<{ canCheckIn: boolean; availableKennels: { kennelId: number; code: string }[] }>(
            recs[0].token,
            'GET',
            `/api/boarding-bookings/${res.booking.bookingId}/check-in-readiness`,
          );
          if (!ready.canCheckIn || ready.availableKennels.length === 0) {
            await call(recs[0].token, 'POST', `/api/boarding-bookings/${res.booking.bookingId}/cancel`, { reason: 'Không đủ điều kiện nhận chuồng.' });
            continue;
          }
          await call(recs[0].token, 'POST', `/api/boarding-bookings/${res.booking.bookingId}/check-in`, {
            kennelId: ready.availableKennels[0].kennelId,
            weightKg: c.weightKg,
            healthCondition: 'Khỏe mạnh, ăn uống bình thường, đã kiểm tra ve rận.',
            belongings: 'Vòng cổ đỏ và 1 túi hạt nhỏ',
            dietInstructions: 'Ăn 2 bữa sáng/tối theo định lượng trên túi.',
            emergencyPhone: c.pet.customerPhone,
          });
          await call(caretakers[0].token, 'POST', `/api/boarding-bookings/${res.booking.bookingId}/care-logs`, {
            eating: 'NORMAL',
            drinking: 'NORMAL',
            hygiene: 'CLEAN',
            activity: 'ACTIVE',
            note: 'Bé hợp tác tốt, ăn hết khẩu phần trưa.',
            photoUrls: [],
            isAbnormal: false,
          });
          await call(caretakers[1].token, 'POST', `/api/boarding-bookings/${res.booking.bookingId}/care-logs`, {
            eating: 'LESS',
            drinking: 'NORMAL',
            hygiene: 'CLEAN',
            activity: 'QUIET',
            note: 'Chiều hơi lạ chỗ nên ăn ít hơn buổi trưa, đã theo dõi thêm.',
            photoUrls: [],
            isAbnormal: true,
          });
          log(`  lưu trú hôm nay: ${c.pet.name} đang CHECKED_IN tại ${ready.availableKennels[0].code} (+2 care log)`);
          break;
        } catch {
          // Thử thú tiếp theo nếu trùng lịch hoặc thiếu điều kiện
        }
      }
    }

    const futureBoardingCount = existingBoardings.filter((b) => b.status === 'BOOKED' && b.checkOutDate >= today).length;
    const targetBoarding = bp.key === 'CG' ? 10 : 8;
    if (futureBoardingCount < targetBoarding) {
      const enabledKennelTypes = enabledServices.filter((s) => s.group === 'BOARDING');
      let madeB = 0;
      const busyB = new Set(existingBoardings.filter((b) => b.checkOutDate >= today).map((b) => b.petId));
      const pool = pets.filter((p) => !busyB.has(p.petId));
      for (let i = 0; i < pool.length && futureBoardingCount + madeB < targetBoarding; i++) {
        const pet = pool[(i + (bp.key === 'CG' ? 5 : 15)) % pool.length];
        const matchingTypes = enabledKennelTypes.filter((kt) => (pet.species === 'CAT' ? kt.name.includes('mèo') : kt.name.includes('chó')));
        if (matchingTypes.length === 0) continue;
        const kt = matchingTypes[i % matchingTypes.length];
        const checkInDate = addDays(today, 2 + (i % 10));
        const checkOutDate = addDays(checkInDate, 1 + (i % 3));
        try {
          await call(recs[0].token, 'POST', '/api/boarding-bookings', { petId: pet.petId, branchId, kennelTypeId: kt.serviceId, checkInDate, checkOutDate });
          madeB++;
        } catch {
          // Bỏ qua nếu hết chuồng hoặc thú đang có đặt chỗ trùng ngày
        }
      }
      log(`  đặt chỗ lưu trú tương lai: +${madeB}`);
    }

    // Lịch hẹn tương lai
    const apptRes = await bookUpcomingAppointments(recs[0].token, branchId, enabledServices, pets, today, bp.key === 'CG' ? 14 : 10, bp.key === 'CG' ? 2 : 1, bp.key === 'CG' ? 10 : 20);
    log(`  lịch hẹn tương lai: +${apptRes.booked} BOOKED, ${apptRes.cancelled} CANCELLED`);

    // Đơn hàng online (COD qua API khách hàng + lễ tân xử lý)
    if (custToken && custAddressId) {
      const existingOnline = await listAll<{ onlineOrderId: number }>(recs[0].token, '/api/online-orders');
      if (existingOnline.length === 0) {
        if (bp.key === 'CG') {
          const c1 = await seedCodOrder(
            custToken, recs[0].token, branchId, custAddressId,
            [{ productId: productBySku.get('RC-MINI-2KG')!.productId, quantity: 1 }, { productId: productBySku.get('WK-PATE-85')!.productId, quantity: 3 }],
            'COMPLETED', 'Giao hàng nhanh', 'GHN-CG-001',
          );
          const c2 = await seedCodOrder(
            custToken, recs[0].token, branchId, custAddressId,
            [{ productId: productBySku.get('RC-INDOOR-CAT-2KG')!.productId, quantity: 1 }],
            'SHIPPED', 'Viettel Post', 'VTP-CG-002',
          );
          const c3 = await seedCodOrder(
            custToken, recs[0].token, branchId, custAddressId,
            [{ productId: productBySku.get('VONG-CO-S')!.productId, quantity: 2 }, { productId: productBySku.get('WK-PATE-85')!.productId, quantity: 5 }],
            'PROCESSING',
          );
          log(`  đơn online COD: ${c1} (COMPLETED), ${c2} (SHIPPED), ${c3} (PROCESSING)`);
        } else {
          const h1 = await seedCodOrder(
            custToken, recs[0].token, branchId, custAddressId,
            [{ productId: productBySku.get('PED-ADULT-BEEF-1.5KG')!.productId, quantity: 1 }, { productId: productBySku.get('WK-ADULT-TUNA-1.2KG')!.productId, quantity: 2 }],
            'DELIVERED', 'Giao hàng tiết kiệm', 'GHTK-HBT-001',
          );
          const h2 = await seedCodOrder(
            custToken, recs[0].token, branchId, custAddressId,
            [{ productId: productBySku.get('RC-PERSIAN-2KG')!.productId, quantity: 1 }],
            'PROCESSING',
          );
          log(`  đơn online COD: ${h1} (DELIVERED), ${h2} (PROCESSING)`);
        }
      }
    }
  }

  log('\nHoàn tất seed đa chi nhánh.');
}

main().catch((e) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}`);
  process.exitCode = 1;
});
