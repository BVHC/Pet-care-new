# Performance test k6 — 100 / 200 / 500 user đồng thời

Phương pháp và lý do của từng lựa chọn: [ADR-0172](../../../docs/adr/0172-performance-test-k6.md). File này chỉ hướng dẫn chạy.

## Chuẩn bị (một lần)

1. Docker Desktop đang chạy; có `.env` ở gốc repo (`copy .env.example .env`).
2. Cài k6 trên Windows: `choco install k6` (PowerShell quản trị) hoặc `winget install k6 --source winget`. Kiểm: `k6 version`.
3. (Nên làm trước một lô đo) Cố định tài nguyên VM Docker bằng `%USERPROFILE%\.wslconfig`, rồi `wsl --shutdown` và mở lại
   Docker Desktop. Ví dụ:

   ```ini
   [wsl2]
   memory=10GB
   processors=6
   ```

4. Máy ít RAM: dừng stack dev trong lúc đo (`docker compose stop`), vì stack perf cần thêm khoảng 3 GB.
5. Trong lúc đo: cắm sạc, chế độ nguồn "Best performance", đóng IDE / trình duyệt nặng, không dùng máy. `env.txt` ghi
   nguồn điện; lần chạy bằng pin không dùng cho báo cáo.

## Lịch đo cho báo cáo (ADR-0172 D21–D23)

Khung giờ **08:00–22:30** giờ VN (tránh 23:00–24:00: S3 hết khung giờ; 03:00–04:30 job dọn; 07:00 ST08). Mỗi lần
≈ 15 phút + nghỉ 60 s. Mỗi lô bắt đầu bằng `-Reset`; thứ tự mặc định xen kẽ 100 → 200 → 500 → 100 → …

| Buổi | Lệnh | Số lần | Thời gian |
|---|---|---|---|
| 0 | Pilot (không vào báo cáo): `run.ps1 -Config C1 -Reset -Vus 100 -Repeat 1 -Hold 3m` | 1 | ~10 phút |
| 1 | `run.ps1 -Config C1 -Reset` | 9 | ~2 h 30 |
| 2 | `run.ps1 -Config C2 -Reset` | 9 | ~2 h 30 |
| 3 | `run.ps1 -Config C3 -Vus 500 -Reset`; `run.ps1 -Config C2 -Vus 200 -Repeat 1 -Hold 30m` (soak); `run.ps1 -Config C2 -Script stress`; `run.ps1 -Script contention -Vus 50 -Repeat 1`; `run.ps1 -Script ratelimit` | 3 + 1 + 1 + 1 + 1 | ~2 h |

Pilot đạt khi thư mục kết quả có đủ `summary.json`, `server.json`, `report.html`, `env.txt`, Grafana thấy lần chạy và
`flow_failed = 0`.

**Lần chạy không hợp lệ** (chạy lại, ghi vào `--exclude` của `summarize.py`): CPU máy chạy k6 trung bình > 90 %
(`window.json`, run.ps1 cảnh báo); chạy bằng pin; `flow_failed` > 1 % do dữ liệu / giờ (ví dụ `BR-LH-04` sau 23:00) chứ
không do BE; bị gián đoạn. Lần chạy **trượt threshold vẫn hợp lệ** — đó là kết quả (ví dụ 500 VU ở C1).

Sau mỗi buổi:

```powershell
python BE\scripts\perf\summarize.py "20261206-*_C1_mix_*"                     # bảng trung vị (min–max) của lô
python BE\scripts\perf\summarize.py "20261206-*_C1_mix_*" --exclude <thư mục>  # bỏ lần chạy không hợp lệ
python BE\scripts\perf\collect_metrics.py BE\scripts\perf\results\<thư mục>    # lấy lại server.json nếu thiếu
```

## Chạy

Mọi lệnh chạy từ gốc repo, trong PowerShell.

