"""Sinh monitoring/grafana/dashboards/petcare-overview.json: dashboard duy nhất "Pet Care · Hệ thống BE" (docs/adr/0155, 0160).

Chỉ dùng số liệu mà BE xuất ở /actuator/prometheus (không exporter): HTTP, JVM, CPU, pool DB HikariCP, lệnh Redis
(Lettuce), rate limit, outbox ST20, job định kỳ. Meter nghiệp vụ / AI vẫn có trong BE nhưng không vẽ (ADR-0160).
Chạy lại khi đổi panel, từ gốc repo:
    python monitoring/grafana/tools/build_overview.py monitoring/grafana/dashboards/petcare-overview.json
"""
import json
import sys
from pathlib import Path

DST = Path(sys.argv[1])
DS = {"type": "prometheus", "uid": "prometheus"}
APP = 'application="petcare-api"'
HTTP = f'{APP}, uri!~"/actuator.*|/livez|/readyz"'

panels = []
y = 0
next_id = 1


def _id():
    global next_id
    next_id += 1
    return next_id - 1


def row(title):
    global y
    panels.append({"type": "row", "title": title, "id": _id(), "collapsed": False,
                   "gridPos": {"h": 1, "w": 24, "x": 0, "y": y}, "panels": []})
    y += 1


def target(expr, legend="", instant=False, fmt=None):
    t = {"datasource": DS, "expr": expr, "legendFormat": legend, "refId": "A", "range": not instant,
         "instant": instant}
    if fmt:
        t["format"] = fmt
    return t


def refs(targets):
    for i, t in enumerate(targets):
        t["refId"] = chr(ord("A") + i)
    return targets


def stat(title, x, w, targets, unit="short", description="", thresholds=None, decimals=None, h=4, mappings=None):
    steps = thresholds or [{"color": "green", "value": None}]
    defaults = {"unit": unit, "thresholds": {"mode": "absolute", "steps": steps}, "mappings": mappings or []}
    if decimals is not None:
        defaults["decimals"] = decimals
    return {"type": "stat", "title": title, "description": description, "id": _id(), "datasource": DS,
            "gridPos": {"h": h, "w": w, "x": x, "y": y}, "targets": refs(targets),
            "fieldConfig": {"defaults": defaults, "overrides": []},
            "options": {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                        "colorMode": "value", "graphMode": "area", "justifyMode": "auto", "textMode": "auto"}}


def series(title, x, w, targets, unit="short", description="", h=8, stack=False, bars=False):
    custom = {"drawStyle": "bars" if bars else "line", "lineWidth": 1, "fillOpacity": 30 if bars else 10,
              "showPoints": "never", "spanNulls": True,
              "stacking": {"mode": "normal" if stack else "none", "group": "A"}}
    return {"type": "timeseries", "title": title, "description": description, "id": _id(), "datasource": DS,
            "gridPos": {"h": h, "w": w, "x": x, "y": y}, "targets": refs(targets),
            "fieldConfig": {"defaults": {"unit": unit, "custom": custom}, "overrides": []},
            "options": {"legend": {"displayMode": "table", "placement": "bottom", "calcs": ["lastNotNull", "max"]},
                        "tooltip": {"mode": "multi", "sort": "desc"}}}


def table(title, x, w, expr, columns, description="", h=8):
    return {"type": "table", "title": title, "description": description, "id": _id(), "datasource": DS,
            "gridPos": {"h": h, "w": w, "x": x, "y": y},
            "targets": refs([target(expr, instant=True, fmt="table")]),
            "fieldConfig": {"defaults": {}, "overrides": []},
            "options": {"showHeader": True, "sortBy": [{"displayName": "Value", "desc": True}]},
            "transformations": [{"id": "organize", "options": {
                "excludeByName": {"Time": True},
                "renameByName": columns}}]}


def advance(h):
    global y
    y += h


def avg(metric, by=""):
    """Trung bình theo thời gian của một Timer: rate(sum) / rate(count), tránh chia cho 0."""
    group = f" by ({by})" if by else ""
    return (f"sum{group} (rate({metric}_sum{{{APP}}}[5m])) / "
            f"clamp_min(sum{group} (rate({metric}_count{{{APP}}}[5m])), 1e-9)")


RED = [{"color": "green", "value": None}, {"color": "orange", "value": 1}, {"color": "red", "value": 5}]
PCT = [{"color": "green", "value": None}, {"color": "orange", "value": 75}, {"color": "red", "value": 90}]

