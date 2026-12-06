#!/usr/bin/env python3
"""Số liệu phía máy chủ của MỘT lần chạy k6 → `server.json` (ADR-0172 D23, plan E11).

run.ps1 gọi sau mỗi lần chạy, với thư mục kết quả có `window.json` (thời điểm bắt đầu / kết thúc, CPU máy Windows).
Cửa sổ đo = từ mẫu đầu tới mẫu cuối của `k6_http_reqs_total{testid, phase="main"}` (bỏ pha warmup); không có thì lấy cả
khoảng trong `window.json`. Truy vấn Prometheus của stack perf (mặc định http://localhost:9092).

    python BE/scripts/perf/collect_metrics.py <thư mục kết quả> [--prometheus http://localhost:9092]

Chỉ dùng thư viện chuẩn.
"""

import argparse
import json
import sys
import urllib.parse
import urllib.request
from pathlib import Path

API = 'application="petcare-api"'
URI = 'uri!~"/actuator.*|/livez|/readyz"'


class Prom:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def _get(self, path, params):
        url = f"{self.base}{path}?{urllib.parse.urlencode(params)}"
        with urllib.request.urlopen(url, timeout=30) as response:
            body = json.loads(response.read())
        if body.get("status") != "success":
            raise RuntimeError(f"Prometheus lỗi: {body}")
        return body["data"]["result"]

    def query(self, expr, at):
        return self._get("/api/v1/query", {"query": expr, "time": f"{at:.3f}"})

    def scalar(self, expr, at):
        result = self.query(expr, at)
        if not result:
            return None
        value = float(result[0]["value"][1])
        return None if value != value else value  # NaN → None

    def series(self, expr, start, end, step=5):
        return self._get("/api/v1/query_range", {"query": expr, "start": f"{start:.3f}", "end": f"{end:.3f}",
                                                 "step": str(step)})


def main_window(prom, testid, start, end):
    """Mẫu đầu / cuối của request pha main (k6 đẩy mỗi ~5 s)."""
    result = prom.series(f'sum(k6_http_reqs_total{{testid="{testid}", phase="main"}})', start, end)
    points = [float(t) for t, _ in result[0]["values"]] if result else []
    if len(points) >= 2:
        return points[0], points[-1], True
    return start, end, False


def rounded(value, digits=4):
    return None if value is None else round(value, digits)


