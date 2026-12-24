"""Diễn biến theo từng đoạn 3 phút của một lần đo, đọc từ Prometheus của petcare-perf: python timeline.py <thư mục kết quả>."""
import json
import sys
import urllib.parse
import urllib.request
from pathlib import Path

folder = Path(sys.argv[1])
window = json.loads((folder / 'server.json').read_text(encoding='utf-8-sig'))['window']
STEP = 180


def value(expr, at):
    url = 'http://127.0.0.1:9092/api/v1/query?' + urllib.parse.urlencode({'query': expr, 'time': at})
    result = json.load(urllib.request.urlopen(url))['data']['result']
    return float(result[0]['value'][1]) if result else float('nan')


def avg_ms(metric, labels='', by=''):
    return f'1000*sum(rate({metric}_sum{labels}[{STEP}s]))/sum(rate({metric}_count{labels}[{STEP}s]))'


H = 'http_server_requests_seconds'
COLUMNS = {
    'req/s': f'sum(rate({H}_count[{STEP}s]))',
    'avg_ms': avg_ms(H),
    'giu_kn_ms': avg_ms('hikaricp_connections_usage_seconds'),
    'cho_kn_ms': avg_ms('hikaricp_connections_acquire_seconds'),
    'kn_ban': f'avg_over_time(hikaricp_connections_active[{STEP}s])',
    'cpu': f'100*avg_over_time(process_cpu_usage[{STEP}s])',
    'gc_%': f'100*sum(rate(jvm_gc_pause_seconds_sum[{STEP}s]))',
    'capphat_MB/s': f'sum(rate(jvm_gc_memory_allocated_bytes_total[{STEP}s]))/1e6',
    'GET_visits': avg_ms(H, '{method="GET",uri="/api/visits"}'),
    'POST_visits': avg_ms(H, '{method="POST",uri="/api/visits"}'),
    'GET_visit_1': avg_ms(H, '{method="GET",uri="/api/visits/{visitId}"}'),
    'dat_don': avg_ms(H, '{method="POST",uri="/api/me/online-orders"}'),
    'xac_nhan_ck': avg_ms(H, '{method="POST",uri="/api/online-orders/{onlineOrderId}/confirm-transfer"}'),
}
lines = ['phut\t' + '\t'.join(COLUMNS)]
at = window['start'] + STEP
while at <= window['end'] + 1:
    lines.append(f"{round((at - window['start']) / 60)}\t" + '\t'.join(f'{value(e, at):.1f}' for e in COLUMNS.values()))
    at += STEP
(folder / 'timeline.txt').write_text('\n'.join(lines) + '\n', encoding='utf-8')
print('\n'.join(lines))
