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
    cache_diag = cache_diagnostics(prom, d, sub, t1)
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
        "cache_diag": cache_diag,
    }


def over_threshold(prom, d, t1):
    """Số lệnh Redis của cache chậm hơn 100 / 300 / 1000 ms = tổng - số lệnh rơi vào bucket le ≤ ngưỡng."""
    out = {}
    total = f"sum(increase(petcare_cache_redis_seconds_count{{{API}}}[{d}]))"
    for le in ("0.1", "0.3", "1.0"):
        within = f'sum(increase(petcare_cache_redis_seconds_bucket{{{API}, le="{le}"}}[{d}]))'
        value = prom.scalar(f"{total} - {within}", t1)
        if value is not None:
            out[f">{int(float(le) * 1000)}ms"] = round(value)
    return out


def cache_diagnostics(prom, d, sub, t1):
    """Chẩn đoán cache Redis (phương án D, 10/12/2026): bỏ qua theo lý do, bump, độ trễ lệnh Redis phía BE (do luồng gọi
    chờ) và phía Lettuce, GC, thread JVM. Metric chưa có (image cũ) thì để trống."""

    def by(expr, *labels):
        out = {}
        for r in prom.query(expr, t1):
            key = ":".join(r["metric"].get(label, "?") for label in labels)
            value = float(r["value"][1])
            out[key] = None if value != value else round(value, 4)
        return out

    def ms_map(m):
        return {k: (None if v is None else round(v * 1000, 1)) for k, v in m.items()}

    redis_bucket = f"petcare_cache_redis_seconds_bucket{{{API}}}"
    gc_max = by(f"max by (gc, action) (max_over_time(jvm_gc_pause_seconds_max{{{API}}}{sub}))", "gc", "action")
    return {
        "breaker_trips": prom.scalar(f"sum(increase(petcare_cache_unavailable_total{{{API}}}[{d}]))", t1),
        "bypass_by_region_reason": {k: round(v) for k, v in by(
            f"sum by (region, reason) (increase(petcare_cache_bypass_total{{{API}}}[{d}]))", "region", "reason").items()
            if v is not None},
        "bumps_by_outcome": {k: round(v) for k, v in by(
            f"sum by (outcome) (increase(petcare_cache_bumps_total{{{API}}}[{d}]))", "outcome").items()
            if v is not None},
        # Thời gian luồng gọi chờ một lệnh Redis (gồm đói CPU, dừng GC); bucket 1…2000 ms, timeout cấu hình 300 ms
        "redis_calls": {k: round(v) for k, v in by(
            f"sum by (op, outcome) (increase(petcare_cache_redis_seconds_count{{{API}}}[{d}]))", "op", "outcome").items()
            if v is not None},
        "redis_avg_ms": ms_map(by(
            f"sum by (op) (increase(petcare_cache_redis_seconds_sum{{{API}}}[{d}])) / "
            f"sum by (op) (increase(petcare_cache_redis_seconds_count{{{API}}}[{d}]))", "op")),
        "redis_p50_ms": ms_map(by(f"histogram_quantile(0.5, sum by (le, op) (increase({redis_bucket}[{d}])))", "op")),
        "redis_p95_ms": ms_map(by(f"histogram_quantile(0.95, sum by (le, op) (increase({redis_bucket}[{d}])))", "op")),
        "redis_p99_ms": ms_map(by(f"histogram_quantile(0.99, sum by (le, op) (increase({redis_bucket}[{d}])))", "op")),
        "redis_max_ms": ms_map(by(f"max by (op) (max_over_time(petcare_cache_redis_seconds_max{{{API}}}{sub}))", "op")),
        # Số lệnh vượt ngưỡng: tổng - số lệnh ≤ ngưỡng (bucket le tính bằng giây)
        "redis_over_ms": over_threshold(prom, d, t1),
        # Lettuce đo từ lúc gửi lệnh tới lúc có kết quả trên luồng netty (không gồm luồng gọi chờ được lập lịch lại)
        "lettuce_calls": {k: round(v) for k, v in by(
            f"sum by (command) (increase(lettuce_command_completion_seconds_count{{{API}}}[{d}]))", "command").items()
            if v is not None},
        "lettuce_avg_ms": ms_map(by(
            f"sum by (command) (increase(lettuce_command_completion_seconds_sum{{{API}}}[{d}])) / "
            f"sum by (command) (increase(lettuce_command_completion_seconds_count{{{API}}}[{d}]))", "command")),
        "lettuce_max_ms": ms_map(by(
            f"max by (command) (max_over_time(lettuce_command_completion_seconds_max{{{API}}}{sub}))", "command")),
        "gc": {
            "pauses": rounded(prom.scalar(f"sum(increase(jvm_gc_pause_seconds_count{{{API}}}[{d}]))", t1), 0),
            "pause_total_s": rounded(prom.scalar(f"sum(increase(jvm_gc_pause_seconds_sum{{{API}}}[{d}]))", t1), 3),
            "pause_max_ms_by_gc": ms_map(gc_max),
            "pauses_by_gc": {k: round(v) for k, v in by(
                f"sum by (gc, action) (increase(jvm_gc_pause_seconds_count{{{API}}}[{d}]))", "gc", "action").items()
                if v is not None},
        },
        "jvm_threads_max": by(f"max by (state) (max_over_time(jvm_threads_states_threads{{{API}}}{sub}))", "state"),
    }


