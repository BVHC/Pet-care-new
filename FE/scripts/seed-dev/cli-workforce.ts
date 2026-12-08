// Seed dev nhân sự (workforce-v1, T66): ca làm việc, đăng ký ca theo tuần, phân ca của quản lý, yêu cầu nghỉ / đổi ca (đủ 4 trạng thái),
// ghi vắng đột xuất, hủy phân ca. Mọi thứ đi qua HTTP API của BE nên BE tự áp business rule. Chạy SAU seed giai đoạn 1 (cli.ts), BE phải có V60, V61:
//   cd FE && npx vite-node scripts/seed-dev/cli-workforce.ts
// Cấu hình bằng biến môi trường (cùng tên với cli.ts): SEED_API_URL (mặc định http://localhost:8081), SEED_PASSWORD (mặc định Petcare@2026).
// Chạy lại được nhiều lần: ca, phân ca, yêu cầu đã có thì bỏ qua; tuần đã có đăng ký thì không ghi đè. API không cho phân ca ngày quá khứ nên không có lịch sử cũ.
// Mã thoát: 0 xong và khớp kỳ vọng; 1 lỗi giữa chừng (chạy lại để làm tiếp); 3 xong nhưng thống kê tuần khác kỳ vọng (ai đó đã sửa dữ liệu).
import axios, { isAxiosError } from 'axios';
import { DEV_PASSWORD, SEED } from './data';

const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 30_000 });
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;

const vnToday = () => new Date(Date.now() + 7 * 3_600_000).toISOString().slice(0, 10);
const addDays = (iso: string, n: number) => new Date(Date.parse(`${iso}T00:00:00Z`) + n * 86_400_000).toISOString().slice(0, 10);
const mondayOf = (iso: string) => addDays(iso, -((new Date(`${iso}T00:00:00Z`).getUTCDay() + 6) % 7));

async function call<T>(token: string | null, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  try {
    const res = await client.request({ method, url: path, data: body, params, headers: token ? { Authorization: `Bearer ${token}` } : undefined });
    return res.data.data as T;
  } catch (e) {
    if (isAxiosError(e)) throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    throw e;
  }
}

interface Definition { shiftDefinitionId: number; name: string; active: boolean }
interface Assignment { shiftAssignmentId: number; staffId: number; shiftDefinitionId: number; workDate: string; status: string }
interface ShiftRequestRow { requesterId: number; workDate: string; type: string }
interface Page<T> { content: T[]; totalPages: number }
interface Summary { staffId: number; staffName: string; shiftCount: number; requiredShifts: number; meetsRequirement: boolean }
interface Who { token: string; id: number; name: string }

const SHIFTS = [
  { name: 'Ca sáng', startTime: '07:30', endTime: '12:00' },
  { name: 'Ca chiều', startTime: '13:00', endTime: '17:30' },
  { name: 'Ca hành chính', startTime: '08:00', endTime: '17:00' },
  { name: 'Ca tối', startTime: '17:30', endTime: '21:00' },
];
const RETIRED = { name: 'Ca đêm cũ', startTime: '21:00', endTime: '23:00' };

/** Mẫu một tuần của từng nhân viên: [tên ca, các ngày trong tuần (0 = thứ Hai)]. Mỗi mẫu đúng 10 ca, không chồng giờ (định mức [CFG] 10). */
const PATTERNS: Record<string, [string, number[]][]> = {
  'mai.le': [['Ca sáng', [0, 1, 2, 3, 4]], ['Ca chiều', [0, 1, 2, 3, 4]]],
  'anh.pham': [['Ca sáng', [1, 2, 3, 4, 5]], ['Ca chiều', [1, 2, 3, 4, 5]]],
  'khoi.vo': [['Ca sáng', [0, 1, 2, 3, 4, 5]], ['Ca chiều', [0, 1, 2, 3]]],
  'hang.dang': [['Ca chiều', [0, 1, 2, 3, 4]], ['Ca tối', [0, 1, 2, 3, 4]]],
  'tai.bui': [['Ca hành chính', [0, 1, 2, 3, 4, 5]], ['Ca tối', [0, 1, 2, 3]]],
};
/** Tuần tới (1), tuần kế (2), tuần thứ ba (3) tính từ tuần hiện tại, nhân viên tự đăng ký. Tài bỏ tuần 3; Lan không tự đăng ký (quản lý phân hộ). */
const REGISTER_WEEKS: Record<string, number[]> = { 'mai.le': [1, 2, 3], 'anh.pham': [1, 2, 3], 'khoi.vo': [1, 2, 3], 'hang.dang': [1, 2, 3], 'tai.bui': [1, 2] };
/** Thống kê tuần tới kỳ vọng sau khi seed xong: số ca SCHEDULED mỗi người (Hằng 9 vì một yêu cầu nghỉ đã duyệt; Lan 4 vì chỉ có ca quản lý phân). */
const EXPECTED_NEXT_WEEK: Record<string, number> = { 'mai.le': 10, 'anh.pham': 10, 'khoi.vo': 10, 'hang.dang': 9, 'tai.bui': 10, 'lan.ngo': 4 };