```powershell
# Thử script: dựng stack + seed, chạy luồng khám S3 một lượt với 1 VU
.\BE\scripts\perf\run.ps1 -Script single -S s3 -Vus 1 -Iterations 1 -Repeat 1 -Reset

# Lô chính C1: volume mới, seed, 100 / 200 / 500 VU × 3 lần (mỗi lần ~14 phút + nghỉ 60 s)
.\BE\scripts\perf\run.ps1 -Config C1 -Reset

# Lô C2 (Hikari 30), C3 (Hikari 30 + BE 4 CPU / 2 GB, chỉ cần ở 500 VU)
.\BE\scripts\perf\run.ps1 -Config C2 -Reset
.\BE\scripts\perf\run.ps1 -Config C3 -Vus 500 -Reset

# Đếm câu SQL mỗi lần chạy (ADR-0177): -PgStat bật pg_stat_statements (cần -Reset để Postgres nạp thư viện), xuất pgss.tsv vào thư mục kết quả
.\BE\scripts\perf\run.ps1 -Config C2 -Vus 500 -Repeat 3 -Reset -PgStat

# Soak 30 phút ở 200 VU (C2)
.\BE\scripts\perf\run.ps1 -Config C2 -Vus 200 -Repeat 1 -Hold 30m

# Đo riêng từng nhóm, tắt job nền
.\BE\scripts\perf\run.ps1 -Script single -S s2 -Vus 100 -Repeat 1 -JobsOff

# S5 tranh chấp: mọi VU dồn vào chi nhánh 1 và một mặt hàng
.\BE\scripts\perf\run.ps1 -Script contention -Vus 50 -Repeat 1

# S6 rate limit (BE được tạo lại với rate limit bật); chờ > 60 s sau lần login cuối
.\BE\scripts\perf\run.ps1 -Script ratelimit
```

Tham số khác của `run.ps1`: `-Order interleaved|grouped`, `-Warmup 1m -Ramp 2m -Hold 10m -Down 1m`, `-CoolDownSeconds 60`, `-NoBuild` (dùng lại
image `pet-care-new-backend:perf`), `-K6Docker` (k6 chạy trong Docker: chỉ để thử, cùng VM với BE nên không dùng cho số
liệu báo cáo). Không chạy 23:00–24:00 giờ VN: S3 không còn khung giờ nào trong ngày.

Gọi k6 trực tiếp (stack đã chạy, đã seed):

```powershell
k6 run -e VUS=100 BE\scripts\perf\k6\mix.js
k6 run -e S=s3 --vus 1 --iterations 1 -e DEBUG=1 BE\scripts\perf\k6\single.js
```

## Cổng của stack `petcare-perf`

| Dịch vụ | Địa chỉ |
|---|---|
| BE | http://localhost:8083 |
| Grafana | http://localhost:3002 (admin / `petcare-grafana` hoặc `GRAFANA_ADMIN_PASSWORD` của `.env`), dashboard **Pet Care · Đo tải k6** |
| Prometheus | http://localhost:9092 (nhận remote-write của k6) |
| Postgres, Redis, Mailpit | không publish; `docker exec -it petcare-perf-postgres psql -U postgres -d petcare` |

Dọn hẳn: `docker compose -p petcare-perf -f docker-compose.yml -f BE/scripts/perf/docker-compose.perf.yml down -v`.

## Kết quả

Mỗi lần chạy có một thư mục `BE/scripts/perf/results/<lô>_<cấu hình>_<kịch bản>_<VU>vu_r<n>/` (gitignore):

| File | Nội dung |
|---|---|
| `summary.json` | Số tổng kết của k6 (p95 / p99 theo `kind`, `unexpected_errors`, `flow_completed`…) |
| `report.html` | Báo cáo HTML của k6 (biểu đồ theo thời gian), mở bằng trình duyệt |
| `k6.log` | Toàn bộ output, gồm bảng threshold đạt / trượt |
| `env.txt` | Thời điểm, commit, cấu hình, máy, VM Docker, `.wslconfig`, nguồn điện, thứ tự chạy |
| `window.json`, `host-cpu.txt` | Thời điểm bắt đầu / kết thúc; CPU Windows (máy chạy k6) mỗi 5 s |
| `server.json` | Số phía BE trong pha main (`collect_metrics.py`): RPS, p95 / p99, top 10 endpoint chậm, Hikari active / pending / thời gian chờ, CPU BE, heap, GC, job đã chạy |

Trong Grafana, chọn biến **Lần chạy** = tên thư mục để xem đúng lần đó.

