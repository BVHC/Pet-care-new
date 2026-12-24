// Khung chung của 9 kịch bản pref_test (scenarioes/00-tong-quan.md). Dùng lại tiện ích của BE/scripts/perf/k6/lib/common.js.
//
// Một scenario `ramping-vus` duy nhất: khởi động 20 VU → tăng → giữ → giảm. VU vì thế có id cố định 1…VUS và mỗi VU giữ
// một tài khoản suốt lần chạy. Pha được tính theo thời gian và gắn vào tag `phase`: chỉ `main` (pha giữ) tính tiêu chí.
//
//   -e VUS=500 -e WARMUP=1m -e RAMP=2m -e HOLD=15m -e DOWN=1m
//   -e SMOKE=1 [-e SMOKE_ITER=30]   1 VU chạy lần lượt mọi luồng, phải đạt 100 % status
//   -e OUT_DIR=<thư mục>           nơi ghi summary.json, bang-api.md
//   -e DEBUG=1                     in các request sai status

import http from 'k6/http';
import exec from 'k6/execution';
import { check } from 'k6';
import { SharedArray } from 'k6/data';
import {
  BASE_URL, IDS, data, think, unexpectedErrors, serverErrors, flowCompleted, flowFailed, FlowError,
} from '../../../../../../../BE/scripts/perf/k6/lib/common.js';

export * from '../../../../../../../BE/scripts/perf/k6/lib/common.js';

export const SMOKE = __ENV.SMOKE === '1';
const VUS = Number(__ENV.VUS || 500);
const WARMUP_VUS = Math.min(VUS, Number(__ENV.WARMUP_VUS || 20));
const STAGES = { warmup: __ENV.WARMUP || '1m', ramp: __ENV.RAMP || '2m', hold: __ENV.HOLD || '15m', down: __ENV.DOWN || '1m' };
const MIN_SAMPLES = 200;
const LIMIT = {
  read: Number(__ENV.P95_READ || 1000), write: Number(__ENV.P95_WRITE || 2000), p99: Number(__ENV.P99_ALL || 5000),
};
LIMIT.auth = LIMIT.write;

function ms(duration) {
  const m = /^(\d+(?:\.\d+)?)(ms|s|m|h)$/.exec(duration);
  if (!m) throw new Error(`Thời lượng không hợp lệ: ${duration} (ví dụ 30s, 15m)`);
  return Number(m[1]) * { ms: 1, s: 1000, m: 60000, h: 3600000 }[m[2]];
}
const T_WARMUP = ms(STAGES.warmup);
const T_MAIN = T_WARMUP + ms(STAGES.ramp);
const T_DOWN = T_MAIN + ms(STAGES.hold);
const T_END = T_DOWN + ms(STAGES.down);

// ================================================================ dữ liệu

/** Phần seed bổ sung (seed_pref.py). Khách và token để trong SharedArray: mọi VU dùng chung một bản. */
const RAW = new SharedArray('pref-ids', () => [JSON.parse(open('../../data/pref-ids.json'))].map((d) => {
  const { customers, ...rest } = d;
  return rest;
}));
export const PREF = RAW[0];
const CUSTOMERS = new SharedArray('pref-customers', () => JSON.parse(open('../../data/pref-ids.json')).customers);
const CUSTOMER_TOKENS = new SharedArray('customer-tokens', () => JSON.parse(open('../../data/tokens.json')).customers);
const STAFF_TOKENS = new SharedArray('staff-tokens', () => [JSON.parse(open('../../data/tokens.json')).staff])[0];

/** Khách thứ n (1…600): `{ token, addressId, pets: [{ id, species }] }`. */
const customerCache = {};
export function customer(n) {
  if (!customerCache[n]) customerCache[n] = { ...CUSTOMERS[n - 1], token: CUSTOMER_TOKENS[n - 1] };
  return customerCache[n];
}

