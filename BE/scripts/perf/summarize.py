#!/usr/bin/env python3
"""Bảng tổng hợp một lô đo (ADR-0172 D23, plan E12): trung vị của các lần lặp, kèm min–max, theo cấu hình × kịch bản × VU.

Đọc mọi `BE/scripts/perf/results/<thư mục>/` khớp mẫu (summary.json của k6, server.json của collect_metrics.py, env.txt),
in bảng Markdown để dán vào docs/bao-cao/00-so-lieu.md.

    python BE/scripts/perf/summarize.py                       # mọi thư mục
    python BE/scripts/perf/summarize.py "20261206-*_C1_mix_*"  # một lô
    python BE/scripts/perf/summarize.py --exclude 20261206-0910_C1_mix_500vu_r2   # bỏ lần chạy không hợp lệ (E9)

Chỉ dùng thư viện chuẩn.
"""

import argparse
import json
import statistics
import sys
from pathlib import Path

RESULTS = Path(__file__).resolve().parent / "results"


def env_of(folder):
    env = {}
    path = folder / "env.txt"
    if path.exists():
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            if "=" in line:
                key, value = line.split("=", 1)
                env[key.strip()] = value.strip()
    return env


def metric(summary, key, field):
    value = summary.get("metrics", {}).get(key, {}).get(field)
    return None if value is None else float(value)


def run_row(folder):
    summary_path = folder / "summary.json"
    if not summary_path.exists():
        return None
    summary = json.loads(summary_path.read_text(encoding="utf-8-sig"))
    server_path = folder / "server.json"
    server = json.loads(server_path.read_text(encoding="utf-8-sig")) if server_path.exists() else {}
    env = env_of(folder)
    seconds = (server.get("window") or {}).get("seconds")
    flows = metric(summary, "flow_completed", "count")
    failed = metric(summary, "flow_failed", "count") or 0
    reqs_main = metric(summary, "http_reqs{phase:main}", "count")
    unexpected = metric(summary, "unexpected_errors{phase:main}", "value")
    server5xx = metric(summary, "server_errors{phase:main}", "value")
    hikari = server.get("hikari") or {}
    has_read = (metric(summary, "http_reqs{kind:read,phase:main}", "count") or 0) > 0
    has_write = (metric(summary, "http_reqs{kind:write,phase:main}", "count") or 0) > 0

    def only(flag, value):
        return value if flag else None

    return {
        "name": folder.name,
        "config": env.get("cau_hinh", "?").split(" ")[0],
        "script": "-".join(env.get("kich_ban", "?").split()),
        "vus": int(env.get("vus", "0") or 0),
        "rps": reqs_main / seconds if reqs_main and seconds else metric(summary, "http_reqs", "rate"),
        "read_p95": only(has_read, metric(summary, "http_req_duration{kind:read,phase:main}", "p(95)")),
        "read_p99": only(has_read, metric(summary, "http_req_duration{kind:read,phase:main}", "p(99)")),
        "write_p95": only(has_write, metric(summary, "http_req_duration{kind:write,phase:main}", "p(95)")),
        "write_p99": only(has_write, metric(summary, "http_req_duration{kind:write,phase:main}", "p(99)")),
        "err_pct": None if unexpected is None else unexpected * 100,
        "err5xx_pct": None if server5xx is None else server5xx * 100,
        "flows_min": flows / seconds * 60 if has_write and flows is not None and seconds else None,
        "flow_fail_pct": failed / (flows + failed) * 100 if flows is not None and (flows + failed) else None,
        "pending_max": hikari.get("pending_max"),
        "acquire_ms": hikari.get("acquire_avg_ms"),
        "cpu_be": None if (server.get("be_cpu") or {}).get("avg") is None else server["be_cpu"]["avg"] * 100,
        "cpu_host": (server.get("host") or {}).get("host_cpu_avg"),
        "vus_max": metric(summary, "vus", "max"),
    }


COLUMNS = [
    ("rps", "RPS", 1), ("read_p95", "p95 đọc (ms)", 0), ("read_p99", "p99 đọc (ms)", 0),
    ("write_p95", "p95 ghi (ms)", 0), ("write_p99", "p99 ghi (ms)", 0), ("err_pct", "lỗi ngoài dự kiến %", 2),
    ("err5xx_pct", "5xx %", 2), ("flows_min", "luồng khám / phút", 1), ("pending_max", "Hikari chờ max", 0),
    ("acquire_ms", "chờ kết nối TB (ms)", 1), ("cpu_be", "CPU BE TB %", 0), ("cpu_host", "CPU máy TB %", 0),
]


def cell(values, digits):
    values = [v for v in values if v is not None]
    if not values:
        return "—"
    fmt = f"{{:,.{digits}f}}"
    median = fmt.format(statistics.median(values))
    if len(values) == 1:
        return median
    return f"{median} ({fmt.format(min(values))}–{fmt.format(max(values))})"


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="Bảng trung vị của một lô đo k6")
    parser.add_argument("pattern", nargs="?", default="*", help="mẫu tên thư mục trong results/ (glob)")
    parser.add_argument("--exclude", nargs="*", default=[], help="tên thư mục bỏ qua (lần chạy không hợp lệ, E9)")
    parser.add_argument("--results", type=Path, default=RESULTS)
    args = parser.parse_args()

    rows = []
    for folder in sorted(args.results.glob(args.pattern)):
        if not folder.is_dir() or folder.name in args.exclude:
            continue
        row = run_row(folder)
        if row:
            rows.append(row)
    if not rows:
        sys.exit(f"Không có thư mục kết quả nào khớp {args.pattern} trong {args.results}")

    groups = {}
    for row in rows:
        groups.setdefault((row["config"], row["script"], row["vus"]), []).append(row)

    header = ["Cấu hình", "Kịch bản", "VU", "Số lần"] + [title for _, title, _ in COLUMNS]
    print("| " + " | ".join(header) + " |")
    print("|" + "|".join("---" for _ in header) + "|")
    for (config, script, vus), items in sorted(groups.items()):
        cells = [config, script, str(vus), str(len(items))]
        cells += [cell([i[key] for i in items], digits) for key, _, digits in COLUMNS]
        print("| " + " | ".join(cells) + " |")
    print()
    print("Mỗi ô: trung vị (min–max) của các lần lặp. RPS và luồng khám / phút tính trên pha main (bỏ warmup).")
    print("Lần chạy đã tính: " + ", ".join(r["name"] for r in rows))
    if args.exclude:
        print("Lần chạy loại (E9): " + ", ".join(args.exclude))
    stress = [r for r in rows if r["script"].startswith("stress")]
    for r in stress:
        print(f"Stress {r['name']}: VU tối đa đạt được {r['vus_max']}")


if __name__ == "__main__":
    main()
