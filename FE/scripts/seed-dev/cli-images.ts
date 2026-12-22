// Gắn ảnh thật cho sản phẩm (đợt 4, 24/11/2026), nguồn MIỄN PHÍ có ghi nguồn:
//   - Đồ ăn, bánh thưởng có thương hiệu: ảnh bao bì từ Open Pet Food Facts (CC BY-SA, https://openpetfoodfacts.org). Tìm theo hãng + dòng + loài; bản châu Âu, cùng hãng và loại nhưng không đúng bao bì Việt.
//   - Đồ chơi, phụ kiện, vệ sinh, ổ nằm…: ảnh thật theo LOẠI hàng từ Wikimedia Commons (chỉ giấy phép CC0 / PD / CC BY / CC BY-SA), không phải đúng mẫu.
// Ảnh lưu ở FE/public/products/<sku>.<ext> (BE chỉ lưu đường dẫn tương đối `/products/...`), nguồn và giấy phép ở FE/public/products/SOURCES.md, rồi PATCH imageUrl qua API.
//   cd FE && SEED_API_URL=http://localhost:8082 npx vite-node scripts/seed-dev/cli-images.ts [--dry]
// Chạy lại được: sản phẩm đã có ảnh trong SOURCES.json thì bỏ qua. Không tìm được ảnh phù hợp thì GIỮ ảnh danh mục (không ép). Thuốc kê đơn và vaccine không cần ảnh.
// Giới hạn của nguồn: Open Pet Food Facts tối đa 10 lần tìm / phút nên script chờ ~7 giây giữa hai lần tìm; Wikimedia cần User-Agent có liên hệ.
import axios, { isAxiosError } from 'axios';
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { DEV_PASSWORD, SEED } from './data';
import { CATALOG, CATEGORY_IMAGE, type Cat } from './data-catalog';

const dry = process.argv.includes('--dry');
const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 60_000 });
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;
const UA = 'PetCareDemoSeed/1.0 (do an tot nghiep, hoc tap; lien he: nhom PetCare)';
const OUT = join(process.cwd(), 'public', 'products');
const STATE = join(OUT, 'SOURCES.json');
const log = (line: string) => console.log(line);
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));
const hash = (s: string) => [...s].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7);

/**
 * Soát bằng mắt 24/11/2026: ảnh Wikimedia chỉ giữ khi thật sự cho thấy đúng loại hàng (phần lớn kết quả tìm là ảnh thú cưng ngẫu nhiên, hiện vật bảo tàng hoặc biển báo nên bỏ), nên Commons chỉ
 * còn dùng cho các SKU này. Đồ ăn (Open Pet Food Facts) không giới hạn, trừ REJECT.
 */
const COMMONS_KEEP = new Set(['VONG-CO-S', 'VONG-CO-L', 'YEM-NGUC-S', 'YEM-NGUC-M', 'AO-THUN-S', 'AO-LEN-MEO', 'TOY-FRISBEE-RUBBER', 'SNK-BONE-S']);
/** Ảnh đã soát và loại (sai loài, sai dạng bao bì, trùng ảnh sản phẩm khác, mờ không đọc được, có thông tin cá nhân): trả về ảnh danh mục, không tìm lại. */
const REJECT = new Set([
  'RC-INDOOR-CAT-2KG', 'PED-ADULT-BEEF-1.5KG', 'PED-ADULT-BEEF-10KG', 'PED-POUCH-BEEF-130G', 'SH-ADULT-BEEF-3KG',
  'RC-GOLDEN-ADULT-3KG', 'RC-PUG-ADULT-1.5KG', 'SH-SENIOR-3KG', 'WK-ADULT-MACKEREL-1.2KG', 'MEO-POUCH-TUNA-80G', 'MEO-CREAMY-TUNA-4X15G',
  'RO-MOM-M', 'SNK-JERKY-CHICKEN-100G', 'SNK-BONE-M', 'SNK-FREEZEDRIED-SALMON-30G', 'SNK-TRAIN-100G', 'SNK-CATNIP-BISCUIT', 'TOY-ROPE-KNOT', 'TOY-SQUEAKY-DUCK', 'TOY-PLUSH-BONE', 'VONG-CO-M', 'DAY-DAT-M', 'BAT-AN-INOX', 'BAT-AN-DOI', 'BINH-NUOC-TREO', 'CHUONG-DEO-MEO', 'THE-TEN-KHAC',
]);

