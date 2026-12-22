// Ảnh bìa + ảnh phụ cho MỌI sản phẩm còn thiếu ảnh thật (24/11/2026), nguồn Pixabay (Pixabay Content License; Hiến cho phép dùng header trình duyệt CHỈ cho Pixabay).
// Ảnh khớp LOẠI hàng (không phải đúng mẫu): mỗi luật (tiền tố SKU) có một từ tìm + các biểu thức thẻ bắt buộc. Một lượt tìm / luật, kết quả dùng chung cho các SKU cùng luật.
// Hai bước tách nhau:
//   1. Tải ảnh:  cd FE && PIXABAY_KEY=... SEED_API_URL=http://localhost:8082 npx vite-node scripts/seed-dev/cli-pixabay.ts
//      Thứ tự: ảnh bìa mọi SKU (thuốc, vaccine, thực phẩm chức năng làm cuối), rồi ảnh phụ. Chạy lại được: ghi trạng thái sau MỖI ảnh.
//   2. Gắn vào sản phẩm:  ... cli-pixabay.ts --apply   (PATCH imageUrl cho SKU có ảnh bìa mới, galleryUrls = ảnh phụ trong GALLERY.json).
// Ảnh Pixabay đã duyệt là xấu ghi vào scripts/seed-dev/pix-reject.json (mảng id); script không chọn lại. Dừng sau 3 lần 429 liên tiếp (chạy lại sau).
import axios, { isAxiosError } from 'axios';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { DEV_PASSWORD, SEED } from './data';
import { LAST, ruleOf } from './pix-rules';

const apply = process.argv.includes('--apply');
const OUT = join(process.cwd(), 'public', 'products');
const SOURCES = join(OUT, 'SOURCES.json');
const GALLERY = join(OUT, 'GALLERY.json');
const REJECT = join(process.cwd(), 'scripts', 'seed-dev', 'pix-reject.json');
const EXTRAS_PER_SKU = 2; // ảnh phụ Pixabay thêm cho mỗi SKU (ảnh phụ OPFF đã có thì vẫn thêm nếu SKU chưa đủ 3)
const MAX_GALLERY = 3;
const log = (line: string) => console.log(line);
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));
const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 60_000 });

interface Source { sku: string; provider: string; title: string; page: string; author: string; license: string; query?: string; file: string; pixId?: number }
interface Extra { sku: string; file: string; kind: string; page: string; author: string; license: string; provider?: string; pixId?: number }
interface Prod { productId: number; sku: string; name: string; imageUrl?: string | null; isPrescription: boolean; isActive: boolean; galleryUrls?: string[] }
interface Hit { id: number; tags: string; pageURL: string; webformatURL: string; user: string; imageWidth: number; imageHeight: number }

