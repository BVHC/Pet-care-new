// Ảnh phụ (gallery) cho sản phẩm có ảnh bìa từ Open Pet Food Facts (24/11/2026): mặt sau bao bì, thành phần, giá trị dinh dưỡng và các ảnh người đóng góp đã tải lên cho CÙNG sản phẩm.
// Nguồn: Open Pet Food Facts, giấy phép CC BY-SA 3.0 (https://openpetfoodfacts.org), ảnh sản phẩm (không phải ảnh bao bì Việt), nên ghi nguồn ở FE/public/products/SOURCES-GALLERY.md.
// Hai bước tách nhau, vì bước 2 cần BE đã có cột gallery_urls (Flyway V62):
//   1. Tải ảnh (không cần BE):  cd FE && npx vite-node scripts/seed-dev/cli-gallery.ts
//   2. Gắn vào sản phẩm (PATCH galleryUrls):  cd FE && SEED_API_URL=http://localhost:8083 npx vite-node scripts/seed-dev/cli-gallery.ts --apply
// Chạy lại được: sản phẩm đã có mục trong GALLERY.json thì bỏ qua bước tải; --apply chỉ PATCH khi danh sách ảnh phụ trên BE khác danh sách cần có.
// Ảnh lưu ở FE/public/products/<sku>-<n>.jpg, BE chỉ lưu đường dẫn tương đối `/products/...`.
import axios, { isAxiosError } from 'axios';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { DEV_PASSWORD, SEED } from './data';

const apply = process.argv.includes('--apply');
const MAX_EXTRA = 3; // ảnh phụ tối đa mỗi sản phẩm (BE cho 8)
const UA = 'PetCareDemoSeed/1.0 (do an tot nghiep, hoc tap; lien he: nhom PetCare)';
const OUT = join(process.cwd(), 'public', 'products');
const SOURCES = join(OUT, 'SOURCES.json');
const STATE = join(OUT, 'GALLERY.json');
const log = (line: string) => console.log(line);
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

interface Source { sku: string; provider: string; page: string }
interface Extra { sku: string; file: string; kind: string; page: string; author: string; license: string }
interface OffImage { imgid?: string; uploader?: string; sizes?: Record<string, unknown> }
interface OffProduct { code: string; images?: Record<string, OffImage>; image_ingredients_url?: string; image_nutrition_url?: string; image_packaging_url?: string }

/** Thư mục ảnh của một mã vạch: 13 số → 318/255/083/1383 (3-3-3-còn lại). */
const dirOf = (code: string) => (code.length > 8 ? `${code.slice(0, 3)}/${code.slice(3, 6)}/${code.slice(6, 9)}/${code.slice(9)}` : code);

async function fetchProduct(code: string): Promise<OffProduct | null> {
  const r = await axios.get('https://world.openpetfoodfacts.org/api/v2/product/' + code, {
    params: { fields: 'code,images,image_ingredients_url,image_nutrition_url,image_packaging_url' },
    headers: { 'User-Agent': UA }, timeout: 60_000,
  });
  return r.data.status === 1 ? (r.data.product as OffProduct) : null;
}

/** Ảnh đã được chọn làm bìa/thành phần/dinh dưỡng/bao bì (có imgid) và ảnh thô còn lại (khóa là số). */
function candidates(p: OffProduct): { kind: string; url: string; author: string }[] {
  const images = p.images ?? {};
  const base = `https://images.openpetfoodfacts.org/images/products/${dirOf(p.code)}`;
  const out: { kind: string; url: string; author: string }[] = [];
  const usedIds = new Set<string>();
  for (const [key, img] of Object.entries(images)) if (!/^\d+$/.test(key) && img.imgid) usedIds.add(String(img.imgid));
  for (const [kind, url] of [['thành phần', p.image_ingredients_url], ['dinh dưỡng', p.image_nutrition_url], ['bao bì', p.image_packaging_url]] as const) {
    if (url) out.push({ kind, url, author: 'Open Pet Food Facts contributors' });
  }
  // Ảnh thô theo số thứ tự tải lên; bỏ ảnh đã dùng làm bìa/thành phần/dinh dưỡng.
  for (const key of Object.keys(images).filter((k) => /^\d+$/.test(k)).sort((a, b) => Number(a) - Number(b))) {
    if (usedIds.has(key) || !images[key].sizes) continue;
    out.push({ kind: `ảnh đóng góp ${key}`, url: `${base}/${key}.400.jpg`, author: images[key].uploader ?? 'Open Pet Food Facts contributors' });
  }
  return out;
}