interface Source { sku: string; file: string; provider: 'OPFF' | 'Commons' | 'Pixabay'; title: string; page: string; author: string; license: string; query: string }
interface Item { sku: string; name: string; cat: Cat; rx?: boolean; vaccine?: boolean }

const LEGACY: Item[] = [
  { sku: 'RC-MINI-2KG', name: 'Hạt Royal Canin Mini Adult 2kg', cat: 'Thức ăn' },
  { sku: 'WK-PATE-85', name: 'Pate Whiskas 85g', cat: 'Thức ăn' },
  { sku: 'VONG-CO-S', name: 'Vòng cổ size S', cat: 'Phụ kiện' },
  { sku: 'VITA-PET', name: 'Vitamin tổng hợp PetCare', cat: 'Thuốc' },
];
const items: Item[] = [...LEGACY, ...CATALOG.flatMap(({ cat, rows }) => rows.map((r) => ({ sku: r.sku, name: r.name, cat, rx: r.rx, vaccine: !!r.vaccine })))].filter((i) => !i.rx && !i.vaccine);

// ─── Đồ ăn: Open Pet Food Facts ───
const BRANDS: [RegExp, string][] = [[/royal canin/i, 'royal canin'], [/pedigree/i, 'pedigree'], [/whiskas/i, 'whiskas'], [/me-o/i, 'me-o'], [/smartheart/i, 'smartheart'], [/monge/i, 'monge'], [/reflex/i, 'reflex'], [/ganador/i, 'ganador'], [/\banf\b/i, 'anf'], [/nekko/i, 'nekko'], [/kitcat/i, 'kitcat'], [/cattyman/i, 'cattyman']];
/** Từ khóa tiếng Việt / Anh trong tên sản phẩm → từ tìm bằng tiếng Anh. */
const WORDS: [RegExp, string][] = [
  [/puppy/i, 'puppy'], [/kitten/i, 'kitten'], [/adult/i, 'adult'], [/senior/i, 'senior'], [/\bmini\b/i, 'mini'], [/medium/i, 'medium'], [/maxi/i, 'maxi'], [/poodle/i, 'poodle'], [/golden/i, 'golden retriever'], [/\bpug\b/i, 'pug'],
  [/indoor/i, 'indoor'], [/sterilised/i, 'sterilised'], [/persian|ba tư/i, 'persian'], [/fit 32/i, 'fit'], [/dentastix/i, 'dentastix'], [/\bbò\b/i, 'beef'], [/\bgà\b/i, 'chicken'], [/cá ngừ/i, 'tuna'], [/cá hồi/i, 'salmon'],
  [/cá thu/i, 'mackerel'], [/hải sản/i, 'seafood'], [/lamb/i, 'lamb'], [/crunchy/i, 'crunchy'], [/creamy|súp thưởng/i, 'creamy'], [/pate|gói \d+g|thạch/i, 'pouch'],
];
const speciesOf = (name: string) => (/mèo|cat|kitten|whiskas|me-o|nekko|kitcat|cattyman|persian|indoor|sterilised/i.test(name) ? 'cat' : 'dog');