def collect(prom, testid, start, end):
    t0, t1, from_k6 = main_window(prom, testid, start, end)
    span = max(int(t1 - t0), 10)
    d = f"{span}s"
    sub = f"[{d}:5s]"
    req = f"http_server_requests_seconds_count{{{API}, {URI}}}"
    bucket = f"http_server_requests_seconds_bucket{{{API}, {URI}}}"

    by_status = {r["metric"].get("status", "?"): round(float(r["value"][1]))
                 for r in prom.query(f"sum by (status) (increase({req}[{d}]))", t1)}
    # p95 của mọi endpoint (không chỉ top 10), để lọc được mọi endpoint chậm hơn một ngưỡng
    endpoints = []
    for r in prom.query(f"histogram_quantile(0.95, sum by (le, method, uri) (increase({bucket}[{d}])))", t1):
        value = float(r["value"][1])
        if value == value:
            endpoints.append({"endpoint": f'{r["metric"].get("method")} {r["metric"].get("uri")}',
                              "p95_ms": round(value * 1000, 1)})
    endpoints.sort(key=lambda x: -x["p95_ms"])
    top = endpoints[:10]
    # Cache Redis (ADR-0173): số lượt theo vùng và kết quả hit / miss / bypass
    cache = {}
    for r in prom.query(f"sum by (region, result) (increase(petcare_cache_requests_total{{{API}}}[{d}]))", t1):
        region = cache.setdefault(r["metric"].get("region", "?"), {})
        region[r["metric"].get("result", "?")] = round(float(r["value"][1]))
    for region in cache.values():
        total = sum(region.values())
        region["hit_ratio"] = round(region.get("hit", 0) / total, 3) if total else None
    jobs = {f'{r["metric"].get("job")}:{r["metric"].get("outcome")}': round(float(r["value"][1]))
            for r in prom.query(f"sum by (job, outcome) (increase(petcare_job_runs_total{{{API}}}[{d}])) > 0", t1)}

    acquire_sum = prom.scalar(f"sum(increase(hikaricp_connections_acquire_seconds_sum{{{API}}}[{d}]))", t1)
    acquire_count = prom.scalar(f"sum(increase(hikaricp_connections_acquire_seconds_count{{{API}}}[{d}]))", t1)

    def ms(value):
        return None if value is None else round(value * 1000, 1)

    return {
        "window": {"start": t0, "end": t1, "seconds": span, "from_k6_samples": from_k6},
        "be_rps": rounded(prom.scalar(f"sum(increase({req}[{d}])) / {span}", t1), 2),
        "be_p95_ms": ms(prom.scalar(f"histogram_quantile(0.95, sum by (le) (increase({bucket}[{d}])))", t1)),
        "be_p99_ms": ms(prom.scalar(f"histogram_quantile(0.99, sum by (le) (increase({bucket}[{d}])))", t1)),
        "requests_by_status": by_status,
        "be_avg_ms": ms(prom.scalar(f"sum(increase(http_server_requests_seconds_sum{{{API}, {URI}}}[{d}])) / "
                                    f"sum(increase({req}[{d}]))", t1)),
        "be_p50_ms": ms(prom.scalar(f"histogram_quantile(0.5, sum by (le) (increase({bucket}[{d}])))", t1)),
        "top10_p95": top,
        "endpoints_p95": endpoints,
        "cache": cache,
        # cần server.tomcat.mbeanregistry.enabled=true (profile docker); None nếu chưa có metric
        "tomcat_threads_busy_max": prom.scalar(f"max_over_time(sum(tomcat_threads_busy_threads{{{API}}}){sub})", t1),
        "hikari": {
            "max": prom.scalar(f"max_over_time(sum(hikaricp_connections_max{{{API}}}){sub})", t1),
            "active_max": prom.scalar(f"max_over_time(sum(hikaricp_connections_active{{{API}}}){sub})", t1),
            "active_avg": rounded(prom.scalar(f"avg_over_time(sum(hikaricp_connections_active{{{API}}}){sub})", t1), 2),
            "pending_max": prom.scalar(f"max_over_time(sum(hikaricp_connections_pending{{{API}}}){sub})", t1),
            "pending_avg": rounded(prom.scalar(f"avg_over_time(sum(hikaricp_connections_pending{{{API}}}){sub})", t1), 2),
            "acquire_avg_ms": ms(acquire_sum / acquire_count) if acquire_sum is not None and acquire_count else None,
            "acquire_max_ms": ms(prom.scalar(f"max_over_time(max(hikaricp_connections_acquire_seconds_max{{{API}}}){sub})",
                                             t1)),
            "timeouts": prom.scalar(f"sum(increase(hikaricp_connections_timeout_total{{{API}}}[{d}]))", t1),
        },
        # process_cpu_usage = tỉ lệ trên số CPU JVM được cấp (trần cgroup BACKEND_CPUS), 1.0 = dùng hết
        "be_cpu": {
            "avg": rounded(prom.scalar(f"avg_over_time(max(process_cpu_usage{{{API}}}){sub})", t1)),
            "max": rounded(prom.scalar(f"max_over_time(max(process_cpu_usage{{{API}}}){sub})", t1)),
        },
        "heap_max_mb": rounded((prom.scalar(f'max_over_time(sum(jvm_memory_used_bytes{{{API}, area="heap"}}){sub})',
                                            t1) or 0) / 1048576, 1),
        "gc_pause_seconds": rounded(prom.scalar(f"sum(increase(jvm_gc_pause_seconds_sum{{{API}}}[{d}]))", t1), 3),
        "jobs": jobs,
    }


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="Số liệu máy chủ của một lần chạy k6 → server.json")
    parser.add_argument("dir", type=Path)
    parser.add_argument("--prometheus", default="http://localhost:9092")
    args = parser.parse_args()

    window = json.loads((args.dir / "window.json").read_text(encoding="utf-8-sig"))
    testid = args.dir.name
    data = collect(Prom(args.prometheus), testid, float(window["start"]), float(window["end"]))
    data["host"] = {k: window.get(k) for k in ("host_cpu_avg", "host_cpu_max", "host_cpu_samples")}
    out = args.dir / "server.json"
    out.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    h = data["hikari"]
    print(f"» server.json: BE {data['be_rps']} req/s, p95 {data['be_p95_ms']} ms, Hikari pending max "
          f"{h['pending_max']}, CPU BE avg {data['be_cpu']['avg']}, CPU máy avg {data['host']['host_cpu_avg']} %")


if __name__ == "__main__":
    main()
