// Seed dev lưu trú (đợt 3, 24/11/2026): thêm chuồng (kể cả hai loại chuồng mới của cli-content.ts đang có 0 chuồng vật lý) và đặt chỗ lưu trú cho các ngày tới.
// Qua HTTP API của BE (BE tự áp công suất chuồng và cảnh báo thiếu mũi tiêm). Chạy SAU cli.ts, cli-customers.ts và cli-content.ts:
//   cd FE && SEED_API_URL=http://localhost:8083 npx vite-node scripts/seed-dev/cli-boarding.ts
// Chạy lại được: chuồng khóa theo mã; thú đã có đặt chỗ nào còn hiệu lực từ hôm nay (kể cả đã hủy) thì bỏ qua. Không nhận thú vào chuồng (cần đúng giờ mở cửa, xem cli-phase2.ts).
import axios, { isAxiosError } from 'axios';
import { DEV_PASSWORD, SEED } from './data';

const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 60_000 });
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;
const log = (line: string) => console.log(line);
const vnToday = () => new Date(Date.now() + 7 * 3_600_000).toISOString().slice(0, 10);
const addDays = (iso: string, n: number) => new Date(Date.parse(`${iso}T00:00:00Z`) + n * 86_400_000).toISOString().slice(0, 10);

async function call<T>(token: string | null, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  try {
    const res = await client.request({ method, url: path, data: body, params, headers: token ? { Authorization: `Bearer ${token}` } : undefined });
    return res.data.data as T;
  } catch (e) {
    if (isAxiosError(e)) throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    throw e;
  }
}
type Page<T> = { content: T[]; totalPages: number };
async function listAll<T>(token: string, path: string, params: object = {}): Promise<T[]> {
  const out: T[] = [];
  for (let page = 0; ; page++) {
    const p = await call<Page<T> | T[]>(token, 'GET', path, undefined, { ...params, page, size: 100 });
    if (Array.isArray(p)) return p;
    out.push(...p.content);
    if (page + 1 >= p.totalPages) return out;
  }
}

/** Chuồng thêm: hai loại chuồng mới 2 chuồng mỗi loại, và một chuồng cho mỗi loại cũ. */
const KENNELS = [
  { code: 'CV-01', type: 'Chuồng chó vừa', note: 'Sàn chống trượt, có quạt' },
  { code: 'CV-02', type: 'Chuồng chó vừa' },
  { code: 'PM-01', type: 'Phòng mèo rộng', note: 'Có cây leo và cửa sổ' },
  { code: 'PM-02', type: 'Phòng mèo rộng', note: 'Có đệm sưởi' },
  { code: 'CN-03', type: 'Chuồng chó nhỏ' },
  { code: 'CL-02', type: 'Chuồng chó lớn', note: 'Rộng, có quạt thông gió' },
  { code: 'CM-04', type: 'Chuồng mèo' },
];
const DOG_TYPES = ['Chuồng chó nhỏ', 'Chuồng chó vừa', 'Chuồng chó lớn'];
const CAT_TYPES = ['Chuồng mèo', 'Phòng mèo rộng'];
/** Số thú mỗi loài được đặt chỗ lưu trú (lần chạy đầu 20 chỗ; thêm các thú cũ đã có chỗ thì ít hơn). */
const MAX_PER_SPECIES = 20;

