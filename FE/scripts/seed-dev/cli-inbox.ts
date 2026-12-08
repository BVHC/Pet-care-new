// Nhập ảnh sản phẩm do NGƯỜI cung cấp (24/11/2026), khi nguồn tự động bị chặn.
//   1. Danh sách còn thiếu:  cd FE && SEED_API_URL=http://localhost:8082 npx vite-node scripts/seed-dev/cli-inbox.ts --list   (ghi D:/Do-an/.c2-tmp/final2/DANH-SACH-ANH-CAN.md)
//   2. Bỏ ảnh vào FE/public/products/_inbox/ đặt tên <SKU>.jpg (ảnh bìa) và <SKU>-2.jpg, <SKU>-3.jpg (ảnh phụ), đuôi jpg/jpeg/png/webp, không phân biệt hoa thường.
//   3. Nhập:  ... cli-inbox.ts   (chuyển ảnh sang FE/public/products/, ghi SOURCES.json / GALLERY.json với nguồn "Nhóm cung cấp"), rồi gắn vào sản phẩm:  ... cli-pixabay.ts --apply
//   Hoặc từ bảng liên kết ảnh do AI khác tìm (CSV: sku,slot,image_url,page_url,author,license; slot = cover | 2 | 3 …):  ... cli-inbox.ts --csv <đường dẫn.csv>
//      Script tải ảnh về, bỏ dòng thiếu giấy phép, báo dòng tải lỗi; rồi cli-pixabay.ts --apply.
// Ảnh phải là ảnh nhóm có quyền dùng (tự chụp, ảnh của hãng cho phép, hoặc giấy phép mở); ghi nguồn thật vào SOURCES.json nếu khác mặc định.
import axios from 'axios';
import { existsSync, mkdirSync, readFileSync, readdirSync, renameSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { DEV_PASSWORD, SEED } from './data';
import { LAST, ruleOf } from './pix-rules';

const OUT = join(process.cwd(), 'public', 'products');
const INBOX = join(OUT, '_inbox');
const SOURCES = join(OUT, 'SOURCES.json');
const GALLERY = join(OUT, 'GALLERY.json');
const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 60_000 });
interface Prod { sku: string; name: string; categoryId: number; imageUrl?: string | null; isPrescription: boolean; isActive: boolean }
const readJson = <T>(p: string, d: T): T => (existsSync(p) ? (JSON.parse(readFileSync(p, 'utf8')) as T) : d);

async function products(): Promise<Prod[]> {
  const token = (await client.post('/api/auth/login', { email: SEED.superManager.email, password: process.env.SEED_PASSWORD || DEV_PASSWORD })).data.data.accessToken as string;
  const out: Prod[] = [];
  for (let page = 0; ; page++) {
    const r = (await client.get('/api/products', { params: { page, size: 100 }, headers: { Authorization: `Bearer ${token}` } })).data.data as { content: Prod[]; totalPages: number };
    out.push(...r.content);
    if (page + 1 >= r.totalPages) return out;
  }
}

/** Tách một dòng CSV có thể có dấu ngoặc kép. */
function csvRow(line: string): string[] {
  const out: string[] = [];
  let cur = '';
  let q = false;
  for (const ch of line) {
    if (ch === '"') q = !q;
    else if (ch === ',' && !q) { out.push(cur.trim()); cur = ''; } else cur += ch;
  }
  out.push(cur.trim());
  return out;
}