def containers(path, t0, t1):
    """CPU (% của 1 CPU, docker stats) và RAM từng container trong cửa sổ đo, từ containers.csv của run.ps1."""
    if not path.exists():
        return None
    samples = {}
    for line in path.read_text(encoding="utf-8-sig").splitlines()[1:]:
        parts = line.split(",")
        if len(parts) < 4:
            continue
        try:
            epoch, name, cpu = float(parts[0]), parts[1], float(parts[2])
        except ValueError:
            continue
        if t0 <= epoch <= t1:
            mem = parts[3].split("/")[0].strip()
            samples.setdefault(name, []).append((cpu, mem))
    out = {}
    for name, values in samples.items():
        cpus = sorted(v[0] for v in values)
        out[name] = {"samples": len(cpus), "cpu_avg_pct": round(sum(cpus) / len(cpus), 1),
                     "cpu_p95_pct": cpus[min(len(cpus) - 1, int(len(cpus) * 0.95))], "cpu_max_pct": cpus[-1],
                     "mem_last": values[-1][1]}
    return out


def redis_stats(directory):
    """Số phía Redis từ redis.txt / redis-before.txt: thời gian thực thi lệnh, CPU Redis đã dùng, latency, slowlog."""
    path = directory / "redis.txt"
    if not path.exists():
        return None
    text = path.read_text(encoding="utf-8-sig")
    info = {}
    commands = {}
    for line in text.splitlines():
        line = line.strip()
        if line.startswith("cmdstat_"):
            name, _, rest = line.partition(":")
            fields = dict(kv.split("=", 1) for kv in rest.split(",") if "=" in kv)
            commands[name[8:]] = {"calls": int(fields.get("calls", 0)),
                                  "usec_per_call": float(fields.get("usec_per_call", 0)),
                                  "failed": int(fields.get("failed_calls", 0)),
                                  "rejected": int(fields.get("rejected_calls", 0))}
        elif line.startswith("latency_percentiles_usec_"):
            name, _, rest = line.partition(":")
            commands.setdefault(name[25:], {})["latency_usec"] = rest
        elif ":" in line and not line.startswith("#"):
            k, _, v = line.partition(":")
            info[k] = v
    before = {}
    bpath = directory / "redis-before.txt"
    if bpath.exists():
        for line in bpath.read_text(encoding="utf-8-sig").splitlines():
            if ":" in line and not line.startswith("#"):
                k, _, v = line.strip().partition(":")
                before[k] = v

    def cpu(key):
        try:
            return round(float(info[key]) - float(before.get(key, 0)), 2)
        except (KeyError, ValueError):
            return None

    latency = text.split("# LATENCY LATEST", 1)[1].split("# SLOWLOG", 1)[0] if "# LATENCY LATEST" in text else ""
    latency = [l for l in latency.splitlines()[1:] if l.strip()]
    slowlog_len = None
    if "# SLOWLOG" in text:
        tail = [l for l in text.split("# SLOWLOG", 1)[1].splitlines()[1:] if l.strip()]
        slowlog_len = tail[0].strip() if tail else None
    return {
        "commands": commands,
        "used_cpu_sys_s": cpu("used_cpu_sys"),
        "used_cpu_user_s": cpu("used_cpu_user"),
        "total_commands_processed": info.get("total_commands_processed"),
        "connected_clients": info.get("connected_clients"),
        "blocked_clients": info.get("blocked_clients"),
        "used_memory_human": info.get("used_memory_human"),
        "keyspace_hits": info.get("keyspace_hits"),
        "keyspace_misses": info.get("keyspace_misses"),
        "evicted_keys": info.get("evicted_keys"),
        "latency_latest": latency,
        "slowlog_len": slowlog_len,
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
    data["containers"] = containers(args.dir / "containers.csv", data["window"]["start"], data["window"]["end"])
    data["redis_server"] = redis_stats(args.dir)
    out = args.dir / "server.json"
    out.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    h = data["hikari"]
    print(f"» server.json: BE {data['be_rps']} req/s, p95 {data['be_p95_ms']} ms, Hikari pending max "
          f"{h['pending_max']}, CPU BE avg {data['be_cpu']['avg']}, CPU máy avg {data['host']['host_cpu_avg']} %")


if __name__ == "__main__":
    main()
