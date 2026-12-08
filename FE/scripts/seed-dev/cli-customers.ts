// Seed dev khách hàng và thú cưng (customer-v1): 30 khách tại quầy với 55 thú cưng, do hai lễ tân tạo luân phiên.
// Mọi thứ đi qua HTTP API của BE (POST /api/customers, POST /api/customers/{id}/pets). Chạy SAU seed giai đoạn 1 (cli.ts):
//   cd FE && npx vite-node scripts/seed-dev/cli-customers.ts
// Cấu hình bằng biến môi trường (cùng tên với cli.ts): SEED_API_URL (mặc định http://localhost:8081), SEED_PASSWORD (mặc định Petcare@2026).
// Chạy lại được nhiều lần: khách khóa bằng SĐT (kèm họ tên để chặn nhầm khách có sẵn), thú khóa bằng tên trong cùng chủ. Mỗi lần chạy đọc lại
// trạng thái từ API, nên chạy dở rồi chạy lại chỉ bổ sung phần thiếu. Lần thứ hai trở đi phải in "Số lần ghi: 0".
// Hợp đồng chỉ cho lễ tân ghi họ tên, SĐT, email của khách và hồ sơ thú cưng; ghi chú, địa chỉ (/me/addresses), cân nặng (chủ tự khai)
// và ảnh (photoUrl phải là URL thật) không thuộc quyền lễ tân hoặc không có trường, nên script không bịa thêm.
// Mã thoát: 0 xong và khớp kỳ vọng; 1 lỗi (chạy lại để làm tiếp); 2 từ chối trước khi ghi gì (dữ liệu trong script lỗi, hoặc SĐT đã thuộc
// khách khác); 3 xong nhưng bộ khách / thú của script khác kỳ vọng (ai đó đã sửa dữ liệu).
import axios, { isAxiosError } from 'axios';
import { DEV_PASSWORD, SEED, SEED_EMAIL_DOMAIN, type CustomerSeed, type PetSeed, type Species } from './data';

const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 30_000 });
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;

/** Số khách / thú đã có trong DB demo trước script này (đếm lúc viết), dùng để so tổng cuối cùng. */
const BASELINE = { customers: 12, pets: 17 };

const vnToday = () => new Date(Date.now() + 7 * 3_600_000).toISOString().slice(0, 10);

const P = (species: Species, name: string, sex: PetSeed['sex'], breed: string, birthDate: string | undefined, color: string, neutered?: boolean, estimated?: boolean): PetSeed => ({
  name,
  species,
  sex,
  breed,
  ...(birthDate && { birthDate }),
  ...(estimated && { birthDateEstimated: true }),
  color,
  ...(neutered === undefined ? {} : { isNeutered: neutered }),
});
const dog = (...a: [string, PetSeed['sex'], string, string | undefined, string, boolean?, boolean?]) => P('DOG', ...a);
const cat = (...a: [string, PetSeed['sex'], string, string | undefined, string, boolean?, boolean?]) => P('CAT', ...a);
const K = (local: string) => `${local}@khach.${SEED_EMAIL_DOMAIN}`;

