// Tải hỗn hợp chính (ADR-0166 D17–D20): VUS user đồng thời chia 45 % S1 / 35 % S2 / 20 % S3.
//
//   k6 run -e VUS=100 BE/scripts/perf/k6/mix.js
//   k6 run -e VUS=500 -e HOLD=10m -e RAMP=2m BE/scripts/perf/k6/mix.js
//
// Mô hình đóng `ramping-vus` (D19): khởi động WARMUP (mặc định 1 phút, 20 VU, gắn phase=warmup và không tính vào
// thresholds) → tăng dần RAMP → giữ HOLD → giảm DOWN. Mọi số đo chính lọc theo phase=main.

import { s1, s2, s3 } from './lib/scenarios.js';
import { thresholds } from './lib/thresholds.js';

const VUS = Number(__ENV.VUS || 100);
const WARMUP = __ENV.WARMUP || '1m';
const RAMP = __ENV.RAMP || '2m';
const HOLD = __ENV.HOLD || '10m';
const DOWN = __ENV.DOWN || '1m';
const SHARE = {
  s1: Number(__ENV.SHARE_S1 || 45),
  s2: Number(__ENV.SHARE_S2 || 35),
  s3: Number(__ENV.SHARE_S3 || 20),
};
const SHARE_TOTAL = SHARE.s1 + SHARE.s2 + SHARE.s3;

function main(name, exec) {
  const target = Math.max(1, Math.round((VUS * SHARE[name]) / SHARE_TOTAL));
  return {
    executor: 'ramping-vus',
    exec,
    startTime: WARMUP,
    startVUs: 0,
    stages: [
      { duration: RAMP, target },
      { duration: HOLD, target },
      { duration: DOWN, target: 0 },
    ],
    gracefulRampDown: '60s',
    tags: { phase: 'main', scenario_group: name },
  };
}

export const options = {
  scenarios: {
    warmup: {
      executor: 'constant-vus', exec: 'warmup', vus: Number(__ENV.WARMUP_VUS || 20), duration: WARMUP,
      gracefulStop: '30s', tags: { phase: 'warmup' },
    },
    s1: main('s1', 's1'),
    s2: main('s2', 's2'),
    s3: main('s3', 's3'),
  },
  thresholds: thresholds(),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  setupTimeout: '2m',
};

export function warmup() {
  if (Math.random() < 0.5) s1(); else s2();
}

export { s1, s2, s3 };
