// Seed dev lịch hẹn (đợt 3, 24/11/2026): lễ tân đặt hộ lịch hẹn cho các thú chưa có lịch từ hôm nay trở đi (các ngày 1–10 tới, đủ dịch vụ khám và thẩm mỹ), rồi hủy vài lịch.
// Qua HTTP API của BE, nên BE tự áp giờ mở cửa, quota khung giờ và hạn chế đặt. Chạy SAU cli.ts, cli-customers.ts (cần nhiều thú) và cli-content.ts (cần dịch vụ):
//   cd FE && SEED_API_URL=http://localhost:8083 npx vite-node scripts/seed-dev/cli-appointments.ts
// Chạy lại được: thú đã có BẤT KỲ lịch hẹn nào từ hôm nay (kể cả đã hủy) thì bỏ qua, nên lịch đã hủy không bị đặt lại. Mã thoát: 0 xong; 1 lỗi giữa chừng.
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
    const p = await call<Page<T>>(token, 'GET', path, undefined, { ...params, page, size: 100 });
    out.push(...p.content);
    if (page + 1 >= p.totalPages) return out;
  }
}

/** Giờ mong muốn xoay vòng trong ngày; lấy khung trống đầu tiên từ giờ đó trở đi. */
const PREFERRED = ['08:00', '08:30', '09:00', '09:30', '10:00', '10:30', '11:00', '13:30', '14:00', '14:30', '15:00', '15:30', '16:00', '16:30'];
const NOTES = [undefined, undefined, 'Khách đến sớm 10 phút.', undefined, 'Thú hơi nhát, cần nhẹ nhàng.', undefined, 'Đã tiêm phòng đợt trước, mang theo sổ.', undefined];
/** Cứ mỗi CANCEL_EVERY lịch tạo mới thì hủy một lịch (để có lịch đã hủy). */
const CANCEL_EVERY = 9;

async function main(): Promise<void> {
  const today = vnToday();
  const desks = [SEED.branchStaff[0], SEED.branchStaff[1]]; // hai lễ tân luân phiên
  const tokens: string[] = [];
  for (const d of desks) tokens.push((await call<{ accessToken: string }>(null, 'POST', '/api/auth/login', { email: d.email, password })).accessToken);
  const desk = tokens[0];
  log(`Seed lịch hẹn: BE ${client.defaults.baseURL}, hôm nay ${today}`);

  const branches = await call<{ branchId: number }[] | Page<{ branchId: number }>>(null, 'GET', '/api/public/branches');
  const branchId = (Array.isArray(branches) ? branches : branches.content)[0].branchId;
  const services = (await call<{ content?: { serviceId: number; group: string; name: string }[] } | { serviceId: number; group: string; name: string }[]>(null, 'GET', '/api/public/services', undefined, { branchId }));
  const bookable = (Array.isArray(services) ? services : (services.content ?? [])).filter((s) => s.group !== 'BOARDING').sort((a, b) => a.serviceId - b.serviceId);
  if (bookable.length === 0) throw new Error('Chi nhánh chưa bật dịch vụ khám / thẩm mỹ nào');

  // Thú: gom theo các tìm tên chứa nguyên âm (GET /customers cần ít nhất một điều kiện), rồi đọc chi tiết từng khách.
  const customerIds = new Set<number>();
  for (const v of ['a', 'e', 'i', 'o', 'u', 'y']) for (const c of await listAll<{ customerId: number }>(desk, '/api/customers', { name: v })) customerIds.add(c.customerId);
  const pets: { petId: number; name: string }[] = [];
  for (const id of [...customerIds].sort((a, b) => a - b)) {
    const d = await call<{ pets: { petId: number; name: string; deceasedOn: string | null }[] }>(desk, 'GET', `/api/customers/${id}`);
    pets.push(...d.pets.filter((p) => p.deceasedOn === null));
  }
  pets.sort((a, b) => a.petId - b.petId);

  const booked = new Set((await listAll<{ petId: number }>(desk, '/api/appointments', { from: today, to: addDays(today, 40) })).map((a) => a.petId));
  const todo = pets.filter((p) => !booked.has(p.petId));
  log(`  ${pets.length} thú, ${booked.size} đã có lịch từ hôm nay, ${todo.length} thú cần đặt lịch; ${bookable.length} dịch vụ đặt được`);

  let made = 0;
  let cancelled = 0;
  const skipped: string[] = [];
  for (const [i, pet] of todo.entries()) {
    const service = bookable[i % bookable.length];
    const inDays = 1 + (i % 10);
    const token = tokens[i % tokens.length];
    let ok = false;
    for (let offset = inDays; offset <= inDays + 7 && !ok; offset++) {
      const slotDate = addDays(today, offset);
      const slots = await call<{ slotStart: string; status: string }[]>(token, 'GET', `/api/branches/${branchId}/available-slots`, undefined, { serviceId: service.serviceId, date: slotDate });
      const open = slots.filter((s) => s.status === 'AVAILABLE').map((s) => s.slotStart.slice(0, 5)).sort();
      const slotStart = open.find((t) => t >= PREFERRED[i % PREFERRED.length]) ?? open[open.length - 1];
      if (slotStart === undefined) continue;
      try {
        const created = await call<{ appointmentId: number }>(token, 'POST', '/api/appointments', { petId: pet.petId, branchId, serviceId: service.serviceId, slotDate, slotStart, ...(NOTES[i % NOTES.length] ? { note: NOTES[i % NOTES.length] } : {}) });
        made++;
        ok = true;
        if (made % CANCEL_EVERY === 0) {
          await call(token, 'POST', `/api/appointments/${created.appointmentId}/cancel`, { reason: 'Khách báo bận, hẹn lại sau.' });
          cancelled++;
        }
      } catch (e) {
        // Lịch của thú này bị BE từ chối (hạn chế đặt, dịch vụ không hợp loài…): ghi lại và sang thú khác, không dừng cả script.
        skipped.push(`${pet.name} (#${pet.petId}): ${e instanceof Error ? e.message.slice(0, 120) : String(e)}`);
        break;
      }
    }
    if (!ok && !skipped.some((s) => s.includes(`#${pet.petId})`))) skipped.push(`${pet.name} (#${pet.petId}): không còn khung trống trong 8 ngày`);
  }
  log(`  lịch hẹn mới: ${made} (trong đó ${cancelled} đã hủy); bỏ qua ${skipped.length}`);
  for (const s of skipped.slice(0, 12)) log(`    - ${s}`);

  const all = await listAll<{ status: string }>(desk, '/api/appointments', { from: today, to: addDays(today, 40) });
  const by = new Map<string, number>();
  for (const a of all) by.set(a.status, (by.get(a.status) ?? 0) + 1);
  log(`\nLịch hẹn từ hôm nay: ${[...by].map(([k, v]) => `${k} ${v}`).join(', ')} (tổng ${all.length})`);
  log(made > 0 || todo.length === 0 ? 'Xong.' : 'Không đặt được lịch nào: xem lý do ở trên.');
  if (todo.length > 0 && made === 0) process.exitCode = 1;
}

main().catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp (script bỏ qua thú đã có lịch).`);
  process.exitCode = 1;
});
