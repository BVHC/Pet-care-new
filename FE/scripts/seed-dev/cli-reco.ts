// Seed S0a / S0b cho AI Gợi ý cá nhân hóa v2 (UC92 / UC94, T100) qua HTTP API của BE thật:
//   cd FE && npx vite-node scripts/seed-dev/cli-reco.ts [--check] [--apply]
// Môi trường:
//   SEED_API_URL   http://localhost:8081
//   SEED_PASSWORD  Petcare@2026
import axios, { isAxiosError, type AxiosInstance } from 'axios';
import { DEV_PASSWORD } from './data';

const apiUrl = process.env.SEED_API_URL || 'http://localhost:8081';
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;
const customerPassword = process.env.SEED_CUSTOMER_PASSWORD || 'Matkhau@2026';

type Allergen = 'CHICKEN' | 'BEEF' | 'PORK' | 'FISH' | 'LAMB' | 'DAIRY' | 'EGG' | 'WHEAT' | 'CORN' | 'SOY';

interface ItemProfilePayload {
  species?: 'DOG' | 'CAT' | 'OTHER' | null;
  minAgeWeeks?: number | null;
  maxAgeWeeks?: number | null;
  minWeightKg?: number | null;
  maxWeightKg?: number | null;
  breedKeywords: string[];
  repeatIntervalDays?: number | null;
  edible?: boolean | null;
  ingredientsVerified?: boolean | null;
  ingredientTags?: Allergen[];
}

interface ItemProfileRow {
  itemType: 'SERVICE' | 'PRODUCT';
  itemId: number;
  name: string;
  group: 'GROOMING' | 'BOARDING' | 'PRODUCT';
  hasProfile: boolean;
  profile?: ItemProfilePayload | null;
}

function vnDate(offsetDays = 0, yearOffset = 0): string {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date()).split('-').map(Number);
  const d = new Date(Date.UTC(parts[0] + yearOffset, parts[1] - 1, parts[2] + offsetDays));
  return d.toISOString().slice(0, 10);
}

function errMsg(e: unknown): string {
  if (!isAxiosError(e)) return String(e);
  const d = e.response?.data as { errorCode?: string; message?: string } | undefined;
  return `${e.config?.method?.toUpperCase()} ${e.config?.url} -> ${e.response?.status} ${d?.errorCode ?? ''}: ${d?.message ?? e.message}`;
}

async function login(client: AxiosInstance, email: string, pw = password): Promise<{ token: string; customerId?: number }> {
  const res = await client.post('/api/auth/login', { email, password: pw });
  const data = res.data.data;
  return { token: data.accessToken, customerId: data.account?.customerId };
}

function inferProfile(row: ItemProfileRow): ItemProfilePayload {
  const lower = row.name.toLowerCase();
  const norm = row.name.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();

  if (row.itemType === 'SERVICE') {
    if (norm.includes('meo')) {
      return { species: 'CAT', minAgeWeeks: 8, breedKeywords: [], repeatIntervalDays: 30 };
    }
    if (norm.includes('nho')) {
      return { species: 'DOG', minAgeWeeks: 12, maxWeightKg: 10, breedKeywords: ['poodle', 'chihuahua', 'phoc soc'], repeatIntervalDays: 30 };
    }
    if (norm.includes('lon')) {
      return { species: 'DOG', minAgeWeeks: 20, minWeightKg: 15, breedKeywords: ['golden', 'husky', 'alaska'], repeatIntervalDays: 30 };
    }
    if (norm.includes('cat tia')) {
      return { species: 'DOG', minAgeWeeks: 12, breedKeywords: ['poodle', 'corgi', 'shih tzu'], repeatIntervalDays: 45 };
    }
    return { species: 'DOG', minAgeWeeks: 8, breedKeywords: [], repeatIntervalDays: 30 };
  }

  let species: 'DOG' | 'CAT' | null = null;
  if (/(meo|whiskas|me-o|kitten|persian|fit32|sterilised|indoor|cat )/.test(norm)) species = 'CAT';
  else if (/(cho|royal canin mini|medium|maxi|poodle|golden|pug|pedigree|smartheart|dentastix|xuong|vong co|day dat)/.test(norm)) species = 'DOG';

  const nonFood = /(vong co|day dat|bat|khay|luoc|chuong|do choi|bong|ao|sua tam|dau goi|xit|cat ve sinh|chai|khăn|khan|tui)/.test(norm);
  const edible = !nonFood;

  const tags: Allergen[] = [];
  if (/\bga\b|chicken/.test(norm)) tags.push('CHICKEN');
  if (/\bbo\b|beef/.test(norm)) tags.push('BEEF');
  if (/\bca\b|tuna|salmon|fish|hai san/.test(norm)) tags.push('FISH');
  if (/\bheo\b|\blon\b|pork/.test(norm)) tags.push('PORK');
  if (/\bcuu\b|lamb/.test(norm)) tags.push('LAMB');
  if (!nonFood && /(\bsua\b|dairy|milk|cheese|pho mai)/.test(norm)) tags.push('DAIRY');
  if (/\btrung\b|egg/.test(norm)) tags.push('EGG');
  if (/bap|\bngo\b|corn/.test(norm)) tags.push('CORN');
  if (/dau nanh|soy/.test(norm)) tags.push('SOY');

  const breedKeywords: string[] = [];
  if (norm.includes('poodle')) breedKeywords.push('poodle');
  if (norm.includes('golden')) breedKeywords.push('golden');
  if (norm.includes('pug')) breedKeywords.push('pug');
  if (norm.includes('mini')) breedKeywords.push('poodle', 'chihuahua', 'maltese');

  return {
    species,
    breedKeywords,
    repeatIntervalDays: edible ? (lower.includes('pate') ? 14 : 45) : null,
    edible,
    ingredientsVerified: edible,
    ingredientTags: tags,
  };
}