const RAW: CustomerSeed[] = [
  { fullName: 'Nguyễn Hoàng Yến', phone: '0903482117', email: K('hoang.yen'), pets: [
    dog('Mít', 'MALE', 'Corgi', '2022-03-18', 'Vàng trắng', true),
    dog('Xoài', 'FEMALE', 'Corgi', '2023-07-02', 'Vàng trắng', false),
    cat('Cốm', 'FEMALE', 'Mèo Anh lông ngắn', '2021-11-05', 'Xám xanh', true),
  ] },
  { fullName: 'Trần Đức Thịnh', phone: '0918265340', email: 'thinh.tran.1990@gmail.com', pets: [
    dog('Gấu', 'MALE', 'Alaska', '2020-01-20', 'Nâu đỏ', false),
    dog('Lúa', 'FEMALE', 'Alaska', '2021-06-06', 'Xám trắng', true),
  ] },
  { fullName: 'Lê Phương Thảo', phone: '0976318025', email: K('phuongthao.le'), pets: [
    cat('Pudding', 'FEMALE', 'Mèo Ba Tư', '2019-09-12', 'Trắng', true),
    cat('Sữa', 'MALE', 'Mèo Ba Tư', '2020-02-14', 'Kem', true, true),
  ] },
  { fullName: 'Phạm Văn Cường', phone: '0937701254', pets: [
    dog('Sói', 'MALE', 'Becgie', '2017-05-09', 'Đen vàng', true, true),
    cat('Kiki', 'FEMALE', 'Mèo ta', '2023-12-24', 'Tam thể', true, true),
  ] },
  { fullName: 'Đặng Thị Bích Ngọc', phone: '0386527419', email: 'ngoc.bich.dang@gmail.com', pets: [
    dog('Lisa', 'FEMALE', 'Poodle', '2021-04-25', 'Nâu', false),
    dog('Tí', 'MALE', 'Poodle', '2021-04-25', 'Nâu', true),
  ] },
  { fullName: 'Bùi Quang Huy', phone: '0942869031', email: K('huy.bui'), pets: [
    dog('Max', 'MALE', 'Golden Retriever', '2019-06-30', 'Vàng', true),
    dog('Bella', 'FEMALE', 'Labrador', '2020-12-08', 'Vàng kem', true),
    cat('Mun', 'MALE', 'Mèo ta', '2024-03-11', 'Đen', false, true),
  ] },
  { fullName: 'Võ Thị Kim Anh', phone: '0989154736', pets: [
    cat('Misa', 'FEMALE', 'Munchkin', '2023-10-22', 'Trắng cam', false),
    cat('Nacho', 'MALE', 'Munchkin', '2024-04-04', 'Vàng kem', false),
  ] },
  { fullName: 'Hồ Minh Khang', phone: '0775460892', email: 'khang.ho.dev@gmail.com', pets: [
    cat('Kuro', 'MALE', 'Mèo Anh lông ngắn', '2022-08-16', 'Đen', true),
    cat('Shiro', 'MALE', 'Mèo Anh lông ngắn', '2022-08-16', 'Trắng', true),
  ] },
  { fullName: 'Ngô Thanh Tùng', phone: '0908734561', pets: [] },
  { fullName: 'Dương Thùy Linh', phone: '0961827340', email: K('thuylinh.duong'), pets: [
    cat('Luna', 'FEMALE', 'Maine Coon', '2023-01-09', 'Nâu vằn', false),
    cat('Simba', 'MALE', 'Maine Coon', '2024-05-27', 'Cam', false),
  ] },
  { fullName: 'Lý Gia Bảo', phone: '0334906275', pets: [
    dog('Bin', 'MALE', 'Pug', '2024-09-14', 'Vàng kem', false),
    dog('Tít', 'MALE', 'Pug', '2025-06-21', 'Đen', false),
  ] },
  { fullName: 'Phan Thị Hồng Nhung', phone: '0902375816', email: 'nhung.phan@gmail.com', pets: [
    dog('Tôm', 'MALE', 'Chihuahua', '2018-02-02', 'Nâu', true, true),
    dog('Cà Phê', 'FEMALE', 'Chihuahua', '2019-10-19', 'Nâu socola', true),
    cat('Nấm', 'FEMALE', 'Mèo ta', '2025-04-03', 'Tam thể', false, true),
  ] },
  { fullName: 'Trương Công Danh', phone: '0914683207', pets: [
    dog('Ngáo', 'MALE', 'Husky', '2021-12-01', 'Xám trắng', true),
    dog('Lốc', 'FEMALE', 'Husky', '2023-04-17', 'Đen trắng', true),
  ] },
  { fullName: 'Huỳnh Mỹ Duyên', phone: '0983021674', email: K('duyen.huynh'), pets: [
    cat('Cam', 'FEMALE', 'Scottish Fold', '2022-06-18', 'Xám', true),
    cat('Chanh', 'MALE', 'Scottish Fold', '2022-06-18', 'Xám xanh', false),
  ] },
  { fullName: 'Vũ Đình Khoa', phone: '0356829140', email: 'khoa.vu1995@gmail.com', pets: [
    dog('Đô', 'MALE', 'Bulldog Pháp', '2020-07-07', 'Nâu vằn', true),
    dog('Heo', 'FEMALE', 'Bulldog Pháp', '2021-03-30', 'Trắng đốm', false),
  ] },
  { fullName: 'Đỗ Thị Mai Hương', phone: '0932650478', pets: [] },
  { fullName: 'Nguyễn Văn Sơn', phone: '0906148293', pets: [
    dog('Vện', 'MALE', 'Chó ta', '2015-08-10', 'Đen vằn', false, true),
  ] },
  { fullName: 'Trần Ngọc Bảo Châu', phone: '0972941386', email: K('baochau.tran'), pets: [
    dog('Coco', 'FEMALE', 'Shih Tzu', '2022-10-11', 'Trắng nâu', true),
    dog('Milo', 'MALE', 'Maltese', '2023-02-26', 'Trắng', false),
  ] },
  { fullName: 'Lâm Quốc Việt', phone: '0868317059', email: 'viet.lam.vn@gmail.com', pets: [
    dog('Hachi', 'MALE', 'Shiba Inu', '2023-11-30', 'Nâu đỏ', false),
  ] },
  { fullName: 'Mai Thị Thanh Tâm', phone: '0392574861', email: K('thanhtam.mai'), pets: [
    cat('Tũn', 'MALE', 'Mèo mướp', '2020-05-15', 'Mướp vằn', true, true),
    cat('Na', 'FEMALE', 'Mèo ta', '2021-09-09', 'Tam thể', true, true),
    cat('Sushi', 'MALE', 'Mèo Xiêm', '2024-01-18', 'Kem nâu', false),
  ] },
  { fullName: 'Cao Xuân Trường', phone: '0948205713', pets: [
    dog('Bắp', 'MALE', 'Samoyed', '2022-12-12', 'Trắng', false),
    dog('Tuyết', 'FEMALE', 'Samoyed', '2024-02-02', 'Trắng', false),
  ] },
  { fullName: 'Đinh Thị Lan Phương', phone: '0985416092', email: 'lanphuong.dinh@gmail.com', pets: [
    dog('Pom', 'FEMALE', 'Phốc sóc', '2025-03-08', 'Cam', false),
  ] },
  { fullName: 'Tạ Minh Triết', phone: '0901957283', pets: [
    cat('Ú', 'MALE', 'Mèo Anh lông dài', '2021-01-27', 'Xám', true),
    cat('Béo', 'MALE', 'Mèo Anh lông ngắn', '2019-11-03', 'Xám xanh', true, true),
    cat('Mận', 'FEMALE', 'Ragdoll', '2024-08-21', 'Trắng kem', false),
  ] },
  { fullName: 'Lưu Bích Thủy', phone: '0924860317', email: K('bichthuy.luu'), pets: [
    dog('Bống', 'FEMALE', 'Phú Quốc', '2022-01-14', 'Vàng vằn', true),
    dog('Sóc', 'MALE', 'Phú Quốc', '2023-05-20', 'Nâu vằn', false),
  ] },
  { fullName: 'Châu Anh Đức', phone: '0378142956', email: 'duc.chau@gmail.com', pets: [
    dog('Lạp Xưởng', 'MALE', 'Dachshund', '2020-09-09', 'Nâu đỏ', true),
  ] },
  { fullName: 'Hà Phương Nam', phone: '0965230847', pets: [
    cat('Mập', 'MALE', 'Mèo Anh lông ngắn', undefined, 'Xám xanh'),
    cat('Dâu', 'FEMALE', 'Bengal', '2025-07-19', 'Vàng đốm', false),
  ] },
  { fullName: 'Kiều Thị Ánh Tuyết', phone: '0919374025', email: K('anhtuyet.kieu'), pets: [
    cat('Ki', 'FEMALE', 'Mèo Xiêm', '2018-08-08', 'Kem nâu', true, true),
    cat('Mi', 'FEMALE', 'Russian Blue', '2026-06-15', 'Xám xanh'),
  ] },
  { fullName: 'Thái Hữu Phước', phone: '0346981257', pets: [
    dog('Đậu', 'MALE', 'Poodle', '2026-04-02', 'Nâu đỏ', false, true),
  ] },
  { fullName: 'Quách Thị Diễm My', phone: '0957086431', email: 'diemmy.quach@gmail.com', pets: [
    cat('Nu', 'UNKNOWN', 'Mèo ta', '2026-09-01', 'Trắng đen', undefined, true),
    dog('Lì', 'MALE', 'Chó ta', '2025-01-10', 'Đen', false, true),
  ] },
  { fullName: 'Tô Văn Hiệp', phone: '0399647125', pets: [
    dog('Khoai', 'MALE', 'Golden Retriever', '2016-02-14', 'Vàng đậm', true, true),
  ] },
];
// Chuẩn hóa NFC cả bộ dữ liệu: tên tiếng Việt có hai dạng Unicode, BE lưu đúng dạng được gửi nên so khớp lần chạy sau phải cùng dạng.
const CUSTOMERS: CustomerSeed[] = JSON.parse(JSON.stringify(RAW).normalize('NFC'));
const EXPECTED_PETS = CUSTOMERS.reduce((n, c) => n + c.pets.length, 0);