export function staffToken(email) {
  const token = STAFF_TOKENS[email];
  if (!token) throw new Error(`tokens.json không có ${email}: chạy lại seed_pref.py`);
  return token;
}

export const receptionistToken = (ctx) => staffToken(ctx.branch.receptionists[ctx.k % ctx.branch.receptionists.length]);
export const managerToken = (ctx) => staffToken(ctx.branch.manager);
export const vetOf = (ctx) => ctx.branch.vets[ctx.k % ctx.branch.vets.length];

export function randInt(min, max) {
  return min + Math.floor(Math.random() * (max - min + 1));
}

/** Hàng bán được: `hotShare` lượt rơi vào `hotCount` mặt hàng đầu, còn lại vào phần sau. */
export function pickGoods(hotCount, hotShare) {
  return Math.random() < hotShare
    ? IDS.goods[randInt(0, hotCount - 1)] : IDS.goods[randInt(hotCount, IDS.goods.length - 1)];
}

// ================================================================ pha

const elapsed = () => Date.now() - exec.scenario.startTime;

export function phase() {
  if (SMOKE) return 'main';
  const t = elapsed();
  if (t < T_WARMUP) return 'warmup';
  if (t < T_MAIN) return 'ramp';
  return t < T_DOWN ? 'main' : 'down';
}

/**
 * Còn được gửi thêm không, với API có hạn mức mỗi khách (bình luận, feedback). `max` lượt rải đều trong pha giữ tải,
 * mỗi VU lệch nhau theo `offset` (0…1) để không gửi cùng lúc. Chạy thử: một lượt.
 */
export function withinQuota(sent, max, offset) {
  if (SMOKE) return sent < 1;
  if (phase() !== 'main') return false;
  const progress = (elapsed() - T_MAIN) / (T_DOWN - T_MAIN);
  return sent < Math.min(max, Math.floor(max * progress + offset));
}

// ================================================================ gọi API

let APIS = {};

/** Gửi một request và ghi mọi metric với tag kind / api / name / phase. */
function send(method, path, { kind, code, name, expect, params = {}, query = null, body = null, token = null, headers = {}, accept = null }) {
  let url = BASE_URL + path.replace(/\{(\w+)\}/g, (_, key) => {
    if (params[key] === undefined || params[key] === null) throw new Error(`${name}: thiếu tham số ${key}`);
    return encodeURIComponent(params[key]);
  });
  const qs = Object.keys(query || {}).filter((k) => query[k] !== undefined && query[k] !== null)
    .map((k) => `${k}=${encodeURIComponent(query[k])}`).join('&');
  if (qs) url += `?${qs}`;
  const h = { Accept: 'application/json', ...headers };
  if (token) h.Authorization = `Bearer ${token}`;
  if (body !== null) h['Content-Type'] = 'application/json; charset=utf-8';
  const tags = { kind, api: code, name, phase: phase() };
  const res = http.request(method, url, body === null ? null : JSON.stringify(body), { headers: h, tags, timeout: '60s' });
  const ok = expect.includes(res.status) || (accept !== null && accept(res));
  unexpectedErrors.add(!ok, tags);
  serverErrors.add(res.status >= 500 || res.status === 0, tags);
  check(res, { [`${name} → ${expect.join('/')}`]: () => ok }, tags);
  if (!ok && __ENV.DEBUG) console.warn(`${name} → ${res.status} ${String(res.body).slice(0, 300)}`);
  return res;
}

/** Gọi một trong 90 API theo mã. API khai báo biến thể thì bắt buộc truyền `variant`. */
export function api(code, opts = {}) {
  const def = APIS[code];
  if (!def) throw new Error(`Mã API không có trong kịch bản: ${code}`);
  const [method, path, kind, expect, variants = []] = def;
  if (variants.length > 0 ? !variants.includes(opts.variant) : opts.variant) {
    throw new Error(`${code}: biến thể không hợp lệ (${opts.variant})`);
  }
  const id = opts.variant ? `${code}.${opts.variant}` : code;
  return send(method, path, { ...opts, kind, code: id, name: `${id} ${method} ${path}`, expect });
}