async function fetchAllProfileRows(client: AxiosInstance, token: string): Promise<ItemProfileRow[]> {
  const out: ItemProfileRow[] = [];
  for (let page = 0; page < 5; page++) {
    const res = await client.get('/api/ai/item-profiles', {
      params: { page, size: 50 },
      headers: { Authorization: `Bearer ${token}` },
    });
    const p = res.data.data;
    out.push(...p.content);
    if (page + 1 >= p.totalPages) break;
  }
  return out;
}

async function main() {
  const apply = process.argv.includes('--apply');
  const check = !apply;
  console.log(`=== S0a / S0b Seed UC92 v2 (${check ? 'CHECK / DRY-RUN' : 'APPLY'} -> ${apiUrl}) ===`);

  const client = axios.create({ baseURL: apiUrl, timeout: 30_000, headers: { 'Content-Type': 'application/json' } });
  const sm = (await login(client, 'ha.nguyen@petcare.local')).token;
  const rec = (await login(client, 'mai.le@petcare.local')).token;
  const cashier = (await login(client, 'anh.pham@petcare.local')).token;
  const vet = (await login(client, 'khoi.vo@petcare.local')).token;

  // 1. Hồ sơ UC94 (>= 35 mục, chừa 3 SP cuối chưa lập để thấy INGREDIENTS_UNKNOWN khi thú dị ứng)
  const rows = await fetchAllProfileRows(client, sm);
  const serviceRows = rows.filter((r) => r.itemType === 'SERVICE');
  const productRows = rows.filter((r) => r.itemType === 'PRODUCT').sort((a, b) => a.itemId - b.itemId);
  const reserveUnknown = Math.min(3, Math.max(0, productRows.length - 35));
  const targetProducts = productRows.slice(0, productRows.length - reserveUnknown);
  const toProfile = [...serviceRows, ...targetProducts].slice(0, Math.max(40, serviceRows.length + 38));
  const alreadyProfiled = toProfile.filter((r) => r.hasProfile).length;
  console.log(`[UC94] Tong muc kha dung: ${rows.length} (services=${serviceRows.length}, products=${productRows.length}); muc can co ho so=${toProfile.length} (da co=${alreadyProfiled}, chừa chưa rõ thành phần=${reserveUnknown})`);

  if (apply) {
    let updated = 0;
    for (const r of toProfile) {
      if (r.hasProfile) continue;
      const body = inferProfile(r);
      await client.put(`/api/ai/item-profiles/${r.itemType}/${r.itemId}`, body, {
        headers: { Authorization: `Bearer ${sm}` },
      });
      updated++;
    }
    console.log(`[UC94] Da lap ho so moi cho ${updated} muc (chay lai se = 0).`);
  }

  // 2. Thu cung Com (#17 cua minh.anh): Poodle, sinh nhat +7 ngay, di ung CHICKEN ("Gia dinh cho demo")
  const com = (await client.get('/api/pets/17', { headers: { Authorization: `Bearer ${rec}` } })).data.data as {
    petId: number;
    customerId: number;
    name: string;
    species: string;
    breed?: string | null;
    birthDate?: string | null;
    currentWeightKg?: number | null;
  };
  const targetBirth = vnDate(7, -2);
  const allergiesRes = await client.get(`/api/pets/${com.petId}/allergies`, { headers: { Authorization: `Bearer ${vet}` } });
  const currentAllergies = allergiesRes.data.data as { allergen: string }[];
  console.log(`[Pet] #${com.petId} "${com.name}" (${com.species}): breed=${com.breed}, birthDate=${com.birthDate} -> ${targetBirth}, weight=${com.currentWeightKg}, allergies=${currentAllergies.map((a) => a.allergen).join(',') || '[]'}`);

  if (apply) {
    if (com.breed !== 'Poodle' || com.birthDate !== targetBirth) {
      await client.patch(`/api/pets/${com.petId}`, { breed: 'Poodle', birthDate: targetBirth }, { headers: { Authorization: `Bearer ${rec}` } });
      console.log(`[Pet] Da cap nhat breed=Poodle, birthDate=${targetBirth}`);
    }
    if (!currentAllergies.some((a) => a.allergen === 'CHICKEN')) {
      await client.put(
        `/api/pets/${com.petId}/allergies`,
        { allergies: [{ allergen: 'CHICKEN', note: 'Giả định cho demo UC92' }] },
        { headers: { Authorization: `Bearer ${vet}` } },
      );
      console.log('[Pet] Da khai di ung CHICKEN (nhan "Giả định cho demo UC92")');
    }
  }

  // 3. Don PAID mua chung S6 (RC-MINI-2KG #1 + VONG-CO-S #3 >= 3 don trong 90 ngay)
  const ordersRes = await client.get('/api/orders', { params: { size: 100 }, headers: { Authorization: `Bearer ${rec}` } });
  const existingOrders = ordersRes.data.data.content as { orderId: number; status: string; customerId: number; lines?: { productId: number | null }[] }[];
  const anchorProduct = productRows.find((p) => p.itemId === 1) ?? productRows[0];
  const companionProduct = productRows.find((p) => p.itemId === 12) ?? productRows.find((p) => p.name.toLowerCase().includes('vòng cổ')) ?? productRows[2];
  const detailedCoOrders: number[] = [];
  for (const o of existingOrders) {
    if (o.status !== 'PAID') continue;
    const detail = await client.get(`/api/orders/${o.orderId}`, { headers: { Authorization: `Bearer ${rec}` } });
    const lines = (detail.data.data.lines ?? []) as { productId: number | null }[];
    const pids = new Set(lines.map((l) => l.productId).filter((x): x is number => x != null));
    if (pids.has(anchorProduct.itemId) && pids.has(companionProduct.itemId)) detailedCoOrders.push(o.orderId);
  }
  console.log(`[S6] Cap mua chung (#${anchorProduct.itemId} "${anchorProduct.name}" + #${companionProduct.itemId} "${companionProduct.name}") hien co ${detailedCoOrders.length}/3 don PAID.`);

  if (apply && detailedCoOrders.length < 3) {
    const needed = 3 - detailedCoOrders.length;
    try {
      const shiftRes = await client.get('/api/me/cashier-shift', { headers: { Authorization: `Bearer ${cashier}` } });
      if (!shiftRes.data.data.open) {
        await client.post('/api/cashier-shifts', { afterHours: false }, { headers: { Authorization: `Bearer ${cashier}` } });
      }
      const customerIds = [com.customerId, 8, 9];
      for (let i = 0; i < needed; i++) {
        const cid = customerIds[i % customerIds.length];
        const ord = (await client.post('/api/orders', { customerId: cid }, { headers: { Authorization: `Bearer ${rec}` } })).data.data;
        await client.post(`/api/orders/${ord.orderId}/lines`, { lineType: 'GOODS', productId: anchorProduct.itemId, quantity: 1 }, { headers: { Authorization: `Bearer ${rec}` } });
        await client.post(`/api/orders/${ord.orderId}/lines`, { lineType: 'GOODS', productId: companionProduct.itemId, quantity: 1 }, { headers: { Authorization: `Bearer ${rec}` } });
        await client.post(`/api/orders/${ord.orderId}/close`, undefined, { headers: { Authorization: `Bearer ${rec}` } });
        const preview = (await client.post('/api/payments/preview', { orderIds: [ord.orderId] }, { headers: { Authorization: `Bearer ${cashier}` } })).data.data;
        await client.post('/api/payments', { orderIds: [ord.orderId], method: 'CASH', amount: preview.totalAmount }, { headers: { Authorization: `Bearer ${cashier}` } });
        console.log(`[S6] Da tao & thu don ban le PAID #${ord.orderId} cho khach #${cid}`);
      }
    } catch (e) {
      console.warn(`[S6] Bo qua tao don POS ngoai gio mo cua hoac thieu ton: ${errMsg(e)}`);
    }
  }

  console.log('=== Hoan tat cli-reco ===');
}

main().catch((e) => {
  console.error(errMsg(e));
  process.exit(1);
});