const log = (line: string) => console.log(line);
const norm = (s: string) => s.trim().normalize('NFC');
let writes = 0;

async function call<T>(token: string | null, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  for (let attempt = 0; ; attempt++) {
    try {
      const res = await client.request({ method, url: path, data: body, params, headers: token ? { Authorization: `Bearer ${token}` } : undefined });
      if (method !== 'GET' && token) writes++; // đăng nhập (token null) không phải ghi dữ liệu
      return res.data.data as T;
    } catch (e) {
      if (!isAxiosError(e)) throw e;
      // 429 chỉ có ở đăng nhập (RateLimitFilter, 30 lần / phút / IP, dùng chung với agent khác): đợi theo Retry-After rồi thử lại.
      if (e.response?.status === 429 && attempt < 3) {
        await new Promise((r) => setTimeout(r, (Number(e.response?.headers['retry-after']) || 5) * 1000));
        continue;
      }
      throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    }
  }
}

interface PetBrief { petId: number; name: string; species: Species; deceased: boolean }
interface SearchItem { customerId: number; fullName: string; phone?: string; pets: PetBrief[] }
interface Page<T> { content: T[]; totalPages: number }
interface PetResponse { petId: number; name: string; species: Species; sex: string; breed?: string; birthDate?: string; birthDateEstimated: boolean; isNeutered?: boolean }
interface Detail { customer: { customerId: number; fullName: string; phone?: string; email?: string; createdChannel: string }; pets: PetResponse[] }
interface Desk { token: string; name: string }