/** Bước phụ của module khác: tag kind=support, không tính vào 90 API. */
export function support(method, path, expect, opts = {}) {
  return send(method, path, { ...opts, kind: 'support', code: 'support', name: `support ${method} ${path}`, expect });
}

/** Lấy data của bước bắt buộc; sai status thì dừng luồng (flow_failed). */
export function need(res, status) {
  if (res.status !== status) {
    throw new FlowError(`HTTP ${res.status} (cần ${status}): ${String(res.body).slice(0, 200)}`);
  }
  return data(res);
}

export function ensure(condition, message) {
  if (!condition) throw new FlowError(message);
}

/**
 * Thu tiền tại quầy. Ca bị đóng giữa chừng (400 BR-TG-01) thì mở lại ca và thu lại đúng một lần. `call(accept)` gửi
 * POST /api/payments, `openShift()` gửi POST /api/cashier-shifts.
 */
export function collect(call, openShift) {
  const shiftClosed = (res) => res.status === 400 && String(res.body).includes('BR-TG-01');
  let res = call(shiftClosed);
  if (shiftClosed(res)) {
    openShift();
    res = call(null);
  }
  return need(res, 201);
}

// ================================================================ khung kịch bản

/** Chia VUS cho các luồng theo tỉ lệ, xen kẽ để mọi giai đoạn tăng tải đều có đủ luồng: vu → { flow, j }. */
function assignFlows(flows) {
  const total = flows.reduce((s, f) => s + f.vus, 0);
  const taken = flows.map(() => 0);
  const plan = [];
  for (let i = 1; i <= VUS; i++) {
    let best = 0;
    let gap = -Infinity;
    flows.forEach((f, x) => {
      const d = (i * f.vus) / total - taken[x];
      if (d > gap) { gap = d; best = x; }
    });
    plan.push({ flow: flows[best], j: taken[best] });
    taken[best] += 1;
  }
  return plan;
}

function apiIds(apis) {
  const ids = [];
  Object.keys(apis).forEach((code) => {
    const variants = apis[code][4] || [];
    if (variants.length === 0) ids.push(code); else variants.forEach((v) => ids.push(`${code}.${v}`));
  });
  return ids;
}

function buildThresholds(apis, flows) {
  const t = {};
  const kinds = [...new Set(Object.keys(apis).map((c) => apis[c][2]))];
  if (SMOKE) {
    t.unexpected_errors = ['rate==0'];
    t.flow_failed = ['count==0'];
  } else {
    kinds.forEach((k) => {
      t[`http_req_duration{kind:${k},phase:main}`] = [`p(95)<=${LIMIT[k]}`, `p(99)<=${LIMIT.p99}`];
    });
    t['server_errors{phase:main}'] = ['rate<0.001'];
    t['unexpected_errors{phase:main}'] = ['rate<0.01'];
  }
  // Không phải tiêu chí: khai báo để k6 tính riêng từng API / luồng cho bảng tổng kết
  if (SMOKE) kinds.forEach((k) => { t[`http_req_duration{kind:${k},phase:main}`] = ['max>=0']; });
  t['http_req_duration{kind:support,phase:main}'] = ['max>=0'];
  t['http_reqs{phase:main}'] = ['count>=0'];
  apiIds(apis).forEach((id) => {
    t[`http_req_duration{api:${id},phase:main}`] = ['max>=0'];
    t[`http_reqs{api:${id},phase:main}`] = ['count>=0'];
    t[`unexpected_errors{api:${id},phase:main}`] = ['rate>=0'];
  });
  flows.forEach((f) => {
    t[`flow_completed{flow:${f.name},phase:main}`] = ['count>=0'];
    t[`flow_failed{flow:${f.name},phase:main}`] = ['count>=0'];
  });
  return t;
}

