// Hạ tầng chung cho các kịch bản k6 (ADR-0166). Không dùng package npm: k6 chỉ chạy JS thuần + module k6/*.
//
// Mọi request đi qua req(): gắn tag `kind` (read | write | auth | setup) và `name` (đường dẫn dạng mẫu, không chứa id)
// để thresholds và Grafana gom theo nhóm; status ngoài danh sách `expect` được đếm vào `unexpected_errors`, 5xx vào
// `server_errors` (D20). Envelope BE: { data, message, code } hoặc ErrorResponse { errorCode, message, … }.

import http from 'k6/http';
import exec from 'k6/execution';
import { check, sleep } from 'k6';
import { Rate, Counter } from 'k6/metrics';

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8083';

/**
 * Tag `phase` gắn vào TỪNG request và metric (không dùng options.tags: `k6 run --tag testid=…` của run.ps1 thay thế hẳn
 * options.tags, làm mất phase). Scenario tên `warmup` → phase=warmup; còn lại = settings.phase (mặc định main,
 * S5 đặt contention).
 */
function phaseNow() {
  return exec.scenario.name === 'warmup' ? 'warmup' : settings.phase;
}
export const IDS = JSON.parse(open('../data/ids.json'));
export const PASSWORD = IDS.password;

export const unexpectedErrors = new Rate('unexpected_errors');
export const serverErrors = new Rate('server_errors');
export const flowCompleted = new Counter('flow_completed');
export const flowFailed = new Counter('flow_failed');

// Status 4xx là kết quả nghiệp vụ hợp lệ của API: không để k6 tính vào http_req_failed mặc định.
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 499 }));

export class FlowError extends Error {}

export function req(method, path, { token = null, body = null, kind = 'read', name = path, expect = [200],
                                    query = null, allow401 = false } = {}) {
  let url = BASE_URL + path;
  if (query) {
    const qs = Object.keys(query)
      .filter((k) => query[k] !== undefined && query[k] !== null)
      .map((k) => `${encodeURIComponent(k)}=${encodeURIComponent(query[k])}`)
      .join('&');
    if (qs) url += `?${qs}`;
  }
  const params = {
    headers: { Accept: 'application/json' },
    tags: { kind, name, phase: phaseNow() },
    timeout: '60s',
  };
  if (token) params.headers.Authorization = `Bearer ${token}`;
  let payload = null;
  if (body !== null) {
    params.headers['Content-Type'] = 'application/json; charset=utf-8';
    payload = JSON.stringify(body);
  }
  const res = http.request(method, url, payload, params);
  // allow401: Session.call sẽ đăng nhập lại và gửi lại, nên 401 ở lần đầu không phải lỗi.
  const ok = expect.includes(res.status) || (allow401 && res.status === 401);
  const phase = params.tags.phase;
  unexpectedErrors.add(!ok, { kind, name, phase });
  serverErrors.add(res.status >= 500 || res.status === 0, { kind, name, phase });
  check(res, { [`${method} ${name} → ${expect.join('/')}`]: () => ok }, { kind });
  if (!ok && __ENV.DEBUG) {
    console.warn(`${method} ${name} → ${res.status} ${String(res.body).slice(0, 300)}`);
  }
  return res;
}

export function data(res) {
  try {
    const body = res.json();
    return (body && body.data) || {};
  } catch (e) {
    return {};
  }
}

export function errorText(res) {
  try {
    const body = res.json();
    return `${res.status} ${body.errorCode || ''} ${body.message || ''}`;
  } catch (e) {
    return `${res.status}`;
  }
}

/** Bước bắt buộc của một luồng: sai status thì dừng lượt (đếm flow_failed). */
export function must(res, expect, what) {
  if (!expect.includes(res.status)) {
    throw new FlowError(`${what}: ${errorText(res)}`);
  }
  return data(res);
}

/** Think time ngẫu nhiên (D18): mặc định 1–3 s, đổi bằng THINK_MIN / THINK_MAX (giây). */
export function think() {
  if (settings.think === false) return; // rate.js: mô hình mở, nhịp do arrival rate quyết định
  const min = Number(__ENV.THINK_MIN || 1);
  const max = Number(__ENV.THINK_MAX || 3);
  sleep(min + Math.random() * Math.max(0, max - min));
}

export function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

/** Chọn theo trọng số: [[weight, value], …]. */
export function weighted(entries) {
  const total = entries.reduce((s, e) => s + e[0], 0);
  let r = Math.random() * total;
  for (const [w, v] of entries) {
    r -= w;
    if (r < 0) return v;
  }
  return entries[entries.length - 1][1];
}

/** Giờ Việt Nam (UTC+7, không có giờ mùa hè) dưới dạng các trường của Date UTC. */
export function vnNow() {
  return new Date(Date.now() + 7 * 3600 * 1000);
}

export function vnToday() {
  return vnNow().toISOString().slice(0, 10);
}

export function vnDateOffset(days) {
  return new Date(Date.now() + 7 * 3600 * 1000 + days * 86400 * 1000).toISOString().slice(0, 10);
}

/** Email khách theo số thứ tự (seed_perf.py: kh0001…@perf.local). */
export function customerEmail(n) {
  return `kh${String(n).padStart(4, '0')}@perf.local`;
}

/**
 * Khách cho S1 (đọc) là 2/3 đầu, khách cho S3 (luồng ghi) là 1/3 cuối: S3 thêm thú mỗi lượt nên không làm lệch
 * GET /api/me/pets của S1.
 */
export function readCustomer(vu) {
  const pool = Math.floor((IDS.customers * 2) / 3);
  return customerEmail(1 + (vu % pool));
}

export function flowCustomer(vu) {
  const start = Math.floor((IDS.customers * 2) / 3);
  const pool = IDS.customers - start;
  return customerEmail(start + 1 + (vu % pool));
}

/**
 * Dồn tải (S5): `branch` = số thứ tự chi nhánh 1…n, `goods` = id mặt hàng bán kèm. Lấy từ PERF_BRANCH / PERF_GOODS;
 * script có thể ghi đè trong init context (k6 không cho ghi vào __ENV).
 */
export const settings = {
  phase: __ENV.PHASE || 'main',
  think: true,
  branch: __ENV.PERF_BRANCH ? Number(__ENV.PERF_BRANCH) : null,
  goods: __ENV.PERF_GOODS ? Number(__ENV.PERF_GOODS) : null,
};

export function branchOf(vu) {
  if (settings.branch) return IDS.branches[settings.branch - 1];
  return IDS.branches[vu % IDS.branches.length];
}