async function main(): Promise<void> {
  const today = vnToday();
  const login = async (email: string) => (await call<{ accessToken: string }>(null, 'POST', '/api/auth/login', { email, password })).accessToken;
  const bm = await login(SEED.branchManager.email);
  const desks = [await login(SEED.branchStaff[0].email), await login(SEED.branchStaff[1].email)];
  log(`Seed lưu trú: BE ${client.defaults.baseURL}, hôm nay ${today}`);

  const branches = await call<{ branchId: number }[] | Page<{ branchId: number }>>(null, 'GET', '/api/public/branches');
  const branchId = (Array.isArray(branches) ? branches : branches.content)[0].branchId;
  const pubServices = await call<{ serviceId: number; group: string; name: string }[] | Page<{ serviceId: number; group: string; name: string }>>(null, 'GET', '/api/public/services', undefined, { branchId, group: 'BOARDING' });
  const kennelType = new Map((Array.isArray(pubServices) ? pubServices : pubServices.content).filter((s) => s.group === 'BOARDING').map((s) => [s.name, s.serviceId]));

  // 1. Chuồng.
  const have = new Set((await call<{ code: string }[] | Page<{ code: string }>>(bm, 'GET', '/api/kennels').then((r) => (Array.isArray(r) ? r : r.content))).map((k) => k.code));
  let kennels = 0;
  for (const k of KENNELS) {
    if (have.has(k.code)) continue;
    const typeId = kennelType.get(k.type);
    if (typeId === undefined) throw new Error(`Chi nhánh chưa bật loại chuồng "${k.type}" (chạy cli-content.ts trước)`);
    await call(bm, 'POST', '/api/kennels', { kennelTypeId: typeId, code: k.code, ...(k.note ? { note: k.note } : {}) });
    kennels++;
  }
  log(`  chuồng mới: ${kennels}`);

  // 2. Thú theo loài (tìm khách theo nguyên âm, đọc chi tiết từng khách).
  const customerIds = new Set<number>();
  for (const v of ['a', 'e', 'i', 'o', 'u', 'y']) for (const c of await listAll<{ customerId: number }>(desks[0], '/api/customers', { name: v })) customerIds.add(c.customerId);
  const pets: { petId: number; name: string; species: string }[] = [];
  for (const id of [...customerIds].sort((a, b) => a - b)) {
    const d = await call<{ pets: { petId: number; name: string; species: string; deceasedOn: string | null }[] }>(desks[0], 'GET', `/api/customers/${id}`);
    pets.push(...d.pets.filter((p) => p.deceasedOn === null));
  }
  const busy = new Set((await listAll<{ petId: number; checkOutDate: string }>(desks[0], '/api/boarding-bookings')).filter((b) => b.checkOutDate >= today).map((b) => b.petId));
  // Trần theo loài: đã có đủ MAX_PER_SPECIES thú còn đặt chỗ từ hôm nay thì không đặt thêm (chạy lại không thêm gì).
  const pick = (species: string) => {
    const already = pets.filter((p) => p.species === species && busy.has(p.petId)).length;
    return pets.filter((p) => p.species === species && !busy.has(p.petId)).sort((a, b) => b.petId - a.petId).slice(0, Math.max(0, MAX_PER_SPECIES - already));
  };
  const plans = [
    ...pick('DOG').map((p, i) => ({ pet: p, type: DOG_TYPES[i % DOG_TYPES.length], j: Math.floor(i / DOG_TYPES.length) })),
    ...pick('CAT').map((p, i) => ({ pet: p, type: CAT_TYPES[i % CAT_TYPES.length], j: Math.floor(i / CAT_TYPES.length) })),
  ];

  // 3. Đặt chỗ: mỗi loại chuồng xếp cách nhau 4 ngày, ở 1–3 đêm, nên không chồng nhau trong cùng loại.
  let made = 0;
  const skipped: string[] = [];
  for (const [n, plan] of plans.entries()) {
    const nights = 1 + (n % 3);
    const checkIn = addDays(today, 2 + 4 * plan.j + (plan.type === 'Chuồng chó nhỏ' || plan.type === 'Chuồng mèo' ? 0 : 1));
    try {
      await call(desks[n % desks.length], 'POST', '/api/boarding-bookings', { petId: plan.pet.petId, branchId, kennelTypeId: kennelType.get(plan.type), checkInDate: checkIn, checkOutDate: addDays(checkIn, nights) });
      made++;
    } catch (e) {
      skipped.push(`${plan.pet.name} (#${plan.pet.petId}, ${plan.type}): ${e instanceof Error ? e.message.slice(0, 130) : String(e)}`);
    }
  }
  log(`  đặt chỗ mới: ${made}; bỏ qua ${skipped.length}`);
  for (const s of skipped.slice(0, 10)) log(`    - ${s}`);

  const all = await listAll<{ status: string }>(desks[0], '/api/boarding-bookings');
  const by = new Map<string, number>();
  for (const b of all) by.set(b.status, (by.get(b.status) ?? 0) + 1);
  log(`\nĐặt chỗ lưu trú: ${[...by].map(([k, v]) => `${k} ${v}`).join(', ')} (tổng ${all.length}); tổng chuồng ${have.size + kennels}`);
  if (plans.length > 0 && made === 0) process.exitCode = 1;
}

main().catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp (script bỏ qua phần đã có).`);
  process.exitCode = 1;
});