## Kịch bản

| Kịch bản | User ảo | Nội dung | Tag |
|---|---|---|---|
| S1 (45 %) | khách `kh0001`–`kh0400` | trang công khai (sản phẩm, dịch vụ, chi nhánh, bài viết), `/api/me`, `/api/me/pets`, số thông báo chưa đọc, lịch hẹn của tôi, khung trống | `read` |
| S2 (35 %) | lễ tân / bác sĩ / quản lý theo chi nhánh | lịch hẹn và hàng đợi hôm nay, `/api/me/queue`, tra cứu khách theo SĐT / tên / tên thú, đơn chờ thu, tồn kho, sản phẩm, hồ sơ sức khỏe | `read` |
| S3 (20 %) | khách `kh0401`–`kh0600` + lễ tân + bác sĩ của chi nhánh | thêm thú → đặt lịch khung kế tiếp (hoặc khách vãng lai) → check-in → phân công → gọi → tiêm (40 %) hoặc khám + kê đơn → hoàn tất → thêm hàng → xem trước → thu tiền | `write` |
| S5 | như S3, dồn vào một chi nhánh, một mặt hàng | đo khóa `branches`, khóa lô, `document_counters` | — (không có tiêu chí) |
| S6 | 50 lượt login từ một IP | rate limit: đúng 30 lượt 200, 20 lượt 429 | `auth` |
| Stress | hỗn hợp như mix, bậc 100 → 200 → 400 → 600 → 800 VU, mỗi bậc 3 phút | dừng khi p95 > 5 s hoặc lỗi > 5 % (k6 exit 99 = đúng thiết kế); điểm gãy = số VU lúc dừng | `read` / `write` |

Tag `phase` (main / warmup / contention) gắn vào từng request trong `lib/common.js`, không qua `options.tags`: cờ
`--tag testid=…` của run.ps1 thay thế hẳn `options.tags` của k6.

Login và refresh gắn tag `auth`; mở ca thu ngân gắn `setup`; cả hai không tính vào tiêu chí p95. Tiêu chí (ADR-0172 D20):
p95 đọc < 500 ms, p95 ghi < 1 000 ms, p99 < 2 000 ms, 5xx < 0,1 %, status ngoài dự kiến < 1 %; đổi bằng `-e P95_READ=…`.

## Dữ liệu (`seed_perf.py`)

5 chi nhánh mở 24/7 (`Chi nhánh Perf 1…5`); mỗi chi nhánh `quanly<b>`, `letan<b>-1…4`, `bacsi<b>-1…6`,
`chamsoc<b>-1…2` `@perf.local`; `admin@perf.local`; khách `kh0001…kh0600@perf.local`; mật khẩu đều là `Petcare123`.
5 000 khách tại quầy, 150 sản phẩm (lô 1 000 000 / chi nhánh), quota 1 000 / khung, 20 000 lượt khám cũ đã thanh toán.
`appointment.min_lead_hours` đặt 0. Seed ghi `k6/data/ids.json` (gitignore), các script k6 đọc file này.

```powershell
python BE\scripts\perf\seed_perf.py --check                     # đếm dòng, ghi lại ids.json
python BE\scripts\perf\seed_perf.py --history 2000 --walkins 500  # bản nhỏ (chỉ trên volume trắng)
```

## Lỗi hay gặp

| Hiện tượng | Nguyên nhân / cách xử lý |
|---|---|
| `flow_failed` > 0, log `book: 400 … BR-LH-04` | Giờ máy k6 lệch giờ máy chủ, hoặc đã quá 23:00 giờ VN |
| `payment: 400 … BR-TG-01` lặp lại | Ca thu ngân bị ST13 tự chốt; script tự mở lại một lần. Nếu vẫn lỗi, xem `docker logs petcare-perf-api` |
| Mọi request 401 | Đồng hồ máy chạy k6 lệch xa máy chủ (refresh tính theo `accessTokenExpiresAt`) |
| `seed_perf.py`: "DB đã có … tài khoản" | Seed chỉ chạy trên volume trắng: thêm `-Reset` |
| `open ../data/ids.json` lỗi | Chưa seed: chạy `seed_perf.py --check` (stack phải đang chạy) |