async function searchAll(token: string, params: object): Promise<SearchItem[]> {
  const out: SearchItem[] = [];
  for (let page = 0; ; page++) {
    const p = await call<Page<SearchItem>>(token, 'GET', '/api/customers', undefined, { ...params, page, size: 100 });
    out.push(...p.content);
    if (page + 1 >= p.totalPages) return out;
  }
}

/** Dữ liệu trong script phải hợp lệ trước khi chạm API (BE sẽ từ chối nhưng khi đó có thể đã ghi dở). */
function validateData(today: string): string[] {
  const errors: string[] = [];
  const phones = new Set<string>();
  const emails = new Set<string>();
  for (const c of CUSTOMERS) {
    if (!/^0\d{9}$/.test(c.phone)) errors.push(`SĐT sai định dạng: ${c.fullName} ${c.phone}`);
    if (phones.has(c.phone)) errors.push(`SĐT trùng trong script: ${c.phone}`);
    phones.add(c.phone);
    if (c.email !== undefined) {
      if (c.email !== c.email.toLowerCase()) errors.push(`Email phải chữ thường: ${c.email}`);
      if (emails.has(c.email)) errors.push(`Email trùng trong script: ${c.email}`);
      emails.add(c.email);
    }
    const names = new Set<string>();
    for (const p of c.pets) {
      const key = norm(p.name).toLowerCase();
      if (names.has(key)) errors.push(`Tên thú trùng trong cùng chủ: ${c.fullName} / ${p.name}`);
      names.add(key);
      if (p.birthDate !== undefined && (!/^\d{4}-\d{2}-\d{2}$/.test(p.birthDate) || p.birthDate > today)) errors.push(`Ngày sinh sai hoặc ở tương lai: ${p.name} ${p.birthDate}`);
      if (p.birthDateEstimated && p.birthDate === undefined) errors.push(`Ước lượng ngày sinh nhưng không có ngày sinh: ${p.name}`);
    }
  }
  return errors;
}

