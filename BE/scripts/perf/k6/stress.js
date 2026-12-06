// Stress tìm điểm gãy (ADR-0172 D22): cùng hỗn hợp 45 / 35 / 20 như mix.js, tăng bậc 100 → 200 → 400 → 600 → 800 VU,
// mỗi bậc giữ STEP_HOLD (mặc định 3 phút). Dừng sớm (abortOnFail) khi p95 của mọi request pha main vượt STRESS_P95
// (mặc định 5 000 ms) hoặc status ngoài dự kiến vượt STRESS_ERR (mặc định 5 %). Điểm gãy = số VU lúc dừng (vus_max
// trong summary, và đường VU trên Grafana).
//
//   k6 run BE/scripts/perf/k6/stress.js
//   k6 run -e STEPS=50,100,150 -e STEP_HOLD=30s -e STRESS_P95=50 BE/scripts/perf/k6/stress.js   # thử dừng sớm
//
// Lưu ý: threshold của k6 tính dồn từ đầu lần chạy, không theo cửa sổ: p95 dồn tụt sau p95 tức thời nên k6 dừng muộn
// hơn lúc gãy thật vài chục giây. Đọc điểm gãy trên Grafana (p95 theo thời gian), số của k6 chỉ để dừng.

import { s1, s2, s3 } from './lib/scenarios.js';

const STEPS = (__ENV.STEPS || '100,200,400,600,800').split(',').map(Number);
const STEP_RAMP = __ENV.STEP_RAMP || '30s';
const STEP_HOLD = __ENV.STEP_HOLD || '3m';
const WARMUP = __ENV.WARMUP || '30s';
const SHARE = { s1: 45, s2: 35, s3: 20 };

function scenario(name) {
  const stages = [];
  for (const total of STEPS) {
    const target = Math.max(1, Math.round((total * SHARE[name]) / 100));
    stages.push({ duration: STEP_RAMP, target }, { duration: STEP_HOLD, target });
  }
  stages.push({ duration: '30s', target: 0 });
  return {
    executor: 'ramping-vus', exec: name, startTime: WARMUP, startVUs: 0, stages, gracefulRampDown: '30s',
    tags: { phase: 'main', scenario_group: name },
  };
}

export const options = {
  scenarios: {
    warmup: {
      executor: 'constant-vus', exec: 'warmup', vus: 20, duration: WARMUP, gracefulStop: '10s',
      tags: { phase: 'warmup' },
    },
    s1: scenario('s1'),
    s2: scenario('s2'),
    s3: scenario('s3'),
  },
  thresholds: {
    'http_req_duration{phase:main}': [
      { threshold: `p(95)<${Number(__ENV.STRESS_P95 || 5000)}`, abortOnFail: true, delayAbortEval: '60s' },
    ],
    'unexpected_errors{phase:main}': [
      { threshold: `rate<${Number(__ENV.STRESS_ERR || 0.05)}`, abortOnFail: true, delayAbortEval: '60s' },
    ],
    'http_reqs{phase:main}': ['count>=0'],
    'http_reqs{kind:read,phase:main}': ['count>=0'],
    'http_reqs{kind:write,phase:main}': ['count>=0'],
    'http_req_duration{kind:read,phase:main}': ['max>=0'],
    'http_req_duration{kind:write,phase:main}': ['max>=0'],
    'server_errors{phase:main}': ['rate>=0'],
    'flow_completed': ['count>=0'],
    'flow_failed': ['count>=0'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function warmup() {
  if (Math.random() < 0.5) s1(); else s2();
}

export { s1, s2, s3 };
