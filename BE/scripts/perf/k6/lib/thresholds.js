// Tiêu chí đạt (ADR-0166 D20). Spec không có yêu cầu hiệu năng cho API (chỉ AI ≤ 5 s, docs/07 §13): đây là giả định
// ghi trong ADR, đổi bằng biến môi trường nếu cần (P95_READ, P95_WRITE, P99_ALL, ms).

const P95_READ = Number(__ENV.P95_READ || 500);
const P95_WRITE = Number(__ENV.P95_WRITE || 1000);
const P99_ALL = Number(__ENV.P99_ALL || 2000);

export function thresholds(phase = 'main') {
  return {
    [`http_req_duration{kind:read,phase:${phase}}`]: [`p(95)<${P95_READ}`, `p(99)<${P99_ALL}`],
    [`http_req_duration{kind:write,phase:${phase}}`]: [`p(95)<${P95_WRITE}`, `p(99)<${P99_ALL}`],
    [`server_errors{phase:${phase}}`]: ['rate<0.001'],
    [`unexpected_errors{phase:${phase}}`]: ['rate<0.01'],
    // Có để summary in / xuất riêng từng nhóm (không phải tiêu chí); summarize.py đọc các khóa này
    [`http_reqs{phase:${phase}}`]: ['count>=0'],
    [`http_reqs{kind:read,phase:${phase}}`]: ['count>=0'],
    [`http_reqs{kind:write,phase:${phase}}`]: ['count>=0'],
    'http_req_duration{kind:auth}': ['max>=0'],
    'flow_completed': ['count>=0'],
    'flow_failed': ['count>=0'],
  };
}