/**
 * Tạo một kịch bản. `apis` = { mã: [method, path, kind, [status], [biến thể]] }; `flows` = [{ name, vus, run(ctx) }].
 * ctx: `j` (thứ tự VU trong luồng, từ 0), `branch` (chi nhánh j % 5), `k` (thứ tự VU trong chi nhánh), `iter` (số lượt).
 */
export function scenario({ module, apis, flows, prepare = null }) {
  APIS = apis;
  const plan = assignFlows(flows);
  const nBranches = IDS.branches.length;

  function runFlow(flow, j, iter) {
    const ctx = { j, iter, k: Math.floor(j / nBranches), branch: IDS.branches[j % nBranches] };
    try {
      flow.run(ctx);
      flowCompleted.add(1, { flow: flow.name, phase: phase() });
    } catch (e) {
      if (!(e instanceof FlowError)) throw e;
      flowFailed.add(1, { flow: flow.name, phase: phase() });
      if (__ENV.DEBUG || SMOKE) console.warn(`${module}/${flow.name} VU ${j}: ${e.message}`);
      think();
    }
  }

  const options = {
    scenarios: {
      [module]: SMOKE
        ? { executor: 'per-vu-iterations', vus: 1, iterations: Number(__ENV.SMOKE_ITER || 30), maxDuration: '20m' }
        : {
          executor: 'ramping-vus',
          startVUs: WARMUP_VUS,
          stages: [
            { duration: STAGES.warmup, target: WARMUP_VUS },
            { duration: STAGES.ramp, target: VUS },
            { duration: STAGES.hold, target: VUS },
            { duration: STAGES.down, target: 0 },
          ],
          gracefulRampDown: '60s',
        },
    },
    thresholds: buildThresholds(apis, flows),
    summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
    setupTimeout: '3m',
  };

  function run() {
    const iter = exec.vu.iterationInScenario;
    if (SMOKE) {
      flows.forEach((f) => runFlow(f, 0, iter));
      return;
    }
    const { flow, j } = plan[(exec.vu.idInTest - 1) % plan.length];
    runFlow(flow, j, iter);
  }

  function setup() {
    checkClock();
    checkTokens();
    if (prepare) prepare();
  }

  return { options, run, setup, handleSummary: (summary) => report(module, apis, flows, summary) };
}

/** Khung giờ 08:00–22:30 và không qua nửa đêm (00-tong-quan §2). ANY_TIME=1 để bỏ qua. */
function checkClock() {
  if (SMOKE || __ENV.ANY_TIME === '1') return;
  const minutes = (at) => { const d = new Date(at + 7 * 3600000); return d.getUTCHours() * 60 + d.getUTCMinutes(); };
  const from = minutes(Date.now());
  if (from < 8 * 60 || from + T_END / 60000 > 22 * 60 + 30) {
    exec.test.abort('Ngoài khung 08:00–22:30 giờ VN, xem 00-tong-quan §2');
  }
}

/** Token hỏng thì dừng ngay, không để 500 VU nhận 401. */
function checkTokens() {
  const probes = [CUSTOMER_TOKENS[0], CUSTOMER_TOKENS[CUSTOMER_TOKENS.length - 1], staffToken(IDS.branches[0].manager)];
  probes.forEach((token) => {
    const res = http.get(`${BASE_URL}/api/me`, setupParams(token));
    if (res.status !== 200) exec.test.abort(`Token tạo trước không dùng được (GET /api/me → ${res.status}): chạy lại seed_pref.py`);
  });
}

export function setupParams(token) {
  return {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json; charset=utf-8' },
    tags: { kind: 'setup', name: 'setup', phase: 'setup' },
  };
}

// ================================================================ bảng kết quả

