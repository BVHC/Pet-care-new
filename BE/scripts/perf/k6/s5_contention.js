// S5 — tranh chấp có chủ đích (ADR-0166 D17). Mọi VU chạy luồng S3 ở CÙNG chi nhánh và bán CÙNG một mặt hàng:
//   - đặt lịch xếp hàng trên khóa dòng `branches` (AppointmentBookingService, FOR NO KEY UPDATE);
//   - thu tiền xếp hàng trên khóa các lô của mặt hàng (StockLotDao.issueForPayment, FOR NO KEY UPDATE);
//   - mã Visit / Order / Payment xếp hàng trên `document_counters` (DocumentCodeGenerator) — như ở tải thường.
// Mục tiêu là độ trễ và tỉ lệ 409 dưới tranh chấp, không phải throughput; vì vậy KHÔNG đặt threshold đạt / trượt.
//
//   k6 run -e VUS=50 BE/scripts/perf/k6/s5_contention.js
//   k6 run -e VUS=50 -e PERF_BRANCH=1 -e PERF_GOODS=<productId> BE/scripts/perf/k6/s5_contention.js

import { IDS, settings } from './lib/common.js';
import { s3 } from './lib/scenarios.js';

// Mặc định chi nhánh 1 và mặt hàng đầu tiên nếu không truyền PERF_BRANCH / PERF_GOODS.
settings.branch = settings.branch || 1;
settings.goods = settings.goods || IDS.goods[0];
settings.phase = 'contention';

const VUS = Number(__ENV.VUS || 50);

export const options = {
  stages: [
    { duration: __ENV.RAMP || '1m', target: VUS },
    { duration: __ENV.HOLD || '5m', target: VUS },
    { duration: __ENV.DOWN || '30s', target: 0 },
  ],
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    'http_req_duration{name:/api/appointments}': ['max>=0'],
    'http_req_duration{name:/api/payments}': ['max>=0'],
    'http_req_duration{name:/api/visits (appointment)}': ['max>=0'],
    'http_req_duration{name:/api/visits (walk-in)}': ['max>=0'],
    'unexpected_errors': ['rate>=0'],
    'flow_completed': ['count>=0'],
    'flow_failed': ['count>=0'],
  },
};

export default function () {
  s3();
}