# --- Trạng thái ------------------------------------------------------------------------------------------------------
row("Trạng thái")
panels += [
    stat("Backend", 0, 2, [target('max(up{job="petcare-api"})', instant=True)],
         description="1 = Prometheus đọc được /actuator/prometheus của BE (cổng 9091 trong mạng docker).",
         thresholds=[{"color": "red", "value": None}, {"color": "green", "value": 1}],
         mappings=[{"type": "value", "options": {"0": {"text": "DOWN"}, "1": {"text": "UP"}}}]),
    stat("Thời gian chạy", 2, 2, [target(f"max(process_uptime_seconds{{{APP}}})", instant=True)], unit="s",
         decimals=0, description="Từ lần BE khởi động gần nhất."),
    stat("Request / giây", 4, 3, [target(f"sum(rate(http_server_requests_seconds_count{{{HTTP}}}[5m]))")],
         unit="reqps", decimals=2),
    stat("Lỗi 5xx", 7, 2, [target(
        f'100 * (sum(rate(http_server_requests_seconds_count{{{HTTP}, status=~"5.."}}[5m])) or vector(0)) '
        f"/ clamp_min(sum(rate(http_server_requests_seconds_count{{{HTTP}}}[5m])), 1e-9)")],
         unit="percent", decimals=2, thresholds=RED),
    stat("Độ trễ p95", 9, 3, [target(
        f"histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{{{HTTP}}}[5m])))")],
         unit="s", decimals=3,
         thresholds=[{"color": "green", "value": None}, {"color": "orange", "value": 0.5},
                     {"color": "red", "value": 2}]),
    stat("CPU BE", 12, 2, [target(f"100 * max(process_cpu_usage{{{APP}}})")], unit="percent", decimals=0,
         thresholds=PCT, description="CPU của tiến trình JVM so với số CPU container được cấp."),
    stat("Heap JVM", 14, 2, [target(
        f'100 * sum(jvm_memory_used_bytes{{{APP}, area="heap"}}) / sum(jvm_memory_max_bytes{{{APP}, area="heap"}} > 0)')],
         unit="percent", decimals=0, thresholds=PCT),
    stat("Kết nối DB dùng / tối đa", 16, 3, [
        target(f"sum(hikaricp_connections_active{{{APP}}})", "đang dùng"),
        target(f"sum(hikaricp_connections_max{{{APP}}})", "tối đa")],
         decimals=0, description="Pool HikariCP của BE (kết nối tới Postgres)."),
    stat("Job lỗi (24 giờ)", 19, 2, [target(
        'sum(increase(petcare_job_runs_total{outcome="failed"}[24h])) or vector(0)', instant=True)],
         decimals=0, thresholds=RED, description="Lượt chạy job rơi vào nhánh <NAME>_FAILED ngoài cùng."),
    stat("Redis mất kết nối (24 giờ)", 21, 3, [target(
        f"sum(increase(petcare_ratelimit_unavailable_total{{{APP}}}[24h])) or vector(0)", instant=True)],
         decimals=0, thresholds=RED,
         description="Số lần rate limit mở circuit fail-open vì Redis lỗi (ADR-0100): trong 10 s đó login / "
                     "register không bị giới hạn."),
]
advance(4)

# --- HTTP ------------------------------------------------------------------------------------------------------------
row("HTTP")
panels += [
    series("Request / giây theo nhóm mã", 0, 8, [target(
        f'sum by (status) (label_replace(rate(http_server_requests_seconds_count{{{HTTP}}}[5m]), '
        f'"status", "${{1}}xx", "status", "(.).."))', "{{status}}")], unit="reqps", stack=True),
    series("p95 theo endpoint (top 10)", 8, 8, [target(
        f"topk(10, histogram_quantile(0.95, sum by (le, method, uri) "
        f"(rate(http_server_requests_seconds_bucket{{{HTTP}}}[5m]))))", "{{method}} {{uri}}")], unit="s"),
    series("Lỗi 4xx / 5xx theo endpoint", 16, 8, [target(
        f'sum by (method, uri, status) (rate(http_server_requests_seconds_count{{{HTTP}, status=~"[45].."}}[5m])) > 0',
        "{{status}} {{method}} {{uri}}")], unit="reqps",
           description="429 là rate limit; 409 / 400 là lỗi nghiệp vụ bình thường, 5xx mới đáng lo."),
]
advance(8)