async function downloadAll(): Promise<void> {
  mkdirSync(OUT, { recursive: true });
  const covers: Source[] = JSON.parse(readFileSync(SOURCES, 'utf8'));
  const state: Extra[] = existsSync(STATE) ? JSON.parse(readFileSync(STATE, 'utf8')) : [];
  const done = new Set(state.map((s) => s.sku));
  const todo = covers.filter((c) => c.provider === 'OPFF' && !done.has(c.sku));
  log(`Gallery: ${todo.length} sản phẩm Open Pet Food Facts cần tải ảnh phụ, đã có ${done.size}`);
  for (const c of todo) {
    const code = c.page.split('/product/')[1];
    try {
      const product = await fetchProduct(code);
      await sleep(1500);
      if (!product) { log(`  ${c.sku}: không đọc được sản phẩm ${code}`); continue; }
      let n = 2; // -1 là ảnh bìa
      const added: Extra[] = [];
      for (const cand of candidates(product)) {
        if (added.length >= MAX_EXTRA) break;
        try {
          const res = await axios.get<ArrayBuffer>(cand.url, { responseType: 'arraybuffer', headers: { 'User-Agent': UA }, timeout: 60_000 });
          if (res.data.byteLength < 3000) continue; // ảnh trống / biểu tượng
          const file = `${c.sku.toLowerCase()}-${n}.jpg`;
          writeFileSync(join(OUT, file), Buffer.from(res.data));
          added.push({ sku: c.sku, file, kind: cand.kind, page: c.page, author: cand.author, license: 'CC BY-SA 3.0' });
          n++;
          await sleep(500);
        } catch { /* ảnh không tải được thì bỏ qua ảnh đó */ }
      }
      // Ghi cả sản phẩm không có ảnh phụ (mảng rỗng đánh dấu bằng một mục file '') để lần sau không hỏi lại.
      state.push(...(added.length > 0 ? added : [{ sku: c.sku, file: '', kind: 'không có ảnh phụ', page: c.page, author: '', license: '' }]));
      writeFileSync(STATE, JSON.stringify(state, null, 1));
      log(`  ${c.sku}: ${added.length} ảnh phụ (${added.map((a) => a.kind).join(', ')})`);
    } catch (e) {
      log(`  ${c.sku}: LỖI ${e instanceof Error ? e.message.slice(0, 100) : String(e)}`);
    }
  }
  const real = state.filter((s) => s.file);
  const lines = [
    '# Nguồn ảnh phụ (gallery) sản phẩm', '',
    'Ảnh phụ do người đóng góp Open Pet Food Facts tải lên cho đúng sản phẩm đó (bản thị trường châu Âu), giấy phép CC BY-SA 3.0, https://openpetfoodfacts.org. Ảnh bìa xem `SOURCES.md`.', '',
    '| Tệp | Loại | Tác giả | Trang sản phẩm | Giấy phép |', '|---|---|---|---|---|',
    ...real.map((s) => `| ${s.file} | ${s.kind} | ${s.author} | ${s.page} | ${s.license} |`), '',
  ];
  writeFileSync(join(OUT, 'SOURCES-GALLERY.md'), lines.join('\n'));
  log(`Đã tải ${real.length} ảnh phụ cho ${new Set(real.map((s) => s.sku)).size} sản phẩm; ghi nguồn ở SOURCES-GALLERY.md`);
}

const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 60_000 });
async function call<T>(token: string, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  try {
    return (await client.request({ method, url: path, data: body, params, headers: { Authorization: `Bearer ${token}` } })).data.data as T;
  } catch (e) {
    if (isAxiosError(e)) throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    throw e;
  }
}

async function applyAll(): Promise<void> {
  const state: Extra[] = JSON.parse(readFileSync(STATE, 'utf8'));
  const bySku = new Map<string, string[]>();
  for (const s of state.filter((x) => x.file)) bySku.set(s.sku, [...(bySku.get(s.sku) ?? []), `/products/${s.file}`]);
  const token = (await client.post('/api/auth/login', { email: SEED.superManager.email, password: process.env.SEED_PASSWORD || DEV_PASSWORD })).data.data.accessToken as string;
  log(`Gắn ảnh phụ: BE ${client.defaults.baseURL}, ${bySku.size} sản phẩm`);
  let changed = 0;
  for (const [sku, urls] of bySku) {
    const page = await call<{ content: { productId: number; sku: string; galleryUrls?: string[] }[] }>(token, 'GET', '/api/products', undefined, { q: sku, size: 20 });
    const product = page.content.find((p) => p.sku === sku);
    if (!product) { log(`  ${sku}: không thấy sản phẩm trên BE`); continue; }
    if (JSON.stringify(product.galleryUrls ?? []) === JSON.stringify(urls)) continue;
    await call(token, 'PATCH', `/api/products/${product.productId}`, { galleryUrls: urls });
    changed++;
    log(`  ${sku}: ${urls.length} ảnh phụ`);
  }
  log(`Xong: ${changed} sản phẩm đổi, ${bySku.size - changed} đã đúng.`);
}

(apply ? applyAll() : downloadAll()).catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp.`);
  process.exitCode = 1;
});
