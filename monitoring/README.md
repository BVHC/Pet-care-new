# Giám sát Pet Care: Prometheus + Grafana

Quyết định và lý do: [`docs/adr/0155-prometheus-grafana-monitoring.md`](../docs/adr/0155-prometheus-grafana-monitoring.md) và
[`docs/adr/0160-monitoring-backend-only-single-dashboard.md`](../docs/adr/0160-monitoring-backend-only-single-dashboard.md)
(29/11/2026: bỏ exporter Postgres / Redis, chỉ đọc số liệu của BE, một dashboard).

## Bật cho demo

```bash
cp .env.example .env          # một lần; đã có .env thì chép thêm khối "Giám sát" từ .env.example
docker compose up -d --build
```

Giám sát luôn chạy cùng stack, không cần `--profile`. Chỉ có 2 service: `prometheus` (trần 192m) và `grafana` (160m).
Máy thiếu RAM, ví dụ lúc chạy `*IT`, thì tắt riêng `docker compose stop prometheus grafana`, bật lại bằng `docker compose up -d`.
Các service chạy lâu của cả stack có tổng trần khoảng 2,8 GB.

| Gì | Ở đâu | Ghi chú |
|---|---|---|
| Grafana | http://localhost:3001 | `admin` / `GRAFANA_ADMIN_PASSWORD` (mặc định `petcare-grafana`). Trang chủ là **Pet Care · Hệ thống BE** |
| Prometheus | http://localhost:9090 | Chỉ máy này. `Status → Targets`: 2 target `petcare-api` và `prometheus` phải `UP` |
| Số liệu BE | `backend:9091/actuator/prometheus` | Chỉ trong mạng docker; từ host gọi không được (cố ý) |

## Dashboard "Pet Care · Hệ thống BE"

Dashboard duy nhất, sinh từ `tools/build_overview.py`. Chỉ dùng số liệu BE tự xuất (không exporter):

| Nhóm | Xem gì |
|---|---|
| Trạng thái | BE up, thời gian chạy, request / giây, % 5xx, p95, CPU BE, heap, kết nối DB dùng / tối đa, job lỗi 24 giờ, Redis mất kết nối 24 giờ |
| HTTP | request theo nhóm mã, p95 theo endpoint, lỗi 4xx / 5xx theo endpoint |
| JVM | heap (dùng / đã cấp / tối đa), non-heap theo vùng, thời gian dừng GC, số lần GC, thread, bộ nhớ direct |
| CPU và tiến trình | CPU tiến trình và container, load 1 phút, log warn / error, thread executor, file đang mở |
| Postgres (qua pool HikariCP) | kết nối active / idle / chờ / tối đa, thời gian lấy và giữ kết nối, timeout, repository chậm nhất |
| Redis (qua Lettuce) và rate limit | lệnh / giây và độ trễ theo lệnh, request bị chặn 429 |
| Thông báo ST20 | thư chờ gửi theo lane, dòng quá hạn lâu nhất, kết quả gửi, thời gian chờ, lô SMTP |
| Job định kỳ | lượt chạy theo job, bản ghi xử lý, thời gian chạy dài nhất |

**Postgres / Redis chỉ thấy từ phía BE:** pool đầy, lấy kết nối chậm, truy vấn repository chậm, lệnh Redis chậm, circuit
fail-open. **Không** thấy dung lượng DB, transaction, cache hit, lock; bộ nhớ, số key hay client của Redis. Cần các số đó
thì thêm lại exporter (ADR-0155 mục 8–9); BE không phải sửa.

Panel trống ("No data") ở nhóm lỗi, 429, ST20, job là bình thường khi trong khoảng đang xem không có sự kiện đó.

## Tên số liệu

| Số liệu | Ý nghĩa |
|---|---|
| `http_server_requests_seconds_*` | mọi request API (có histogram để tính p95) |
| `jvm_*`, `process_*`, `system_*`, `logback_events_total`, `executor_*` | JVM, CPU, log, thread pool (Spring Boot tự xuất) |
| `hikaricp_connections*`, `spring_data_repository_invocations_seconds_*` | pool kết nối Postgres và thời gian gọi repository |
| `lettuce_command_completion_seconds_*{command}` | thời gian từng lệnh Redis |
| `petcare_cache_bypass_total{region, reason}`, `petcare_cache_bumps_total{outcome}`, `petcare_cache_redis_seconds_*{op, outcome}` | chẩn đoán cache: lý do bỏ qua cache (`breaker`, `bump-failed`, `timeout` = MGET quá timeout mà breaker không mở, `error`), kết quả tăng phiên bản (`ok`, `breaker-open`, `error`, `replayed` = bump lỡ được gửi lại, ADR-0179), thời gian luồng gọi chờ Redis (ADR-0173 phần bổ sung) |
| `petcare_job_runs_total{job, outcome}` | mỗi lượt chạy job: `ok`, `failed`, `budget_stopped` |
| `petcare_job_items_total{job, result}` | số bản ghi theo kết quả (marked, skipped, failed…) |
| `tasks_scheduled_execution_seconds_*` | thời gian chạy từng job (Spring tự đo) |
| `notification_outbox_*` | ST20: tồn đọng, độ trễ, kết quả gửi |
| `petcare_ratelimit_rejected_total{group, window}` | request bị 429 |
| `petcare_ratelimit_unavailable_total` | Redis lỗi, rate limit tạm tắt (fail-open) |