# --- JVM -------------------------------------------------------------------------------------------------------------
row("JVM")
panels += [
    series("Heap", 0, 8, [
        target(f'sum(jvm_memory_used_bytes{{{APP}, area="heap"}})', "đang dùng"),
        target(f'sum(jvm_memory_committed_bytes{{{APP}, area="heap"}})', "đã cấp"),
        target(f'sum(jvm_memory_max_bytes{{{APP}, area="heap"}} > 0)', "tối đa")], unit="bytes",
           description="Tối đa = 60 % mem_limit của container backend (BACKEND_JAVA_OPTS)."),
    series("Non-heap theo vùng", 8, 8, [target(
        f'sum by (id) (jvm_memory_used_bytes{{{APP}, area="nonheap"}})', "{{id}}")], unit="bytes", stack=True),
    series("Thời gian dừng GC (giây / giây)", 16, 8, [target(
        f"sum by (gc) (rate(jvm_gc_pause_seconds_sum{{{APP}}}[5m]))", "{{gc}}")], unit="s",
           description="0,01 = JVM dừng 1 % thời gian để dọn bộ nhớ."),
]
advance(8)
panels += [
    series("Số lần GC / phút", 0, 8, [target(
        f"sum by (gc, action) (rate(jvm_gc_pause_seconds_count{{{APP}}}[5m])) * 60", "{{gc}} · {{action}}")],
           bars=True, h=7),
    series("Thread", 8, 8, [
        target(f"max(jvm_threads_live_threads{{{APP}}})", "đang sống"),
        target(f"sum by (state) (jvm_threads_states_threads{{{APP}}})", "{{state}}")], h=7),
    series("Bộ nhớ direct / mapped", 16, 8, [target(
        f"sum by (id) (jvm_buffer_memory_used_bytes{{{APP}}})", "{{id}}")], unit="bytes", h=7),
]
advance(7)

# --- CPU và tiến trình ------------------------------------------------------------------------------------------------
row("CPU và tiến trình")
panels += [
    series("CPU", 0, 8, [
        target(f"100 * max(process_cpu_usage{{{APP}}})", "tiến trình BE"),
        target(f"100 * max(system_cpu_usage{{{APP}}})", "toàn container")], unit="percent"),
    series("Load 1 phút / số CPU", 8, 8, [
        target(f"max(system_load_average_1m{{{APP}}})", "load 1 phút"),
        target(f"max(system_cpu_count{{{APP}}})", "số CPU")]),
    series("Log warn / error mỗi phút", 16, 8, [target(
        f'sum by (level) (rate(logback_events_total{{{APP}, level=~"warn|error"}}[5m])) * 60', "{{level}}")],
           bars=True, stack=True),
]
advance(8)
panels += [
    series("Thread executor đang chạy", 0, 12, [target(
        f"sum by (name) (executor_active_threads{{{APP}}})", "{{name}}")], h=7,
           description="taskScheduler: job @Scheduled (4 thread); mailKickExecutor: gửi OTP ngay sau commit (ADR-0154)."),
    series("File đang mở", 12, 12, [target(f"max(process_files_open_files{{{APP}}})", "file / socket")], h=7),
]
advance(7)

# --- Postgres (qua pool HikariCP) -------------------------------------------------------------------------------------
row("Postgres (qua pool HikariCP của BE)")
panels += [
    series("Kết nối trong pool", 0, 8, [
        target(f"sum(hikaricp_connections_active{{{APP}}})", "đang dùng"),
        target(f"sum(hikaricp_connections_idle{{{APP}}})", "rảnh"),
        target(f"sum(hikaricp_connections_pending{{{APP}}})", "đang chờ"),
        target(f"sum(hikaricp_connections_max{{{APP}}})", "tối đa")],
           description="'đang chờ' > 0 kéo dài là pool đầy: request phải đợi kết nối."),
    series("Thời gian lấy kết nối", 8, 8, [
        target(avg("hikaricp_connections_acquire_seconds"), "trung bình"),
        target(f"max(hikaricp_connections_acquire_seconds_max{{{APP}}})", "max")], unit="s"),
    series("Thời gian giữ kết nối", 16, 8, [
        target(avg("hikaricp_connections_usage_seconds"), "trung bình"),
        target(f"max(hikaricp_connections_usage_seconds_max{{{APP}}})", "max")], unit="s",
           description="Gần bằng thời gian một transaction; dài bất thường là có truy vấn chậm hoặc chờ khóa."),
]
advance(8)
panels += [
    series("Timeout lấy kết nối / giờ", 0, 8, [target(
        f"sum(increase(hikaricp_connections_timeout_total{{{APP}}}[1h]))", "timeout")], bars=True, h=8,
           description="Request không lấy được kết nối trong connectionTimeout: thường thành 500."),
    series("Repository chậm nhất (top 10, thời gian trung bình)", 8, 16, [target(
        f"topk(10, {avg('spring_data_repository_invocations_seconds', 'repository, method')})",
        "{{repository}}.{{method}}")], unit="s", h=8),
]
advance(8)

