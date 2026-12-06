// Chạy MỘT kịch bản riêng lẻ (ADR-0172 D2: đo từng nhóm endpoint; D19: soak) hoặc thử script.
//
//   k6 run -e S=s3 --vus 1 --iterations 1 BE/scripts/perf/k6/single.js    # thử luồng S3 một lượt
//   k6 run -e S=s2 -e VUS=100 BE/scripts/perf/k6/single.js                # chỉ nhân viên đọc, 100 VU
//   k6 run -e S=s1 -e VUS=200 -e HOLD=30m BE/scripts/perf/k6/single.js    # soak
//
// Khi có --vus / --iterations trên dòng lệnh thì k6 bỏ qua `stages` dưới đây.

import { s1, s2, s3 } from './lib/scenarios.js';
import { thresholds } from './lib/thresholds.js';

const FN = { s1, s2, s3 };
const S = __ENV.S || 's1';
if (!FN[S]) throw new Error(`S phải là s1 | s2 | s3, nhận ${S}`);

const VUS = Number(__ENV.VUS || 10);

export const options = {
  stages: [
    { duration: __ENV.RAMP || '2m', target: VUS },
    { duration: __ENV.HOLD || '10m', target: VUS },
    { duration: __ENV.DOWN || '1m', target: 0 },
  ],
  thresholds: thresholds(),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  FN[S]();
}