const local = (email: string) => email.split('@')[0];
const log = (line: string) => console.log(line);

async function login(email: string, name: string): Promise<Who> {
  const d = await call<{ accessToken: string; account: { id: number } }>(null, 'POST', '/api/auth/login', { email, password });
  return { token: d.accessToken, id: d.account.id, name };
}

async function listAll<T>(token: string, path: string, params: object): Promise<T[]> {
  const out: T[] = [];
  for (let page = 0; ; page++) {
    const p = await call<Page<T>>(token, 'GET', path, undefined, { ...params, page, size: 100 });
    out.push(...p.content);
    if (page + 1 >= p.totalPages) return out;
  }
}

async function main(): Promise<void> {
  const today = vnToday();
  const thisMon = mondayOf(today);
  const nextMon = addDays(thisMon, 7);
  const manager = await login(SEED.branchManager.email, SEED.branchManager.fullName);
  const staff: Record<string, Who> = {};
  for (const s of SEED.branchStaff) staff[local(s.email)] = await login(s.email, s.fullName);
  log(`Seed nhân sự: BE ${client.defaults.baseURL}, hôm nay ${today}, tuần này bắt đầu ${thisMon}`);

  // 1. Ca làm việc: 4 ca đang dùng và 1 ca đã ngừng dùng (tạo rồi ngừng, vì ca không xóa được).
  const defs = new Map((await call<Definition[]>(manager.token, 'GET', '/api/shift-definitions')).map((d) => [d.name, d]));
  for (const s of [...SHIFTS, RETIRED]) {
    if (defs.has(s.name)) continue;
    const created = await call<Definition>(manager.token, 'POST', '/api/shift-definitions', s);
    if (s === RETIRED) await call(manager.token, 'PATCH', `/api/shift-definitions/${created.shiftDefinitionId}`, { active: false });
    defs.set(s.name, created);
    log(`  ca: tạo "${s.name}"${s === RETIRED ? ' (đã ngừng dùng)' : ''}`);
  }
  const shiftId = (name: string) => defs.get(name)!.shiftDefinitionId;

  // 2. Nhân viên tự đăng ký ca theo tuần (#15): tuần đã có ca thì bỏ qua, không ghi đè.
  for (const [key, weeks] of Object.entries(REGISTER_WEEKS)) {
    for (const w of weeks) {
      const weekStart = addDays(thisMon, 7 * w);
      const now = await call<{ shiftCount: number }>(staff[key].token, 'GET', `/api/me/shift-registrations/${weekStart}`);
      if (now.shiftCount > 0) continue;
      const items = PATTERNS[key].flatMap(([shift, days]) => days.map((d) => ({ workDate: addDays(weekStart, d), shiftDefinitionId: shiftId(shift) })));
      await call(staff[key].token, 'PUT', `/api/me/shift-registrations/${weekStart}`, { items });
      log(`  đăng ký tuần ${weekStart}: ${staff[key].name} ${items.length} ca`);
    }
  }

  // 3. Quản lý phân hộ (#5): tuần này (tuần đã quá hạn đăng ký, chỉ từ hôm nay) và lịch riêng của Lan.
  const range = { from: thisMon, to: addDays(thisMon, 27) };
  const keyOf = (staffId: number, date: string, shift: number) => `${staffId}|${date}|${shift}`;
  const existing = await listAll<Assignment>(manager.token, '/api/shift-assignments', range);
  const have = new Set(existing.map((a) => keyOf(a.staffId, a.workDate, a.shiftDefinitionId)));
  // Lan chỉ có một ca mỗi ngày và yêu cầu đổi ca đã duyệt làm đổi ca của chị: khóa theo ngày để chạy lại không tạo thêm ca cũ.
  const haveDay = new Set(existing.map((a) => `${a.staffId}|${a.workDate}`));
  const plan: [string, string, string][] = []; // [nhân viên, ca, ngày]
  for (const [key, pattern] of Object.entries(PATTERNS)) {
    for (const [shift, days] of pattern) for (const d of days) plan.push([key, shift, addDays(thisMon, d)]);
  }
  for (const d of [2, 3, 4]) plan.push(['lan.ngo', 'Ca chiều', addDays(thisMon, d)]);
  for (const d of [0, 1, 2, 3]) plan.push(['lan.ngo', 'Ca sáng', addDays(nextMon, d)]);
  for (const d of [0, 1, 2, 3, 4]) plan.push(['lan.ngo', 'Ca hành chính', addDays(nextMon, 7 + d)]);
  let assigned = 0;
  for (const [key, shift, date] of plan) {
    const done = key === 'lan.ngo' ? haveDay.has(`${staff[key].id}|${date}`) : have.has(keyOf(staff[key].id, date, shiftId(shift)));
    if (date < today || done) continue;
    await call(manager.token, 'POST', '/api/shift-assignments', { staffId: staff[key].id, shiftDefinitionId: shiftId(shift), workDate: date });
    assigned++;
  }
  log(`  phân ca hộ: ${assigned} ca mới`);

  // 4. Yêu cầu nghỉ / đổi ca đủ 4 trạng thái, trên ca tuần tới (còn xa hơn 24 giờ).
  const mine = async (key: string) => call<Assignment[]>(staff[key].token, 'GET', '/api/me/shift-assignments', undefined, { from: nextMon, to: addDays(nextMon, 6) });
  const sent = new Set<string>();
  for (const status of ['PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN']) {
    for (const r of await listAll<ShiftRequestRow>(manager.token, '/api/shift-requests', { status })) sent.add(`${r.requesterId}|${r.workDate}|${r.type}`);
  }
  type Outcome = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN';
  const requests: { key: string; day: number; shift: string; type: 'LEAVE' | 'SWAP'; target?: string; reason: string; outcome: Outcome; note?: string }[] = [
    { key: 'anh.pham', day: 2, shift: 'Ca chiều', type: 'LEAVE', reason: 'Đưa mẹ đi khám bệnh, xin nghỉ ca chiều.', outcome: 'PENDING' },
    { key: 'khoi.vo', day: 5, shift: 'Ca sáng', type: 'SWAP', target: 'Ca hành chính', reason: 'Sáng hôm đó có buổi họp phụ huynh, xin đổi sang ca hành chính.', outcome: 'PENDING' },
    { key: 'hang.dang', day: 3, shift: 'Ca tối', type: 'LEAVE', reason: 'Việc gia đình.', outcome: 'APPROVED' },
    { key: 'tai.bui', day: 1, shift: 'Ca hành chính', type: 'LEAVE', reason: 'Xin nghỉ đi du lịch.', outcome: 'REJECTED', note: 'Tuần đó thiếu người trực, vui lòng chọn ngày khác.' },
    { key: 'mai.le', day: 4, shift: 'Ca chiều', type: 'LEAVE', reason: 'Xin nghỉ nửa ngày.', outcome: 'WITHDRAWN' },
    { key: 'lan.ngo', day: 1, shift: 'Ca sáng', type: 'SWAP', target: 'Ca chiều', reason: 'Sáng có lịch khám cá nhân, xin đổi sang ca chiều.', outcome: 'APPROVED' },
  ];
  for (const r of requests) {
    const date = addDays(nextMon, r.day);
    if (sent.has(`${staff[r.key].id}|${date}|${r.type}`)) continue;
    const target = (await mine(r.key)).find((a) => a.workDate === date && a.shiftDefinitionId === shiftId(r.shift));
    if (!target) throw new Error(`Không thấy ca "${r.shift}" ngày ${date} của ${staff[r.key].name} để gửi yêu cầu`);
    const created = await call<{ shiftRequestId: number }>(staff[r.key].token, 'POST', '/api/me/shift-requests', {
      shiftAssignmentId: target.shiftAssignmentId,
      type: r.type,
      ...(r.target && { targetShiftDefinitionId: shiftId(r.target) }),
      reason: r.reason,
    });
    const id = created.shiftRequestId;
    if (r.outcome === 'APPROVED') await call(manager.token, 'POST', `/api/shift-requests/${id}/approve`);
    else if (r.outcome === 'REJECTED') await call(manager.token, 'POST', `/api/shift-requests/${id}/reject`, { decisionNote: r.note });
    else if (r.outcome === 'WITHDRAWN') await call(staff[r.key].token, 'POST', `/api/me/shift-requests/${id}/withdraw`);
    log(`  yêu cầu ${r.type} ${r.outcome}: ${staff[r.key].name}, ${date}`);
  }

  // 5. Ghi vắng đột xuất cho một ca của hôm nay và hủy một ca tối chưa làm của Hằng (chỉ khi chưa có).
  const todays = (await listAll<Assignment>(manager.token, '/api/shift-assignments', { from: today, to: today, status: 'SCHEDULED' })).sort((a, b) => a.shiftAssignmentId - b.shiftAssignmentId);
  const absentAlready = (await listAll<Assignment>(manager.token, '/api/shift-assignments', { from: today, to: today, status: 'ABSENT' })).length > 0;
  if (!absentAlready && todays.length > 0) {
    await call(manager.token, 'POST', `/api/shift-assignments/${todays[0].shiftAssignmentId}/absent`, { reason: 'Không đến, không báo trước.' });
    log(`  vắng đột xuất: phân ca #${todays[0].shiftAssignmentId} (${today})`);
  }
  const cancelledAlready = (await listAll<Assignment>(manager.token, '/api/shift-assignments', { from: thisMon, to: addDays(thisMon, 6), status: 'CANCELLED', staffId: staff['hang.dang'].id })).length > 0;
  const toCancel = (await listAll<Assignment>(manager.token, '/api/shift-assignments', { from: addDays(today, 1), to: addDays(thisMon, 6), status: 'SCHEDULED', staffId: staff['hang.dang'].id })).find((a) => a.shiftDefinitionId === shiftId('Ca tối'));
  if (!cancelledAlready && toCancel) {
    await call(manager.token, 'POST', `/api/shift-assignments/${toCancel.shiftAssignmentId}/cancel`, { reason: 'Chi nhánh đóng cửa sớm để bảo trì điện.' });
    log(`  hủy phân ca: #${toCancel.shiftAssignmentId} (${toCancel.workDate})`);
  }

  // 6. Tự kiểm: thống kê tuần tới (#16) phải khớp kỳ vọng.
  const summary = await call<Summary[]>(manager.token, 'GET', '/api/shift-weekly-summaries', undefined, { weekStart: nextMon });
  log(`\nThống kê tuần ${nextMon}:`);
  let mismatch = 0;
  for (const [key, expected] of Object.entries(EXPECTED_NEXT_WEEK)) {
    const row = summary.find((s) => s.staffId === staff[key].id);
    const ok = row?.shiftCount === expected;
    if (!ok) mismatch++;
    log(`  ${ok ? 'ok     ' : 'KHÁC   '} ${staff[key].name}: ${row?.shiftCount ?? '(không thấy)'} / ${row?.requiredShifts ?? '?'} ca${row?.meetsRequirement ? ' (đạt)' : ' (chưa đạt)'}, kỳ vọng ${expected}`);
  }
  if (mismatch > 0) {
    log(`\n${mismatch} dòng khác kỳ vọng: dữ liệu đã bị sửa tay hoặc seed chạy trên DB không còn nguyên trạng.`);
    process.exitCode = 3;
  } else log('\nXong, khớp kỳ vọng.');
}

main().catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp (script bỏ qua phần đã có).`);
  process.exitCode = 1;
});
