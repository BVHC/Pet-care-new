// S6 — giới hạn tần suất đăng nhập theo IP (ADR-0100, ADR-0166 D5). Chỉ chạy khi BE bật rate limit
// (run.ps1 -RateLimit, tức PERF_RATE_LIMIT_ENABLED=true) và cửa sổ Redis đang trống (chờ > 60 s sau lần login cuối).
//
//   k6 run BE/scripts/perf/k6/s6_rate_limit.js
//
// 50 lượt login từ cùng một IP trong một cửa sổ 60 s: kỳ vọng đúng LIMIT (mặc định 30 = RATE_LIMIT_LOGIN_MAX) lượt 200,
// phần còn lại 429 kèm header Retry-After; không lượt nào 5xx.

import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';
import { BASE_URL, IDS, PASSWORD, customerEmail } from './lib/common.js';

const ATTEMPTS = Number(__ENV.ATTEMPTS || 50);
const LIMIT = Number(__ENV.LIMIT || 30);

const ok = new Counter('login_ok');
const limited = new Counter('login_429');
const other = new Counter('login_other');

export const options = {
  scenarios: {
    burst: { executor: 'shared-iterations', vus: ATTEMPTS, iterations: ATTEMPTS, maxDuration: '50s' },
  },
  tags: { phase: 'ratelimit' },
  thresholds: {
    login_ok: [`count==${LIMIT}`],
    login_429: [`count==${ATTEMPTS - LIMIT}`],
    login_other: ['count==0'],
  },
};

export default function () {
  const email = customerEmail(1 + (Math.floor(Math.random() * IDS.customers)));
  const res = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({ email, password: PASSWORD }), {
    headers: { 'Content-Type': 'application/json' },
    tags: { kind: 'auth', name: '/api/auth/login' },
    responseCallback: http.expectedStatuses(200, 429),
  });
  if (res.status === 200) ok.add(1);
  else if (res.status === 429) {
    limited.add(1);
    check(res, { '429 có Retry-After': (r) => Boolean(r.headers['Retry-After']) });
  } else other.add(1);
}