function report(module, apis, flows, summary) {
  const values = (key) => (summary.metrics[key] || { values: {} }).values;
  const round = (v) => (v === undefined || v === null ? '–' : Math.round(v));
  const pct = (v) => (v === undefined || v === null ? '–' : `${(v * 100).toFixed(2)} %`);
  const holdMinutes = SMOKE ? null : (T_DOWN - T_MAIN) / 60000;
  const missing = [];

  const rows = apiIds(apis).map((id) => {
    const [code] = id.split('.');
    const [method, path, kind] = apis[code];
    const d = values(`http_req_duration{api:${id},phase:main}`);
    const count = values(`http_reqs{api:${id},phase:main}`).count || 0;
    const errors = count > 0 ? values(`unexpected_errors{api:${id},phase:main}`).rate : null;
    let verdict;
    if (count === 0) { missing.push(id); verdict = 'chưa gọi'; }
    else if (SMOKE) verdict = errors > 0 ? 'SAI STATUS' : 'đúng status';
    else if (count < MIN_SAMPLES) verdict = 'không đủ mẫu';
    else verdict = d['p(95)'] <= LIMIT[kind] && d['p(99)'] <= LIMIT.p99 && errors < 0.01 ? 'đạt' : 'KHÔNG ĐẠT';
    return `| ${id} | \`${method} ${path}\` | ${kind} | ${count} | ${count ? `${round(d.med)} | ${round(d['p(95)'])} | ${round(d['p(99)'])} | ${round(d.max)}` : '– | – | – | –'} | ${pct(errors)} | ${verdict} |`;
  });

  const groups = ['read', 'write', 'auth', 'support'].map((k) => {
    const d = values(`http_req_duration{kind:${k},phase:main}`);
    return d['p(95)'] ? `| ${k} | ${round(d.med)} | ${round(d['p(95)'])} | ${round(d['p(99)'])} | ${LIMIT[k] || 'không xét'} |` : null;
  }).filter((x) => x);

  const flowRows = flows.map((f) => {
    const done = values(`flow_completed{flow:${f.name},phase:main}`).count || 0;
    const failed = values(`flow_failed{flow:${f.name},phase:main}`).count || 0;
    const perMinute = holdMinutes ? (done / holdMinutes).toFixed(1) : '–';
    return `| ${f.name} | ${done} | ${perMinute} | ${failed} | ${done + failed ? pct(failed / (done + failed)) : '–'} |`;
  });

  const md = [
    `# ${module} — ${SMOKE ? 'chạy thử 1 VU' : `${VUS} VU, giữ ${STAGES.hold}`}`, '',
    'Chỉ tính pha giữ tải. Thời gian tính bằng ms, đo phía k6.', '',
    `Tổng request: ${values('http_reqs{phase:main}').count || 0}; 5xx: ${pct(values(SMOKE ? 'server_errors' : 'server_errors{phase:main}').rate)}; status ngoài dự kiến: ${pct(values(SMOKE ? 'unexpected_errors' : 'unexpected_errors{phase:main}').rate)}.`, '',
    '| Nhóm | p50 | p95 | p99 | Ngưỡng p95 |', '|---|---|---|---|---|', ...groups, '',
    '| Mã | Endpoint | Nhóm | Mẫu | p50 | p95 | p99 | max | Lỗi | Kết luận |', '|---|---|---|---|---|---|---|---|---|---|', ...rows, '',
    '| Luồng | Hoàn tất | / phút | Hỏng | Tỉ lệ hỏng |', '|---|---|---|---|---|', ...flowRows, '',
    missing.length ? `**Chưa gọi:** ${missing.join(', ')}` : 'Mọi API đều được gọi.', '',
  ].join('\n');

  const out = { stdout: `\n${md}\n` };
  if (__ENV.OUT_DIR) {
    out[`${__ENV.OUT_DIR}/bang-api.md`] = md;
    out[`${__ENV.OUT_DIR}/summary.json`] = JSON.stringify(summary, null, 1);
  }
  return out;
}

