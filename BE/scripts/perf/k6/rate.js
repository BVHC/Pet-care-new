// Tải theo số request / giây (mô hình mở, `ramping-arrival-rate`): RPS request mỗi giây, bất kể BE trả nhanh hay chậm.
// Khác mix.js (mô hình đóng, cố định số user ảo): ở đây BE chậm thì k6 thêm VU để giữ nhịp, nên độ trễ đo đúng ở tải
// danh nghĩa. Tiêu chí: p95 ≤ P95_MAX (mặc định 500 ms) cho cả đọc lẫn ghi.
//
//   k6 run -e RPS=100 BE/scripts/perf/k6/rate.js
//   k6 run -e RPS=500 -e HOLD=10m -e RAMP=2m BE/scripts/perf/k6/rate.js
//
// Tỉ lệ request: WRITE_SHARE % (mặc định 20) thuộc luồng khám S3, phần còn lại là đọc chia S1 : S2 = 45 : 35 như mix.js.
// Mỗi lượt S1 / S2 = 1 request; mỗi lượt S3 ≈ REQ_PER_FLOW request (≈ 11,4: thêm thú, đặt lịch, check-in, phân công,
// gọi, tiêm 3 bước hoặc khám 2 bước, hoàn tất, thêm hàng, xem trước, thu tiền), nên tốc độ luồng S3 =
// RPS × WRITE_SHARE / REQ_PER_FLOW. Không có think time (nhịp do arrival rate). Login / refresh gắn kind=auth,
// không tính vào tiêu chí. `dropped_iterations` > 0 nghĩa là k6 hết VU, không giữ được RPS danh nghĩa.

import { settings } from './lib/common.js';
import { s1, s2, s3 } from './lib/scenarios.js';

settings.think = false;

const RPS = Number(__ENV.RPS || __ENV.VUS || 100);
const WARMUP = __ENV.WARMUP || '1m';
const RAMP = __ENV.RAMP || '2m';
const HOLD = __ENV.HOLD || '10m';
const DOWN = __ENV.DOWN || '1m';
const WRITE_SHARE = Number(__ENV.WRITE_SHARE || 20) / 100;
const REQ_PER_FLOW = Number(__ENV.REQ_PER_FLOW || 11.4);
const P95_MAX = Number(__ENV.P95_MAX || 500);

// Tốc độ theo phút để giữ số nguyên khi luồng S3 < 1 / giây
const perMin = (rps) => Math.max(1, Math.round(rps * 60));
const READ_RPS = RPS * (1 - WRITE_SHARE);
const RATE = {
  s1: perMin((READ_RPS * 45) / 80),
  s2: perMin((READ_RPS * 35) / 80),
  s3: perMin((RPS * WRITE_SHARE) / REQ_PER_FLOW),
};
// VU tối đa: đủ giữ nhịp khi mỗi request mất tới ~4 s (đọc) / mỗi luồng ~60 s (ghi)
const MAX_VUS = {
  s1: Math.ceil((RATE.s1 / 60) * 4) + 20,
  s2: Math.ceil((RATE.s2 / 60) * 4) + 20,
  s3: Math.ceil((RATE.s3 / 60) * 60) + 10,
};

function main(name) {
  const target = RATE[name];
  return {
    executor: 'ramping-arrival-rate',
    exec: name,
    startTime: WARMUP,
    startRate: 0,
    timeUnit: '1m',
    preAllocatedVUs: Math.ceil(MAX_VUS[name] / 4),
    maxVUs: MAX_VUS[name],
    stages: [
      { duration: RAMP, target },
      { duration: HOLD, target },
      { duration: DOWN, target: 0 },
    ],
    gracefulStop: '60s',
    tags: { phase: 'main', scenario_group: name },
  };
}

export const options = {
  scenarios: {
    warmup: {
      executor: 'constant-arrival-rate', exec: 'warmup', rate: 20, timeUnit: '1s', duration: WARMUP,
      preAllocatedVUs: 20, maxVUs: 60, gracefulStop: '30s', tags: { phase: 'warmup' },
    },
    s1: main('s1'),
    s2: main('s2'),
    s3: main('s3'),
  },
  thresholds: {
    'http_req_duration{kind:read,phase:main}': [`p(95)<=${P95_MAX}`],
    'http_req_duration{kind:write,phase:main}': [`p(95)<=${P95_MAX}`],
    'server_errors{phase:main}': ['rate<0.001'],
    'unexpected_errors{phase:main}': ['rate<0.01'],
    // Không phải tiêu chí: để summary xuất riêng từng nhóm
    'http_req_duration{phase:main}': ['max>=0'],
    'http_reqs{phase:main}': ['count>=0'],
    'http_reqs{kind:read,phase:main}': ['count>=0'],
    'http_reqs{kind:write,phase:main}': ['count>=0'],
    'http_req_duration{kind:auth}': ['max>=0'],
    'dropped_iterations': ['count>=0'],
    'flow_completed': ['count>=0'],
    'flow_failed': ['count>=0'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function warmup() {
  if (Math.random() < 0.5) s1(); else s2();
}

export { s1, s2, s3 };