interface Off { code: string; product_name?: string; brands?: string; image_front_url?: string; categories_tags?: string[]; creator?: string }
async function offSearch(terms: string): Promise<Off[]> {
  const r = await axios.get('https://world.openpetfoodfacts.org/cgi/search.pl', {
    params: { search_terms: terms, search_simple: 1, json: 1, page_size: 30, fields: 'code,product_name,brands,image_front_url,categories_tags,creator' },
    headers: { 'User-Agent': UA }, timeout: 60_000,
  });
  return (r.data.products ?? []) as Off[];
}
async function foodImage(item: Item): Promise<{ url: string; src: Omit<Source, 'file'> } | null> {
  const brand = BRANDS.find(([re]) => re.test(item.name))?.[1];
  if (!brand) return null;
  const words = WORDS.filter(([re]) => re.test(item.name)).map(([, w]) => w);
  const species = speciesOf(item.name);
  const query = [brand, ...words].join(' ');
  const found = await offSearch(query);
  await sleep(7000);
  const speciesTag = species === 'cat' ? 'cat' : 'dog';
  const score = (p: Off) => {
    const hay = `${p.product_name ?? ''} ${p.brands ?? ''} ${(p.categories_tags ?? []).join(' ')}`.toLowerCase();
    if (!p.image_front_url || !(hay.includes(brand) || hay.includes(brand.replace('-', '')))) return -1;
    const other = species === 'cat' ? 'dog' : 'cat';
    let s = words.filter((w) => hay.includes(w)).length * 2;
    if (hay.includes(speciesTag)) s += 2;
    else if (hay.includes(other)) s -= 3;
    return s;
  };
  let best = found.map((p) => ({ p, s: score(p) })).filter((x) => x.s >= 2).sort((a, b) => b.s - a.s)[0];
  if (!best) {
    // Không có dòng khớp từ khóa: lấy sản phẩm cùng hãng và cùng loài (tìm theo hãng + loài), ưu tiên chữ trùng nhiều nhất.
    const broad = await offSearch(`${brand} ${speciesTag} food`);
    await sleep(7000);
    best = broad.map((p) => ({ p, s: score(p) })).filter((x) => x.s >= 2).sort((a, b) => b.s - a.s)[0];
  }
  if (!best) return null;
  return { url: best.p.image_front_url!, src: { sku: item.sku, provider: 'OPFF', title: `${best.p.brands ?? ''} ${best.p.product_name ?? ''}`.trim(), page: `https://world.openpetfoodfacts.org/product/${best.p.code}`, author: best.p.creator ?? 'Open Pet Food Facts contributors', license: 'CC BY-SA 3.0', query } };
}

