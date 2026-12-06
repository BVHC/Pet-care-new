#!/usr/bin/env python3
"""Sinh dashboards/petcare-perf.json (ADR-0166 D7). Sửa panel ở đây rồi chạy lại, không sửa JSON bằng tay:

    python BE/scripts/perf/grafana/build_perf_dashboard.py

Số liệu máy khách đến từ k6 (`--out experimental-prometheus-rw`, K6_PROMETHEUS_RW_TREND_STATS=p(95),p(99),avg,max);
số liệu máy chủ từ /actuator/prometheus của BE (monitoring/README.md). Biến `testid` lọc theo một lần chạy (run.ps1 gắn
`--tag testid=<thư mục kết quả>`).
"""

import json
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parent / "dashboards" / "petcare-perf.json"
API = 'application="petcare-api"'
URI = 'uri!~"/actuator.*|/livez|/readyz"'
K6 = 'testid=~"$testid"'

panels = []
layout = {"row_y": 0, "bottom": 0}


def panel(title, targets, unit="short", x=0, w=12, h=8, description="", stack=False):
    """x = 0 mở hàng mới bên dưới hàng trước; x = 12 đặt cạnh panel trước trên cùng hàng."""
    if x == 0:
        layout["row_y"] = layout["bottom"]
    y = layout["row_y"]
    layout["bottom"] = max(layout["bottom"], y + h)
    panels.append({
        "id": len(panels) + 1,
        "type": "timeseries",
        "title": title,
        "description": description,
        "datasource": {"type": "prometheus", "uid": "prometheus"},
        "gridPos": {"x": x, "y": y, "w": w, "h": h},
        "fieldConfig": {"defaults": {"unit": unit, "custom": {
            "lineWidth": 1, "fillOpacity": 10, "showPoints": "never",
            "stacking": {"mode": "normal" if stack else "none"}}}, "overrides": []},
        "options": {"legend": {"displayMode": "table", "placement": "bottom", "calcs": ["mean", "max", "lastNotNull"]},
                    "tooltip": {"mode": "multi", "sort": "desc"}},
        "targets": [{"refId": chr(65 + i), "expr": expr, "legendFormat": legend}
                    for i, (expr, legend) in enumerate(targets)],
    })


# --- máy khách (k6)
panel("k6 · user ảo (VU)", [(f"sum(k6_vus{{{K6}}})", "VU")])
panel("k6 · request/giây theo nhóm", [(f"sum by (kind) (rate(k6_http_reqs_total{{{K6}}}[30s]))", "{{kind}}")],
      unit="reqps", x=12)
panel("k6 · p95 theo nhóm (đọc / ghi / auth)",
      [(f"max by (kind) (k6_http_req_duration_p95{{{K6}}})", "p95 {{kind}}"),
       (f"max by (kind) (k6_http_req_duration_p99{{{K6}}})", "p99 {{kind}}")], unit="s")
panel("k6 · tỉ lệ request lỗi", [(f"avg by (kind) (k6_http_req_failed_rate{{{K6}}})", "{{kind}}")],
      unit="percentunit", x=12)

# --- máy chủ (BE)
panel("BE · request/giây", [(f"sum(rate(http_server_requests_seconds_count{{{API}, {URI}}}[30s]))", "RPS")],
      unit="reqps")
panel("BE · request theo mã trạng thái",
      [(f'sum by (status) (rate(http_server_requests_seconds_count{{{API}, {URI}}}[30s]))', "{{status}}")],
      unit="reqps", x=12, stack=True)
panel("BE · p95 theo endpoint (top 10)",
      [(f"topk(10, histogram_quantile(0.95, sum by (le, method, uri) "
        f"(rate(http_server_requests_seconds_bucket{{{API}, {URI}}}[1m]))))", "{{method}} {{uri}}")], unit="s", w=24,
      h=10)
panel("Hikari · kết nối DB", [
    (f"sum(hikaricp_connections_active{{{API}}})", "active"),
    (f"sum(hikaricp_connections_idle{{{API}}})", "idle"),
    (f"sum(hikaricp_connections_pending{{{API}}})", "pending (đang chờ)"),
    (f"sum(hikaricp_connections_max{{{API}}})", "max")],
      description="pending > 0 kéo dài nghĩa là pool là nút cổ chai (so C1 / C2).")
panel("Hikari · thời gian chờ lấy kết nối (trung bình)", [
    (f"sum(rate(hikaricp_connections_acquire_seconds_sum{{{API}}}[30s])) / "
     f"clamp_min(sum(rate(hikaricp_connections_acquire_seconds_count{{{API}}}[30s])), 1e-9)", "acquire"),
    (f"sum(rate(hikaricp_connections_timeout_total{{{API}}}[30s]))", "timeout / s")], unit="s", x=12)
panel("JVM · CPU", [(f"max(process_cpu_usage{{{API}}})", "process"),
                    (f"max(system_cpu_usage{{{API}}})", "container")], unit="percentunit")
panel("JVM · heap", [(f'sum(jvm_memory_used_bytes{{{API}, area="heap"}})', "used"),
                     (f'sum(jvm_memory_max_bytes{{{API}, area="heap"}})', "max")], unit="bytes", x=12)
panel("JVM · thời gian dừng GC / giây", [(f"sum by (gc) (rate(jvm_gc_pause_seconds_sum{{{API}}}[1m]))", "{{gc}}")],
      unit="s")
panel("Job nền chạy trong lúc đo", [
    (f"sum by (job, outcome) (increase(petcare_job_runs_total{{{API}}}[1m])) > 0", "{{job}} {{outcome}}")],
      x=12, description="Đối chiếu đỉnh độ trễ với job (D2).")

dashboard = {
    "uid": "petcare-perf",
    "title": "Pet Care · Đo tải k6",
    "tags": ["petcare", "perf", "k6"],
    "timezone": "Asia/Ho_Chi_Minh",
    "schemaVersion": 39,
    "version": 1,
    "editable": False,
    "refresh": "5s",
    "time": {"from": "now-30m", "to": "now"},
    "templating": {"list": [{
        "name": "testid", "label": "Lần chạy", "type": "query",
        "datasource": {"type": "prometheus", "uid": "prometheus"},
        "query": {"query": "label_values(k6_vus, testid)", "refId": "testid"},
        "definition": "label_values(k6_vus, testid)",
        "refresh": 2, "includeAll": True, "multi": True, "allValue": ".*",
        "current": {"text": "All", "value": "$__all"}}]},
    "panels": panels,
}

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(json.dumps(dashboard, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"Đã ghi {OUT} ({len(panels)} panel)")