const BROWSER_HEADERS = { 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36', Accept: 'application/json,text/plain,image/*,*/*', 'Accept-Language': 'en-US,en;q=0.9' };
let consecutive429 = 0;
async function pixFetch(url: string): Promise<Response> {
  for (let attempt = 0; ; attempt++) {
    const res = await fetch(url, { headers: BROWSER_HEADERS });
    if (res.status !== 429) { consecutive429 = 0; return res; }
    consecutive429++;
    if (consecutive429 >= 3 || attempt >= 2) throw new Error('Pixabay 429 liên tiếp, dừng (chạy lại sau vài phút)');
    await sleep(30_000 * (attempt + 1));
  }
}

const readJson = <T>(p: string, d: T): T => (existsSync(p) ? (JSON.parse(readFileSync(p, 'utf8')) as T) : d);
const idOf = (page: string) => Number(/-(\d+)\/?$/.exec(page)?.[1] ?? NaN);

const cache = new Map<string, Hit[]>();
async function search(query: string): Promise<Hit[]> {
  if (cache.has(query)) return cache.get(query)!;
  const key = process.env.PIXABAY_KEY;
  if (!key) throw new Error('Thiếu PIXABAY_KEY trong môi trường');
  const qs = new URLSearchParams({ key, q: query, image_type: 'photo', per_page: '100', safesearch: 'true', order: 'popular', min_width: '640' });
  const res = await pixFetch(`https://pixabay.com/api/?${qs}`);
  if (!res.ok) throw new Error(`Pixabay HTTP ${res.status}`);
  const hits = (((await res.json()) as { hits?: Hit[] }).hits ?? []).filter((h) => h.imageWidth >= 640 && h.imageHeight >= 400);
  cache.set(query, hits);
  await sleep(2000);
  return hits;
}

async function downloadPhase(): Promise<void> {
  mkdirSync(OUT, { recursive: true });
  const sources = readJson<Source[]>(SOURCES, []);
  const gallery = readJson<Extra[]>(GALLERY, []);
  const rejected = new Set(readJson<number[]>(REJECT, []));
  const used = new Set<number>([...sources, ...gallery].map((s) => s.pixId ?? idOf(s.page)).filter((n) => Number.isFinite(n)));
  for (const r of rejected) used.add(r);
  const token = (await client.post('/api/auth/login', { email: SEED.superManager.email, password: process.env.SEED_PASSWORD || DEV_PASSWORD })).data.data.accessToken as string;
  const products: Prod[] = [];
  for (let page = 0; ; page++) {
    const r = (await client.get('/api/products', { params: { page, size: 100 }, headers: { Authorization: `Bearer ${token}` } })).data.data as { content: Prod[]; totalPages: number };
    products.push(...r.content);
    if (page + 1 >= r.totalPages) break;
  }
  const items = products.filter((p) => p.isActive && !p.isPrescription).sort((a, b) => Number(LAST.test(a.sku)) - Number(LAST.test(b.sku)) || a.sku.localeCompare(b.sku));
  const hasCover = new Set(sources.map((s) => s.sku));
  log(`Pixabay: ${items.length} sản phẩm, ${hasCover.size} đã có ảnh bìa thật, ${gallery.filter((g) => g.file).length} ảnh phụ`);
  const save = () => { writeFileSync(SOURCES, JSON.stringify(sources, null, 1)); writeFileSync(GALLERY, JSON.stringify(gallery, null, 1)); };
  const pickFor = async (rule: [string, string, RegExp[]], n: number): Promise<Hit[]> => {
    const hits = (await search(rule[1])).filter((h) => !used.has(h.id) && rule[2].every((re) => re.test(h.tags.toLowerCase())));
    return hits.slice(0, n);
  };
  const grab = async (h: Hit, file: string) => {
    const res = await pixFetch(h.webformatURL);
    if (!res.ok) throw new Error(`Tải ảnh HTTP ${res.status}`);
    writeFileSync(join(OUT, file), Buffer.from(await res.arrayBuffer()));
    used.add(h.id);
    await sleep(5000);
  };
  const missed: string[] = [];

  // 1. Ảnh bìa
  for (const p of items) {
    if (hasCover.has(p.sku)) continue;
    const rule = ruleOf(p.sku);
    if (!rule) { missed.push(`${p.sku}: chưa có luật`); continue; }
    try {
      const [h] = await pickFor(rule, 1);
      if (!h) { missed.push(`${p.sku}: không có ảnh hợp thẻ (${rule[1]})`); continue; }
      const file = `${p.sku.toLowerCase()}.jpg`;
      await grab(h, file);
      sources.push({ sku: p.sku, provider: 'Pixabay', title: h.tags, page: h.pageURL, author: h.user, license: 'Pixabay Content License', query: rule[1], file, pixId: h.id });
      hasCover.add(p.sku);
      save();
      log(`  bìa ${p.sku} <- ${h.id} (${h.tags.slice(0, 50)})`);
    } catch (e) { missed.push(`${p.sku}: ${e instanceof Error ? e.message.slice(0, 100) : String(e)}`); if (String(e).includes('429')) break; }
  }

  // 2. Ảnh phụ: SKU có ảnh bìa Pixabay/Commons, hoặc OPFF chưa đủ ảnh phụ
  for (const p of items) {
    if (!hasCover.has(p.sku)) continue;
    const have = gallery.filter((g) => g.sku === p.sku && g.file);
    // Đồ ăn có ảnh bìa OPFF đã có ảnh phụ thật của đúng sản phẩm: không thêm ảnh minh họa chung (tránh nhầm hãng).
    if (sources.find((s) => s.sku === p.sku)?.provider === 'OPFF' && have.length > 0) continue;
    if (have.length >= MAX_GALLERY || gallery.some((g) => g.sku === p.sku && g.provider === 'Pixabay')) continue;
    const rule = ruleOf(p.sku);
    if (!rule) continue;
    try {
      const picks = await pickFor(rule, Math.min(EXTRAS_PER_SKU, MAX_GALLERY - have.length));
      let n = 2 + have.length;
      if (picks.length === 0) { missed.push(`${p.sku}: không có ảnh phụ hợp thẻ`); continue; }
      for (const h of picks) {
        const file = `${p.sku.toLowerCase()}-${n}.jpg`;
        await grab(h, file);
        gallery.push({ sku: p.sku, file, kind: 'ảnh minh họa cùng loại', page: h.pageURL, author: h.user, license: 'Pixabay Content License', provider: 'Pixabay', pixId: h.id });
        n++;
        save();
        log(`  phụ ${p.sku}-${n - 1} <- ${h.id}`);
      }
    } catch (e) { missed.push(`${p.sku} (phụ): ${e instanceof Error ? e.message.slice(0, 100) : String(e)}`); if (String(e).includes('429')) break; }
  }

  // Ghi nguồn
  const rows = [...sources].sort((a, b) => a.sku.localeCompare(b.sku));
  writeFileSync(join(OUT, 'SOURCES.md'), [
    '# Nguồn ảnh sản phẩm demo', '',
    'Ảnh đồ ăn có thương hiệu: Open Pet Food Facts (https://openpetfoodfacts.org, cộng đồng đóng góp, CC BY-SA 3.0). Ảnh đồ dùng và hàng không thương hiệu: Pixabay (Pixabay Content License, https://pixabay.com/service/license-summary/) và Wikimedia Commons (CC0, miền công cộng, CC BY hoặc CC BY-SA, theo từng ảnh).',
    'Chỉ để minh họa trong đồ án; ảnh khớp LOẠI hàng, không phải đúng mẫu hay đúng bao bì. Tác giả và giấy phép từng ảnh ở bảng dưới.', '',
    '| SKU | File | Nguồn | Tên / mô tả | Tác giả | Giấy phép | Trang gốc |', '|---|---|---|---|---|---|---|',
    ...rows.map((r) => `| ${r.sku} | ${r.file} | ${r.provider} | ${r.title.replace(/\|/g, '/')} | ${r.author.replace(/\|/g, '/').slice(0, 60)} | ${r.license} | ${r.page} |`),
  ].join('\n') + '\n');
  const real = gallery.filter((g) => g.file);
  writeFileSync(join(OUT, 'SOURCES-GALLERY.md'), [
    '# Nguồn ảnh phụ (gallery) sản phẩm', '',
    'Ảnh phụ đồ ăn có thương hiệu: do người đóng góp Open Pet Food Facts tải lên cho đúng sản phẩm đó (bản thị trường châu Âu, CC BY-SA 3.0, https://openpetfoodfacts.org). Ảnh phụ khác: Pixabay (Pixabay Content License), ảnh minh họa CÙNG LOẠI hàng, không phải cùng một món. Ảnh bìa xem `SOURCES.md`.', '',
    '| Tệp | Loại | Tác giả | Trang gốc | Giấy phép |', '|---|---|---|---|---|',
    ...real.map((s) => `| ${s.file} | ${s.kind} | ${s.author} | ${s.page} | ${s.license} |`), '',
  ].join('\n'));
  log(`\nẢnh bìa thật: ${hasCover.size}/${items.length}; ảnh phụ: ${real.length}; chưa có: ${missed.length}`);
  for (const m of missed.slice(0, 60)) log(`  - ${m}`);
}

async function call<T>(token: string, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  try {
    return (await client.request({ method, url: path, data: body, params, headers: { Authorization: `Bearer ${token}` } })).data.data as T;
  } catch (e) {
    if (isAxiosError(e)) throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    throw e;
  }
}

async function applyPhase(): Promise<void> {
  const sources = readJson<Source[]>(SOURCES, []);
  const gallery = readJson<Extra[]>(GALLERY, []);
  const token = (await client.post('/api/auth/login', { email: SEED.superManager.email, password: process.env.SEED_PASSWORD || DEV_PASSWORD })).data.data.accessToken as string;
  const products = new Map<string, Prod>();
  for (let page = 0; ; page++) {
    const r = await call<{ content: Prod[]; totalPages: number }>(token, 'GET', '/api/products', undefined, { page, size: 100 });
    for (const p of r.content) products.set(p.sku, p);
    if (page + 1 >= r.totalPages) break;
  }
  const galleryOf = new Map<string, string[]>();
  for (const g of gallery.filter((x) => x.file)) galleryOf.set(g.sku, [...(galleryOf.get(g.sku) ?? []), `/products/${g.file}`]);
  let covers = 0;
  let galleries = 0;
  for (const s of sources) {
    const p = products.get(s.sku);
    if (!p) continue;
    const want = `/products/${s.file}`;
    const urls = galleryOf.get(s.sku) ?? [];
    const body: { imageUrl?: string; galleryUrls?: string[] } = {};
    if (p.imageUrl !== want) body.imageUrl = want;
    if (JSON.stringify(p.galleryUrls ?? []) !== JSON.stringify(urls.slice(0, 8)) && urls.length > 0) body.galleryUrls = urls.slice(0, 8);
    if (Object.keys(body).length === 0) continue;
    await call(token, 'PATCH', `/api/products/${p.productId}`, body);
    if (body.imageUrl) covers++;
    if (body.galleryUrls) galleries++;
    log(`  ${s.sku}: ${body.imageUrl ? 'bìa ' : ''}${body.galleryUrls ? `${body.galleryUrls.length} ảnh phụ` : ''}`);
  }
  log(`Xong: ${covers} ảnh bìa mới, ${galleries} danh sách ảnh phụ đổi.`);
}

(apply ? applyPhase() : downloadPhase()).catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp.`);
  process.exitCode = 1;
});