Meter nghiệp vụ (`petcare_appointment_booked_total`, `petcare_visit_*`, `petcare_order_paid*`) và AI (`ai_chat_result_total`,
`ai_article_sync_total`) vẫn được BE ghi nhưng **không vẽ** trên dashboard (ADR-0160). Xem trực tiếp ở Prometheus (tab Graph)
khi cần. Số nghiệp vụ chỉ tăng sau khi transaction commit; số liệu chính thức vẫn là báo cáo BC.

## Thêm số liệu mới

- Job mới: gọi `JobMetrics.record(...)` ở nhánh thành công và nhánh lỗi (có `@Autowired setJobMetrics`). `JobMetricsCoverageTest` đỏ nếu quên.
- Sự kiện nghiệp vụ mới: thêm hằng vào `platform/metrics/BusinessMetrics` rồi gọi `increment` / `add` trong `@Transactional` của use case. Tag chỉ dùng giá trị ít (id chi nhánh, enum), không dùng id khách / thú / người dùng.
- Sửa panel: sửa `tools/build_overview.py` rồi chạy
  `python monitoring/grafana/tools/build_overview.py monitoring/grafana/dashboards/petcare-overview.json`.
  Sửa trên giao diện Grafana không được lưu (provisioning chỉ đọc).

## Sự cố thường gặp

| Hiện tượng | Xử lý |
|---|---|
| Target `petcare-api` DOWN | BE chưa lên, hoặc BE không chạy profile `docker` (cổng 9091 chỉ mở ở profile này) |
| Grafana còn dashboard cũ (JVM, Spring Boot, PostgreSQL, Redis) sau khi cập nhật | Grafana không tự xóa dashboard provisioning khi file mất. Xóa bằng `DELETE http://localhost:3001/api/dashboards/uid/<uid>` (tài khoản admin; uid `petcare-jvm`, `petcare-spring-boot`, `petcare-postgres`, `petcare-redis`) hoặc xóa volume `grafana_data` |
| `docker compose up` còn container `petcare-postgres-exporter`, `petcare-redis-exporter`, `petcare-monitoring-db-init` | Chạy `docker compose up -d --remove-orphans` |
| Muốn dọn role cũ của exporter | `docker exec petcare-postgres psql -U postgres -c "DROP ROLE IF EXISTS petcare_monitor;"` |
| Máy hết RAM | Tắt riêng giám sát: `docker compose stop prometheus grafana` |

## Lên máy thật

Cấu hình trong thư mục này dùng lại được; chỉ đổi phần vận hành:

1. **Bí mật:** đặt `GRAFANA_ADMIN_PASSWORD` mạnh trong `.env` (không commit).
2. **Truy cập Grafana:** để `GRAFANA_BIND=127.0.0.1` và đặt reverse proxy có TLS (nginx / Caddy) phía trước, hoặc bật đăng nhập SSO của Grafana. Không publish Prometheus (không có đăng nhập).
3. **Cổng 9091 của BE:** giữ không publish. Prometheus chạy ở host khác thì mở 9091 chỉ cho IP của Prometheus (firewall), vì `/actuator/prometheus` không cần token.
4. **Lưu trữ:** tăng `PROMETHEUS_RETENTION` (vd `30d`) và đĩa cho volume `prometheus_data`; cần lưu lâu hơn hoặc nhiều máy thì thêm `remote_write` trong `prometheus/prometheus.yml` tới Grafana Cloud / Mimir / VictoriaMetrics. Đổi `external_labels.environment`.
5. **Tách khỏi app:** có thể chạy 2 service giám sát bằng một compose project riêng trên máy khác; chỉ cần đổi `targets` trong `prometheus/prometheus.yml` sang địa chỉ thật.
6. **Số liệu phía server Postgres / Redis:** thêm lại `postgres-exporter` (role chỉ-đọc có `pg_monitor`) và `redis-exporter` như ADR-0155 mục 8–9, kèm 2 job scrape.
7. **Cảnh báo (chưa làm, nợ D088):** thêm file trong `grafana/provisioning/alerting/` (Grafana alerting) hoặc Alertmanager + `rule_files`; BE không phải sửa. Gợi ý luật đầu tiên: BE DOWN 2 phút, 5xx > 5 % trong 5 phút, `notification_outbox_oldest_overdue_seconds` > 300, `petcare_job_runs_total{outcome="failed"}` tăng, `hikaricp_connections_pending` > 0 trong 5 phút.
8. **Phiên bản ảnh:** đã ghim tag (`*_IMAGE_TAG` trong compose). Nâng Grafana thì mở lại dashboard xem panel còn hiển thị đúng.
