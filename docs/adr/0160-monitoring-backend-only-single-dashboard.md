# ADR-0160: Giám sát chỉ đọc số liệu của BE (bỏ exporter Postgres / Redis), một dashboard "Hệ thống BE"

- **Trạng thái:** Proposed
- **Ngày:** 2026-11-29
- **Thay một phần:** ADR-0155 mục 8 (5 service giám sát), 9 (role DB riêng), 10 (dashboard). Các mục 1–7 và 11 giữ nguyên.
- **Liên quan:** ADR-0100 (rate limit Redis fail-open), ADR-0154 (mail kick executor); nợ D088.

## Bối cảnh

ADR-0155 dựng 5 service giám sát:
- `prometheus` và `grafana`;
- `postgres-exporter`, `redis-exporter` để đọc số liệu phía server của Postgres và Redis;
- `monitoring-db-init`, tạo role `petcare_monitor` cho exporter.

ADR-0155 cũng dựng 5 dashboard: "Tổng quan" tự vẽ và 4 dashboard cộng đồng tiếng Anh (grafana.com 4701, 19004, 9628, 763).

Người dùng chốt ngày 29/11/2026:
- bỏ 3 container exporter / init;
- không viết code đọc số liệu mới trong BE: Postgres / Redis chỉ hiện những gì BE đã xuất sẵn, không có thì thôi;
- chỉ theo dõi hệ thống BE, bỏ panel nghiệp vụ;
- gộp tất cả thành một dashboard.

## Quyết định

1. **Bỏ** `postgres-exporter`, `redis-exporter`, `monitoring-db-init`, `monitoring/postgres/monitor-role.sql`, biến `MONITOR_DB_PASSWORD` và 2 job scrape `postgres` / `redis`. Prometheus còn 2 target: `petcare-api` (`backend:9091`) và chính nó.
2. **Postgres và Redis chỉ nhìn từ phía BE**, bằng meter Spring Boot / Micrometer đã có sẵn, không thêm code:
   - Postgres: pool HikariCP (`hikaricp_connections{,_active,_idle,_pending,_max}`, thời gian lấy / giữ kết nối, `hikaricp_connections_timeout_total`) và `spring_data_repository_invocations_seconds_*`.
   - Redis: `lettuce_command_completion_seconds_*` theo lệnh, `petcare_ratelimit_unavailable_total`, `petcare_ratelimit_rejected_total`.
3. **Không dùng `PostgreSQLDatabaseMetrics` của Micrometer.** Bản 1.15.12 (bản BE đang chạy) vẫn truy vấn `pg_stat_bgwriter.checkpoints_timed`, `buffers_checkpoint`, `buffers_backend`. PG 17.11 đã bỏ các cột này (`pg_stat_bgwriter` chỉ còn `buffers_clean, maxwritten_clean, buffers_alloc, stats_reset`), nên meter sẽ lỗi ở mỗi lần đọc số liệu. Muốn số liệu phía server thì quay lại exporter (mục Hệ quả), không viết binder.
4. **Một dashboard** "Pet Care · Hệ thống BE":
   - giữ `uid: petcare-overview` và file `petcare-overview.json` (trang chủ Grafana);
   - sinh từ `monitoring/grafana/tools/build_overview.py`;
   - 8 nhóm: Trạng thái, HTTP, JVM, CPU và tiến trình, Postgres (qua pool HikariCP), Redis (qua Lettuce) và rate limit, Thông báo ST20, Job định kỳ.

   Bỏ 4 dashboard cộng đồng và `tools/prepare_dashboards.py`. `tomcat_threads_*` không có series (Tomcat MBean registry tắt) nên không vẽ.
5. **Panel nghiệp vụ và AI bỏ khỏi dashboard, meter giữ trong BE.** `BusinessMetrics` (`petcare.appointment.booked`, `petcare.visit.*`, `petcare.order.paid*`), `ai_chat_result_total` và `ai_article_sync_total` vẫn được ghi và đọc được bằng Prometheus. Không phải sửa service, test hay ADR-0155 mục 7.

## Hệ quả

- Không còn thấy số liệu phía server:
  - Postgres: dung lượng DB, transaction / giây, cache hit, lock, deadlock, kết nối theo trạng thái của mọi client;
  - Redis: bộ nhớ, số key, client, hit / miss, evict.

  Chỉ thấy những gì BE trải qua: pool đầy, lấy kết nối chậm, lệnh Redis chậm hay lỗi (circuit fail-open).
- Trần RAM giảm 96 MB, cộng 64 MB lúc khởi động. Các service chạy lâu còn 2 896 MB (2 832 MB khi dừng ngrok).
- Grafana không tự xóa dashboard provisioning cũ khi file mất: DB của Grafana (volume `grafana_data`) cũ vẫn giữ 4 dashboard đó cho tới khi xóa bằng `DELETE /api/dashboards/uid/<uid>` (đã làm trên máy dev 29/11) hoặc xóa volume.
- Role `petcare_monitor` đã tạo trên DB cũ không bị xóa tự động; dọn bằng `DROP ROLE petcare_monitor;` (monitoring/README.md).
- Cần lại số liệu phía server (lên máy thật): thêm lại exporter như ADR-0155 mục 8–9; BE không phải sửa.
- D088: mục 2 (dashboard cộng đồng phụ thuộc phiên bản) đã trả; mục 3 đổi nghĩa (panel nghiệp vụ không còn). Mục 1 (cảnh báo) vẫn mở.

## Kiểm chứng (29/11/2026, máy dev)

- `docker compose config --quiet` đạt.
- `docker compose up -d --remove-orphans` gỡ 3 container. Prometheus `/api/v1/targets`: `petcare-api` và `prometheus` đều `up`.
- Chạy từng biểu thức PromQL của dashboard qua `/api/v1/query` (script đọc JSON): 53 biểu thức, 0 lỗi. Các biểu thức rỗng chỉ là số liệu theo sự kiện (5xx / 4xx, 429, thư gửi đi, job có bản ghi) khi trong khoảng đo không có sự kiện nào.
- Grafana `/api/search`: chỉ còn `petcare-overview` ("Pet Care · Hệ thống BE", 48 panel).
- Không đổi code Java, nên không chạy lại test BE.