async function login(email: string, name: string): Promise<Desk> {
  const d = await call<{ accessToken: string }>(null, 'POST', '/api/auth/login', { email, password });
  return { token: d.accessToken, name };
}

async function main(): Promise<void> {
  const today = vnToday();
  const dataErrors = validateData(today);
  if (dataErrors.length > 0) {
    console.error(`Dữ liệu trong script lỗi, chưa ghi gì:\n  ${dataErrors.join('\n  ')}`);
    process.exitCode = 2;
    return;
  }
  const desks: Desk[] = [];
  for (const s of SEED.branchStaff.filter((x) => x.role === 'RECEPTIONIST')) desks.push(await login(s.email, s.fullName));
  log(`Seed khách và thú cưng: BE ${client.defaults.baseURL}, ${CUSTOMERS.length} khách, ${EXPECTED_PETS} thú, ${desks.length} lễ tân (${desks.map((d) => d.name).join(', ')})`);

  // 1. Chỉ đọc: khách đã có theo SĐT. SĐT thuộc hồ sơ khác họ tên thì dừng trước khi ghi gì, để khỏi gắn thú vào nhầm người.
  const existing = new Map<string, SearchItem>();
  const conflicts: string[] = [];
  for (const c of CUSTOMERS) {
    const hits = await searchAll(desks[0].token, { phone: c.phone });
    const same = hits.find((h) => norm(h.fullName) === c.fullName);
    if (same) existing.set(c.phone, same);
    else if (hits.length > 0) conflicts.push(`${c.phone}: script là "${c.fullName}", DB đã có "${hits.map((h) => h.fullName).join('", "')}"`);
  }
  if (conflicts.length > 0) {
    console.error(`SĐT đã thuộc khách khác, chưa ghi gì:\n  ${conflicts.join('\n  ')}`);
    process.exitCode = 2;
    return;
  }

  // 2. Ghi: tạo khách thiếu, rồi thêm thú thiếu (so theo tên đã chuẩn hóa NFC).
  let newCustomers = 0;
  let newPets = 0;
  const ids = new Map<string, number>();
  for (const [i, c] of CUSTOMERS.entries()) {
    const desk = desks[i % desks.length];
    const hit = existing.get(c.phone);
    let id = hit?.customerId;
    if (id === undefined) {
      const created = await call<{ customer: { customerId: number }; duplicatePhoneProfiles: unknown[] }>(desk.token, 'POST', '/api/customers', {
        fullName: c.fullName,
        phone: c.phone,
        ...(c.email === undefined ? {} : { email: c.email }),
      });
      id = created.customer.customerId;
      newCustomers++;
      if (created.duplicatePhoneProfiles.length > 0) log(`  cảnh báo BR-KH-10: SĐT ${c.phone} trùng ${created.duplicatePhoneProfiles.length} hồ sơ khác`);
    }
    ids.set(c.phone, id);
    const havePets = new Set((hit?.pets ?? []).map((p) => norm(p.name).toLowerCase()));
    let added = 0;
    for (const pet of c.pets) {
      if (havePets.has(pet.name.toLowerCase())) continue;
      await call(desk.token, 'POST', `/api/customers/${id}/pets`, pet);
      newPets++;
      added++;
    }
    if (hit === undefined || added > 0) log(`  ${hit === undefined ? 'khách mới' : 'bổ sung thú'}: ${c.fullName} (${c.phone}) ${added}/${c.pets.length} thú, ${desk.name}`);
  }
  log(`\nĐã tạo ${newCustomers} khách và ${newPets} thú. Số lần ghi: ${writes}.`);

  // 3. Tự kiểm bộ của script: từng khách đọc lại theo mã, so họ tên, SĐT, email, kênh COUNTER và hồ sơ từng thú.
  let mismatch = 0;
  const bad = (what: string) => {
    mismatch++;
    log(`  KHÁC   ${what}`);
  };
  for (const c of CUSTOMERS) {
    const d = await call<Detail>(desks[0].token, 'GET', `/api/customers/${ids.get(c.phone)}`);
    if (norm(d.customer.fullName) !== c.fullName || d.customer.phone !== c.phone || (d.customer.email ?? undefined) !== c.email || d.customer.createdChannel !== 'COUNTER') bad(`hồ sơ ${c.fullName} (${c.phone})`);
    if (d.pets.length !== c.pets.length) bad(`${c.fullName}: ${d.pets.length} thú, kỳ vọng ${c.pets.length}`);
    for (const p of c.pets) {
      const got = d.pets.find((x) => norm(x.name) === p.name);
      const ok = got && got.species === p.species && got.sex === p.sex && (got.breed ?? undefined) === p.breed && (got.birthDate ?? undefined) === p.birthDate && got.birthDateEstimated === (p.birthDateEstimated ?? false) && (got.isNeutered ?? undefined) === p.isNeutered;
      if (!ok) bad(`${c.fullName} / ${p.name}: ${got ? 'thông tin khác dữ liệu seed' : 'không thấy'}`);
    }
  }
  log(`Bộ của script: ${mismatch === 0 ? `ok, ${CUSTOMERS.length} khách / ${EXPECTED_PETS} thú đúng từng trường` : `${mismatch} chỗ khác kỳ vọng`}`);

  // 4. Tổng toàn DB theo API: GET /customers cần ít nhất một điều kiện và tìm tên theo "chứa", nên gộp các tìm theo nguyên âm
  // (mọi họ tên tiếng Việt có ít nhất một). Hồ sơ đã gộp (merged) cũng được trả, nên con số này khớp SQL count(*).
  const all = new Map<number, SearchItem>();
  for (const v of ['a', 'e', 'i', 'o', 'u', 'y']) for (const h of await searchAll(desks[0].token, { name: v })) all.set(h.customerId, h);
  const totalPets = [...all.values()].reduce((n, h) => n + h.pets.length, 0);
  const expect = { customers: BASELINE.customers + CUSTOMERS.length, pets: BASELINE.pets + EXPECTED_PETS };
  log(`Tổng theo API: ${all.size} khách / ${totalPets} thú; kỳ vọng ${expect.customers} / ${expect.pets} (${BASELINE.customers} / ${BASELINE.pets} có sẵn + ${CUSTOMERS.length} / ${EXPECTED_PETS} của script).`);
  if (all.size !== expect.customers || totalPets !== expect.pets) log('  (tổng khác kỳ vọng: DB có thêm hoặc bớt khách / thú ngoài script này, không phải lỗi của script nếu bộ của script ở trên là ok)');

  if (mismatch > 0) process.exitCode = 3;
  else log('\nXong, khớp kỳ vọng.');
}

main().catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nSố lần ghi trước khi lỗi: ${writes}. Chạy lại để làm tiếp (script bỏ qua phần đã có).`);
  process.exitCode = 1;
});