# --- Redis (qua Lettuce) ----------------------------------------------------------------------------------------------
row("Redis (qua Lettuce của BE) và rate limit")
panels += [
    series("Lệnh / giây theo lệnh", 0, 8, [target(
        f"sum by (command) (rate(lettuce_command_completion_seconds_count{{{APP}}}[5m]))", "{{command}}")],
           unit="ops", stack=True, description="EVALSHA / EVAL: script rate limit (ADR-0100); INFO: health check."),
    series("Độ trễ lệnh", 8, 8, [
        target(avg("lettuce_command_completion_seconds", "command"), "tb {{command}}"),
        target(f"max by (command) (lettuce_command_completion_seconds_max{{{APP}}})", "max {{command}}")],
           unit="s"),
    series("Request bị chặn 429 / phút", 16, 8, [target(
        f"sum by (group, window) (rate(petcare_ratelimit_rejected_total{{{APP}}}[5m])) * 60",
        "{{group}} · {{window}}")], description="RateLimitFilter (docs/adr/0100, 0110)."),
]
advance(8)

# --- Thông báo ST20 --------------------------------------------------------------------------------------------------
row("Thông báo ST20 (outbox)")
panels += [
    series("Đang chờ gửi theo lane", 0, 8, [target(f"notification_outbox_pending{{{APP}}}", "{{lane}}")],
           description="Số dòng PENDING đến hạn của mỗi lane sau lượt job gần nhất (docs/adr/0012, 0017, 0154)."),
    series("Dòng cũ nhất đã quá hạn", 8, 8, [target(
        f"notification_outbox_oldest_overdue_seconds{{{APP}}}", "{{lane}}")], unit="s",
           description="Tăng đều là worker không theo kịp hoặc SMTP lỗi."),
    series("Kết quả gửi / phút", 16, 8, [target(
        f"sum by (lane, result) (rate(notification_outbox_result_total{{{APP}}}[5m])) * 60", "{{lane}} {{result}}")],
           stack=True),
]
advance(8)
panels += [
    series("Thời gian chờ trong hàng (trung bình / max)", 0, 12, [
        target(f"sum by (lane) (rate(notification_outbox_queue_latency_seconds_sum{{{APP}}}[5m])) / "
               f"sum by (lane) (rate(notification_outbox_queue_latency_seconds_count{{{APP}}}[5m]))", "tb {{lane}}"),
        target(f"max by (lane) (notification_outbox_queue_latency_seconds_max{{{APP}}})", "max {{lane}}")],
           unit="s", h=7),
    series("Lô SMTP / phút", 12, 12, [target(
        f"sum by (lane) (rate(notification_outbox_smtp_batches_total{{{APP}}}[5m])) * 60", "{{lane}}")], h=7),
]
advance(7)

# --- Job -------------------------------------------------------------------------------------------------------------
row("Job định kỳ")
panels += [
    table("Lượt chạy theo job (24 giờ)", 0, 8,
          "sum by (job, outcome) (increase(petcare_job_runs_total[24h]))",
          {"job": "Job", "outcome": "Kết quả", "Value": "Số lượt"}, h=10),
    series("Bản ghi xử lý / giờ", 8, 8, [target(
        'sum by (job, result) (increase(petcare_job_items_total{result!~"skipped"}[1h])) > 0', "{{job}} {{result}}")],
           h=10, bars=True),
    series("Thời gian chạy dài nhất", 16, 8, [target(
        f"max by (code_function) (tasks_scheduled_execution_seconds_max{{{APP}}})", "{{code_function}}")],
           unit="s", h=10, description="Từ tasks.scheduled.execution (Spring tự đo); job phải xong trong 60 s."),
]
advance(10)

dashboard = {
    "id": None,
    "uid": "petcare-overview",
    "title": "Pet Care · Hệ thống BE",
    "description": "Dashboard duy nhất của Pet Care (docs/adr/0160): chỉ số liệu hệ thống của BE. "
                   "Sinh từ monitoring/grafana/tools/build_overview.py; sửa script rồi sinh lại.",
    "tags": ["petcare"],
    "timezone": "Asia/Ho_Chi_Minh",
    "editable": False,
    "graphTooltip": 1,
    "refresh": "30s",
    "schemaVersion": 39,
    "version": 2,
    "time": {"from": "now-6h", "to": "now"},
    "timepicker": {},
    "templating": {"list": []},
    "annotations": {"list": []},
    "links": [],
    "panels": panels,
}
DST.write_text(json.dumps(dashboard, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
print("wrote", DST, len(panels), "panels")