// ─── Đồ dùng: Pixabay (cần PIXABAY_KEY trong môi trường; chạy với --pixabay) ───
// Pixabay Content License: dùng và tải về tự do, không bắt buộc ghi tác giả; không được hotlink lâu dài nên ảnh được tải về FE/public/products. Mỗi từ tìm kèm biểu thức thẻ (tags) bắt buộc để loại ảnh lạc đề.
const usePixabay = process.argv.includes('--pixabay');
const PIX: [string, string, RegExp][] = [
  ['TOY-BALL', 'dog ball toy', /ball/], ['TOY-ROPE', 'dog rope toy', /rope/], ['TOY-SQUEAKY', 'dog squeaky toy', /toy/], ['TOY-PLUSH', 'dog plush toy', /toy|plush/], ['TOY-CAT-WAND', 'cat feather toy', /feather|toy|wand/],
  ['TOY-CAT-MOUSE', 'cat toy mouse', /toy|mouse/], ['TOY-CAT-TUNNEL', 'cat tunnel', /tunnel/], ['TOY-FEED', 'dog puzzle toy', /puzzle|toy|feeder/], ['TOY-SCRATCH', 'cat scratching post', /scratch/], ['TOY-CAT-LASER', 'cat toy', /toy/],
  ['SH-DOG', 'dog bath shampoo', /shampoo|bath/], ['SH-CAT', 'cat bath', /bath|shampoo/], ['SH-ANTITICK', 'dog shampoo', /shampoo/], ['CN-', 'pet grooming', /groom/], ['WIPE', 'pet wipes', /wipe/], ['EAR-CLEAN', 'dog ear', /ear/],
  ['EYE-CLEAN', 'dog eyes', /eye/], ['TOOTH', 'dog toothbrush', /tooth/], ['LITTER', 'cat litter box', /litter/], ['POOP', 'dog poop bag', /poop|waste|bag/], ['PAD', 'puppy training pad', /pad/], ['BRUSH', 'dog brush grooming', /brush|groom/],
  ['NAIL', 'dog nail clipping', /nail|claw/], ['VONG-CO', 'dog collar', /collar/], ['DAY-DAT', 'dog leash', /leash/], ['BAT-AN', 'dog bowl', /bowl/], ['BINH-NUOC', 'pet water bottle', /water|bottle/], ['CHUONG', 'cat collar', /collar|bell/],
  ['THE-TEN', 'dog tag', /tag/], ['RO-MOM', 'dog muzzle', /muzzle/], ['OM-NEM', 'dog bed', /bed/], ['OM-HANG', 'cat bed', /bed|cave/], ['OM-BAT', 'cat basket bed', /bed|basket/], ['TUI-VC', 'cat carrier', /carrier|bag/],
  ['LONG-VC', 'pet carrier', /carrier|crate|cage/], ['BALO', 'pet carrier backpack', /backpack|carrier/], ['SNK-JERKY', 'dog treats', /treat|snack/], ['SNK-BONE', 'dog chew bone', /bone|chew/], ['SNK-TRAIN', 'dog training treats', /treat|train/],
  ['SNK-CATNIP', 'catnip', /catnip|cat/], ['SNK-FREEZE', 'pet treats', /treat/],
];
const pixUsed = new Set<number>();
/** fetch có chờ và thử lại khi bị 429 (Pixabay giới hạn tần suất): chờ 25 giây, 50 giây, rồi thôi. */
async function pixFetch(url: string): Promise<Response> {
  for (let attempt = 0; ; attempt++) {
    const res = await fetch(url, { headers: BROWSER_HEADERS });
    if (res.status !== 429 || attempt >= 2) return res;
    await sleep(25_000 * (attempt + 1));
  }
}
/** Pixabay (Cloudflare) trả trang thử thách 429 cho User-Agent tự khai; Hiến cho phép dùng header kiểu trình duyệt riêng cho Pixabay (24/11/2026). */
const BROWSER_HEADERS = { 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36', Accept: 'application/json,text/plain,*/*', 'Accept-Language': 'en-US,en;q=0.9' };
async function pixabayImage(item: Item): Promise<{ url: string; src: Omit<Source, 'file'> } | null> {
  const rule = PIX.filter(([p]) => item.sku.startsWith(p)).sort((a, b) => b[0].length - a[0].length)[0];
  const key = process.env.PIXABAY_KEY;
  if (!rule || !key) return null;
  // Dùng fetch của Node (axios bị Cloudflare chặn dù cùng header).
  const qs = new URLSearchParams({ key, q: rule[1], image_type: 'photo', per_page: '40', safesearch: 'true', order: 'popular', min_width: '640' });
  const res = await pixFetch(`https://pixabay.com/api/?${qs}`);
  if (!res.ok) throw new Error(`Pixabay HTTP ${res.status}`);
  const body = (await res.json()) as { hits?: unknown[] };
  await sleep(2000);
  const hits = (body.hits ?? []) as { id: number; tags: string; pageURL: string; webformatURL: string; user: string; imageWidth: number; imageHeight: number }[];
  const ok = hits.filter((h) => !pixUsed.has(h.id) && rule[2].test(h.tags.toLowerCase()) && h.imageWidth >= 640 && h.imageHeight >= 400);
  const pick = ok[0];
  if (!pick) return null;
  pixUsed.add(pick.id);
  return { url: pick.webformatURL, src: { sku: item.sku, provider: 'Pixabay', title: pick.tags, page: pick.pageURL, author: pick.user, license: 'Pixabay Content License', query: rule[1] } };
}

// ─── Đồ dùng: Wikimedia Commons ───
/** Tiền tố SKU → từ tìm tiếng Anh. Khớp tiền tố dài nhất trước. */
const TERMS: [string, string][] = [
  ['TOY-BALL', 'dog rubber ball toy'], ['TOY-ROPE', 'dog rope toy'], ['TOY-SQUEAKY', 'squeaky dog toy'], ['TOY-PLUSH', 'dog plush toy'], ['TOY-FRISBEE', 'dog frisbee'], ['TOY-CAT-WAND', 'cat feather wand toy'], ['TOY-CAT-MOUSE', 'cat toy mouse'],
  ['TOY-CAT-TUNNEL', 'cat play tunnel'], ['TOY-FEED', 'dog treat dispensing toy'], ['TOY-SCRATCH', 'cat scratching board'], ['TOY-CAT-LASER', 'cat laser pointer'],
  ['SH-DOG', 'dog shampoo bottle'], ['SH-CAT', 'cat shampoo'], ['SH-ANTITICK', 'pet shampoo bottle'], ['CN-', 'pet conditioner bottle'], ['WIPE', 'pet wipes'], ['EAR-CLEAN', 'dog ear cleaning'], ['EYE-CLEAN', 'dog eye drops'],
  ['TOOTH', 'dog toothbrush'], ['DEOD', 'pet spray bottle'], ['LITTER', 'cat litter'], ['POOP', 'dog waste bags'], ['PAD', 'puppy training pad'], ['BRUSH', 'slicker brush dog'], ['NAIL', 'dog nail clippers'],
  ['VONG-CO', 'dog collar'], ['DAY-DAT', 'dog leash'], ['YEM-NGUC', 'dog harness'], ['BAT-AN-INOX', 'stainless steel dog bowl'], ['BAT-AN-DOI', 'double dog bowl'], ['BINH-NUOC', 'pet water bottle'], ['AO-THUN', 'dog clothes shirt'],
  ['AO-LEN', 'cat sweater clothes'], ['CHUONG', 'cat collar bell'], ['THE-TEN', 'dog id tag'], ['RO-MOM', 'dog muzzle'],
  ['OM-NEM', 'round dog bed'], ['OM-HANG', 'cat cave bed'], ['OM-BAT', 'cat bed'], ['TUI-VC', 'cat carrier bag'], ['LONG-VC', 'pet carrier'], ['BALO', 'pet carrier backpack'],
  ['SNK-JERKY', 'dog jerky treats'], ['SNK-BONE', 'rawhide dog bone chew'], ['SNK-FREEZE', 'pet treats'], ['SNK-TRAIN', 'dog training treats'], ['SNK-CATNIP', 'catnip'],
  ['FS-MILK-DOG', 'puppy milk bottle'], ['FS-MILK-CAT', 'kitten bottle feeding'], ['TH-TICK', 'flea tick spot on treatment'], ['TH-EYE', 'eye drops bottle'], ['TH-EAR', 'dog ear drops'], ['TH-WOUND', 'antiseptic spray'],
];
const BAD_TITLE = /findid|museum|\bAM \d|antique|vintage|medieval|historic|roman|ancient|statue|drawing|painting|illustration|diagram|logo|icon|\.svg|stamp|coin|poster|cartoon|skeleton|x-ray/i;
const OK_LICENSE = /^(cc0|public domain|pd|cc[- ]by(-sa)?\b)/i;
interface Page { title: string; imageinfo?: { thumburl?: string; descriptionurl: string; width: number; height: number; mime: string; extmetadata?: Record<string, { value: string }> }[] }

async function commonsImage(item: Item): Promise<{ url: string; src: Omit<Source, 'file'> } | null> {
  const term = TERMS.filter(([p]) => item.sku.startsWith(p)).sort((a, b) => b[0].length - a[0].length)[0]?.[1];
  if (!term) return null;
  const r = await axios.get('https://commons.wikimedia.org/w/api.php', {
    params: {
      action: 'query', generator: 'search', gsrnamespace: 6, gsrsearch: `${term} filetype:bitmap`, gsrlimit: 20, prop: 'imageinfo', iiprop: 'url|mime|size|extmetadata', iiurlwidth: 500,
      iiextmetadatafilter: 'LicenseShortName|Artist', format: 'json',
    },
    headers: { 'User-Agent': UA }, timeout: 60_000,
  });
  await sleep(1200);
  const pages = Object.values((r.data.query?.pages ?? {}) as Record<string, Page>);
  const good = pages
    .filter((p) => p.imageinfo?.[0] && p.imageinfo[0].mime === 'image/jpeg' && p.imageinfo[0].width >= 500 && p.imageinfo[0].height >= 350 && !BAD_TITLE.test(p.title) && OK_LICENSE.test(p.imageinfo[0].extmetadata?.LicenseShortName?.value ?? ''))
    .sort((a, b) => a.title.localeCompare(b.title));
  if (good.length === 0) return null;
  const pick = good[hash(item.sku) % Math.min(5, good.length)];
  const info = pick.imageinfo![0];
  const author = (info.extmetadata?.Artist?.value ?? 'Wikimedia Commons contributor').replace(/<[^>]+>/g, '').trim();
  return { url: info.thumburl!, src: { sku: item.sku, provider: 'Commons', title: pick.title.replace(/^File:/, ''), page: info.descriptionurl, author, license: info.extmetadata!.LicenseShortName!.value, query: term } };
}

async function download(url: string, sku: string, provider: Source['provider']): Promise<string> {
  let type: string;
  let data: Buffer;
  if (provider === 'Pixabay') {
    const res = await pixFetch(url);
    if (!res.ok) throw new Error(`Tải ảnh Pixabay HTTP ${res.status}`);
    type = res.headers.get('content-type') ?? '';
    data = Buffer.from(await res.arrayBuffer());
  } else {
    const r = await axios.get<ArrayBuffer>(url, { responseType: 'arraybuffer', headers: { 'User-Agent': UA }, timeout: 60_000 });
    type = String(r.headers['content-type'] ?? '');
    data = Buffer.from(r.data);
  }
  const ext = type.includes('png') ? 'png' : type.includes('webp') ? 'webp' : 'jpg';
  const file = `${sku.toLowerCase()}.${ext}`;
  writeFileSync(join(OUT, file), data);
  return file;
}

async function call<T>(token: string, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  try {
    return (await client.request({ method, url: path, data: body, params, headers: { Authorization: `Bearer ${token}` } })).data.data as T;
  } catch (e) {
    if (isAxiosError(e)) throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    throw e;
  }
}

const isFood = (i: Item) => i.cat === 'Thức ăn' || (i.cat === 'Bánh thưởng & snack' && BRANDS.some(([re]) => re.test(i.name)));

async function main(): Promise<void> {
  mkdirSync(OUT, { recursive: true });
  const done: Source[] = existsSync(STATE) ? JSON.parse(readFileSync(STATE, 'utf8')) : [];
  const have = new Map(done.map((d) => [d.sku, d]));
  log(`Gắn ảnh sản phẩm: ${items.length} sản phẩm cần ảnh, đã có ${have.size}${dry ? ' (chạy thử, không ghi)' : ''}`);

  // Gỡ ảnh đã bị loại ở lần soát (xóa file, bỏ khỏi trạng thái); bước cuối trả imageUrl về ảnh danh mục.
  const reverted: Item[] = [];
  for (const item of items) {
    const old = have.get(item.sku);
    if (!old || !REJECT.has(item.sku)) continue;
    rmSync(join(OUT, old.file), { force: true });
    have.delete(item.sku);
    reverted.push(item);
  }
  if (reverted.length > 0) writeFileSync(STATE, JSON.stringify([...have.values()], null, 1));

  const missed: string[] = [];
  for (const item of items) {
    if (have.has(item.sku) || REJECT.has(item.sku)) continue;
    if (!isFood(item) && !COMMONS_KEEP.has(item.sku) && !usePixabay) continue;
    if (usePixabay && isFood(item)) continue; // đồ ăn có thương hiệu chỉ lấy từ Open Pet Food Facts (ảnh stock không có đúng bao bì)
    if (process.env.NO_SEARCH) continue; // chỉ dọn ảnh đã loại và đồng bộ imageUrl, không tìm ảnh mới
    try {
      let hit = isFood(item) ? await foodImage(item) : null;
      if (!hit && !isFood(item)) hit = usePixabay ? await pixabayImage(item) : await commonsImage(item);
      if (!hit) { missed.push(`${item.sku} (${item.name})`); continue; }
      if (dry) { log(`  [thử] ${item.sku} <- ${hit.src.provider}: ${hit.src.title}`); continue; }
      const file = await download(hit.url, item.sku, hit.src.provider);
      have.set(item.sku, { ...hit.src, file });
      writeFileSync(STATE, JSON.stringify([...have.values()], null, 1));
      log(`  ${item.sku} <- ${hit.src.provider}: ${hit.src.title.slice(0, 70)}`);
      await sleep(600);
    } catch (e) {
      missed.push(`${item.sku}: ${e instanceof Error ? e.message.slice(0, 100) : String(e)}`);
    }
  }
  if (dry) { log(`\nKhông tìm được: ${missed.length}`); return; }

  // Ghi nguồn và giấy phép.
  const rows = [...have.values()].sort((a, b) => a.sku.localeCompare(b.sku));
  writeFileSync(join(OUT, 'SOURCES.md'), [
    '# Nguồn ảnh sản phẩm demo', '',
    'Ảnh đồ ăn: Open Pet Food Facts (https://openpetfoodfacts.org, đóng góp của cộng đồng, giấy phép CC BY-SA 3.0). Ảnh đồ dùng: Pixabay (Pixabay Content License, https://pixabay.com/service/license-summary/) và Wikimedia Commons (CC0, miền công cộng, CC BY hoặc CC BY-SA, theo từng ảnh).',
    'Chỉ để minh họa trong đồ án; ảnh khớp LOẠI hàng, không phải đúng mẫu. Tác giả và giấy phép từng ảnh ở bảng dưới.', '',
    '| SKU | File | Nguồn | Tên / mô tả | Tác giả | Giấy phép | Trang gốc |', '|---|---|---|---|---|---|---|',
    ...rows.map((r) => `| ${r.sku} | ${r.file} | ${r.provider} | ${r.title.replace(/\|/g, '/')} | ${r.author.replace(/\|/g, '/').slice(0, 60)} | ${r.license} | ${r.page} |`),
  ].join('\n') + '\n');

  // Gắn imageUrl qua API.
  const token = (await client.post('/api/auth/login', { email: SEED.superManager.email, password })).data.data.accessToken as string;
  const products = new Map<string, { productId: number; sku: string; imageUrl?: string | null }>();
  for (let page = 0; ; page++) {
    const r = await call<{ content: { productId: number; sku: string; imageUrl?: string | null }[]; totalPages: number }>(token, 'GET', '/api/products', undefined, { page, size: 100 });
    for (const p of r.content) products.set(p.sku, p);
    if (page + 1 >= r.totalPages) break;
  }
  let patched = 0;
  for (const r of rows) {
    const p = products.get(r.sku);
    const want = `/products/${r.file}`;
    if (!p || p.imageUrl === want) continue;
    await call(token, 'PATCH', `/api/products/${p.productId}`, { imageUrl: want });
    patched++;
  }
  let restored = 0;
  for (const item of reverted) {
    const p = products.get(item.sku);
    const back = CATEGORY_IMAGE[item.cat];
    if (!p || !back || p.imageUrl === back) continue;
    await call(token, 'PATCH', `/api/products/${p.productId}`, { imageUrl: back });
    restored++;
  }
  log(`
Ảnh đã tải: ${rows.length}; gắn imageUrl mới: ${patched}; trả về ảnh danh mục: ${restored}; không có ảnh phù hợp: ${missed.length}`);
  for (const m of missed.slice(0, 40)) log(`  - ${m}`);
}

main().catch((e: unknown) => {
  console.error(`\nLỖI: ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp (script bỏ qua sản phẩm đã có ảnh).`);
  process.exitCode = 1;
});