async function fromCsv(path: string, all: Prod[]): Promise<void> {
  const sources = readJson<Record<string, unknown>[]>(SOURCES, []);
  const gallery = readJson<Record<string, unknown>[]>(GALLERY, []);
  const skuOf = new Map(all.map((p) => [p.sku.toLowerCase(), p.sku]));
  const rows = readFileSync(path, 'utf8').split(/\r?\n/).filter((l) => l.trim()).map(csvRow);
  if (rows[0]?.[0]?.toLowerCase() === 'sku') rows.shift();
  const bad: string[] = [];
  let covers = 0;
  let extras = 0;
  for (const [skuRaw, slotRaw, url, page, author, license] of rows) {
    const sku = skuOf.get((skuRaw ?? '').toLowerCase());
    const slot = (slotRaw ?? '').toLowerCase();
    if (!sku || !/^(cover|bia|[2-8])$/.test(slot) || !/^https?:\/\//.test(url ?? '') || !license) { bad.push(`${skuRaw}/${slotRaw}: dòng thiếu hoặc sai (cần sku, slot, image_url, license)`); continue; }
    try {
      const res = await axios.get<ArrayBuffer>(url, { responseType: 'arraybuffer', headers: { 'User-Agent': 'PetCareDemoSeed/1.0 (do an tot nghiep, hoc tap; lien he: nhom PetCare)', Accept: 'image/*' }, timeout: 60_000 });
      const type = String(res.headers['content-type'] ?? '');
      if (!type.startsWith('image/') || res.data.byteLength < 8000) { bad.push(`${sku}/${slot}: không phải ảnh hợp lệ (${type}, ${res.data.byteLength} byte)`); continue; }
      const ext = type.includes('png') ? 'png' : type.includes('webp') ? 'webp' : 'jpg';
      const cover = slot === 'cover' || slot === 'bia';
      const file = `${sku.toLowerCase()}${cover ? '' : `-${slot}`}.${ext}`;
      writeFileSync(join(OUT, file), Buffer.from(res.data));
      const src = { sku, provider: 'Nhóm cung cấp (liên kết do AI tìm)', title: 'Ảnh minh họa', page: page ?? '', author: author ?? '', license, file };
      if (cover) { sources.push(src); covers++; } else { gallery.push({ ...src, kind: 'ảnh minh họa' }); extras++; }
      await new Promise((r) => setTimeout(r, 1500));
    } catch (e) { bad.push(`${sku}/${slot}: ${e instanceof Error ? e.message.slice(0, 80) : String(e)}`); }
  }
  writeFileSync(SOURCES, JSON.stringify(sources, null, 1));
  writeFileSync(GALLERY, JSON.stringify(gallery, null, 1));
  console.log(`Đã tải ${covers} ảnh bìa, ${extras} ảnh phụ từ CSV; lỗi/bỏ qua ${bad.length}`);
  for (const b of bad.slice(0, 40)) console.log(`  - ${b}`);
}

async function main(): Promise<void> {
  const all = (await products()).filter((p) => p.isActive && !p.isPrescription);
  const sources = readJson<{ sku: string }[]>(SOURCES, []);
  if (process.argv.includes('--list')) {
    const have = new Set(sources.map((s) => s.sku));
    const missing = all.filter((p) => !have.has(p.sku)).sort((a, b) => Number(LAST.test(a.sku)) - Number(LAST.test(b.sku)) || a.sku.localeCompare(b.sku));
    const lines = ['# Sản phẩm còn thiếu ảnh bìa thật', '', `Tổng ${missing.length} sản phẩm. Đặt tên tệp ảnh bìa \`<SKU>.jpg\`, ảnh phụ \`<SKU>-2.jpg\`, \`<SKU>-3.jpg\`, bỏ vào \`FE/public/products/_inbox/\`, rồi chạy \`cli-inbox.ts\`.`, '',
      '| SKU | Tên | Từ khóa tìm ảnh gợi ý | Tên tệp ảnh bìa |', '|---|---|---|---|',
      ...missing.map((p) => `| ${p.sku} | ${p.name} | ${ruleOf(p.sku)?.[1] ?? p.name} | ${p.sku}.jpg |`), ''];
    const withGallery = new Set(readJson<{ sku: string; file: string }[]>(GALLERY, []).filter((g) => g.file).map((g) => g.sku));
    const noGallery = all.filter((p) => have.has(p.sku) && !withGallery.has(p.sku)).sort((a, b) => a.sku.localeCompare(b.sku));
    lines.push('# Đã có ảnh bìa thật nhưng chưa có ảnh phụ', '', `Tổng ${noGallery.length} sản phẩm; cần ảnh phụ \`<SKU>-2.jpg\`, \`<SKU>-3.jpg\`.`, '', '| SKU | Tên | Từ khóa tìm ảnh gợi ý |', '|---|---|---|', ...noGallery.map((p) => `| ${p.sku} | ${p.name} | ${ruleOf(p.sku)?.[1] ?? p.name} |`), '');
    writeFileSync('D:/Do-an/.c2-tmp/final2/DANH-SACH-ANH-CAN.md', lines.join('\n'));
    console.log(`Đã ghi DANH-SACH-ANH-CAN.md: ${missing.length} sản phẩm còn thiếu.`);
    return;
  }
  const csvAt = process.argv.indexOf('--csv');
  if (csvAt > 0) { await fromCsv(process.argv[csvAt + 1], all); return; }
  mkdirSync(INBOX, { recursive: true });
  const skuOf = new Map(all.map((p) => [p.sku.toLowerCase(), p.sku]));
  const gallery = readJson<Record<string, unknown>[]>(GALLERY, []);
  let covers = 0;
  let extras = 0;
  const bad: string[] = [];
  for (const f of readdirSync(INBOX)) {
    const m = /^(.+?)(?:-([2-9]))?\.(jpe?g|png|webp)$/i.exec(f);
    const sku = m ? skuOf.get(m[1].toLowerCase()) : undefined;
    if (!m || !sku) { bad.push(f); continue; }
    const ext = m[3].toLowerCase() === 'jpeg' ? 'jpg' : m[3].toLowerCase();
    const file = `${sku.toLowerCase()}${m[2] ? `-${m[2]}` : ''}.${ext}`;
    renameSync(join(INBOX, f), join(OUT, file));
    const src = { sku, provider: 'Nhóm cung cấp', title: 'Ảnh do nhóm đồ án cung cấp', page: '', author: 'Nhóm đồ án', license: 'Nhóm tự cung cấp, kiểm tra bản quyền trước khi công bố', file };
    if (m[2]) { gallery.push({ ...src, kind: 'ảnh do nhóm cung cấp' }); extras++; } else { sources.push(src); covers++; }
  }
  writeFileSync(SOURCES, JSON.stringify(sources, null, 1));
  writeFileSync(GALLERY, JSON.stringify(gallery, null, 1));
  console.log(`Đã nhập ${covers} ảnh bìa, ${extras} ảnh phụ.${bad.length ? ` Không nhận ra tên tệp (không khớp SKU): ${bad.join(', ')}` : ''}`);
}

main().catch((e: unknown) => { console.error(`LỖI: ${e instanceof Error ? e.message : String(e)}`); process.exitCode = 1; });
