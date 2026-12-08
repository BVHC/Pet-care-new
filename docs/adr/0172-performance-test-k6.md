# ADR-0172: Performance test API bằng k6 (100 / 200 / 500 user đồng thời)

- **Trạng thái:** Proposed (BE-1, 5/12/2026)
- **Liên quan:** ADR-0091 (access token 10 phút, refresh dùng một lần), ADR-0100 (rate limit theo IP), ADR-0155 / ADR-0160 (Prometheus + Grafana, số liệu Hikari), ADR-0107 (`DocumentCodeGenerator`), `docs/architecture/concurrency-locking.md` (khóa đặt lịch, kho); `BE/scripts/smoke/t41_main_flow.py` (mẫu seed SQL).
- **Triển khai:** chỉ thêm script trong `BE/scripts/perf/` (README ở đó), không đổi code BE, không migration. Số ban đầu định lấy là 0166 nhưng `origin/dev` đã dùng 0165–0171 (ADR AI của FE-1), nên lấy 0172.

## Bối cảnh

Báo cáo cần số đo hiệu năng API ở 100, 200 và 500 user đồng thời. Spec không có yêu cầu hiệu năng cho API; chỉ có yêu cầu p95 ≤ 5 s cho chatbot (`docs/07` §13). Repo chưa có script tải và chưa có công cụ sinh dữ liệu hàng loạt (`FE/scripts/seed-dev` bị gitignore, `BE/scripts/seed/*.sql` từ chối DB không rỗng, dump demo dừng ở V62). Các ràng buộc nghiệp vụ làm user ảo va nhau nếu dùng chung dữ liệu: quota khung mặc định là 1 (`BranchQueryApi`), mỗi thú chỉ được một lịch MEDICAL mỗi ngày (BR-LH-05), mỗi lễ tân chỉ có một ca thu ngân mở, và khách phải đặt trước 24 giờ (BR-LH-04).

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Stack riêng `petcare-perf` (`docker-compose.perf.yml` chồng lên `docker-compose.yml`): image BE `pet-care-new-backend:perf` build từ cây hiện tại, BE cổng 8083, Prometheus 9092 và Grafana 3002 nằm trong cùng project | Không đụng volume và image của stack dev hay smoke; Prometheus phải ở cùng network để scrape `backend:9091` |
| D2 | Cron giữ mặc định cho tải hỗn hợp; `run.ps1 -JobsOff` đặt các `*_CRON` = `-` khi đo từng nhóm endpoint | Hỗn hợp phản ánh hệ thống chạy thật; đỉnh độ trễ đối chiếu với `petcare_job_runs_total` |
| D3 | Máy đo được ghi vào `env.txt` mỗi lần chạy. Nên đặt `.wslconfig` cố định trước một lô; người dùng tự làm vì phải khởi động lại WSL | Kết quả chỉ so được khi tài nguyên VM không đổi |
| D4 | Ba cấu hình: C1 = Hikari 10, BE 2 CPU / 1280 MB (mặc định triển khai); C2 = Hikari 30, cùng CPU / RAM; C3 = Hikari 30, BE 4 CPU / 2 GB. Hikari đổi bằng `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE`, không sửa `application-docker.yml` | So C1 với C2 cho biết pool có phải nút cổ chai, so C2 với C3 cho biết CPU |
| D5 | Rate limit tắt khi đo tải; S6 bật riêng để kiểm 50 login / 60 s từ một IP → đúng 30 lượt 200, 20 lượt 429 kèm `Retry-After` | Mọi user ảo chạy từ một IP nên login bị 429 ngay nếu để bật |
| D6 | k6 chạy trên Windows, ngoài VM Docker, đẩy số liệu vào Prometheus bằng `--out experimental-prometheus-rw`. `-K6Docker` chỉ để thử script | Bên tạo tải không tranh trần CPU với BE; vẫn chung CPU vật lý, ghi rõ trong báo cáo |
| D7 | Dashboard `petcare-perf` (sinh từ `grafana/build_perf_dashboard.py`) và báo cáo HTML của k6 (`K6_WEB_DASHBOARD_EXPORT`) cho mỗi lần chạy | Số máy khách và máy chủ trên cùng trục thời gian; HTML để đưa vào báo cáo |
| D8 | Kết quả vào `BE/scripts/perf/results/<lô>_<Cx>_<kịch bản>_<VU>vu_r<n>/` (gitignore): `summary.json`, `report.html`, `k6.log`, `env.txt` | Mỗi lần chạy truy ngược được commit, cấu hình và máy |
| D11 | Seed bằng SQL theo lô (`seed_perf.py`), dùng lại hash BCrypt cố định của `Petcare123` như smoke; chỉ chạy trên DB vừa qua Flyway | Không phải đi qua API đăng ký / OTP; 20 000 lượt lịch sử chèn trong vài giây |
| D12 | 5 chi nhánh mở 24/7; mỗi chi nhánh 1 quản lý, 4 lễ tân, 6 bác sĩ, 2 chăm sóc; 600 khách có tài khoản (3 thú mỗi khách); 5 000 khách tại quầy (2 thú); 150 sản phẩm, mỗi mặt hàng 2 lô × 1 000 000 ở mỗi chi nhánh; quota mặc định 1 000 / khung; 20 000 lượt khám cũ đã thanh toán trong 180 ngày (mã tiền tố `PFA` / `PFV` / `PFO` / `PFP`, không trùng mã do BE sinh) | Bảng không rỗng nên kế hoạch truy vấn giống thật; không hết quota hay hết hàng giữa lần đo |
| D13 | Mỗi user ảo dùng dữ liệu riêng. Khách 1–400 cho S1 (đọc), 401–600 cho S3 (ghi). Mỗi lượt S3 thêm một thú mới qua `POST /api/me/pets` | BR-LH-05 (một lịch MEDICAL / thú / ngày) và thú của S3 không làm lệch `GET /api/me/pets` của S1 |
| D14 | Seed đặt `appointment.min_lead_hours = 0` qua API như smoke. S3 đặt khung 30 phút kế tiếp nếu còn ≤ 29 phút tới giờ khám (trong cửa sổ check-in BR-TN-02), nếu không thì đi đường khách vãng lai | Đặt lịch và check-in diễn ra trong cùng một lần chạy |
| D15 | `run.ps1 -Reset` dựng lại volume và seed trước mỗi lô so sánh; trong một lô không reset | Dữ liệu tăng dần trong lô là thực tế; giữa các lô thì cần cùng điểm xuất phát |
| D16 | Mỗi user ảo tự đăng nhập ở lượt đầu, giữ phiên riêng, tự refresh khi access token còn dưới 2 phút; login gắn `kind=auth` và không tính vào tiêu chí. **Khác bản kế hoạch** (login trong `setup()`): refresh token dùng một lần, nếu hai VU chia một phiên thì lần refresh thứ hai làm BE thu hồi cả phiên | ADR-0091 |
| D17 | Kịch bản: S1 khách đọc (trang công khai, `/api/me*`, lịch hẹn, khung trống); S2 nhân viên đọc (lịch hẹn, hàng đợi, tra cứu khách, đơn chờ thu, tồn kho, hồ sơ sức khỏe); S3 luồng khám ghi (thêm thú → đặt lịch → check-in → phân công → gọi → tiêm hoặc khám + kê đơn → hoàn tất → thêm hàng → xem trước → thu tiền); S5 tranh chấp (S3 dồn vào một chi nhánh, một mặt hàng, không có tiêu chí đạt); S6 rate limit. Chatbot không nằm trong tải (`AI_PROVIDER=off`) | Phủ luồng chính và các khóa đã biết, không gọi Gemini |
| D18 | Tỉ lệ 45 % S1 / 35 % S2 / 20 % S3, think time 1–3 s ngẫu nhiên giữa các thao tác | Tỉ lệ đọc / ghi của một phòng khám; không có think time thì "500 user" thành tải lớn hơn nhiều lần |
| D19 | Mô hình đóng `ramping-vus`: khởi động 1 phút với 20 VU (`phase=warmup`, không tính) → tăng 2 phút → giữ 10 phút → giảm 1 phút; mỗi mức × mỗi cấu hình × 3 lần; thêm một lần soak 30 phút ở 200 VU (C2) | "User đồng thời" là số VU; lần đầu sau khởi động JVM luôn chậm hơn |
| D20 | Tiêu chí (giả định, spec không có): p95 đọc < 500 ms, p95 ghi < 1 000 ms, p99 < 2 000 ms, 5xx < 0,1 %, status ngoài dự kiến < 1 % (`unexpected_errors`), tất cả chỉ tính `phase=main` | Ngưỡng phổ biến cho API nghiệp vụ; đổi bằng `P95_READ` / `P95_WRITE` / `P99_ALL` mà không sửa script |
| D21 | Lịch đo (bổ sung 5/12): chạy 08:00–22:30 giờ VN; trong một lô chạy xen kẽ 100 → 200 → 500 → 100 → … (`-Order interleaved`, mặc định); cắm sạc, `env.txt` ghi nguồn điện | Dữ liệu tăng dần và máy nóng dần chia đều cho các mức thay vì dồn vào 500; S3 không có khung giờ sau 23:00 |
| D22 | Một lần stress trên C2 (`k6/stress.js`): bậc 100 → 200 → 400 → 600 → 800 VU, mỗi bậc 3 phút, dừng (`abortOnFail`, k6 exit 99) khi p95 > 5 s hoặc lỗi > 5 % | Ba mức cố định không cho biết hệ thống chịu tối đa bao nhiêu; threshold k6 tính dồn nên điểm gãy đọc trên Grafana |
| D23 | Gom số tự động: sau mỗi lần `collect_metrics.py` lấy số phía BE từ Prometheus → `server.json`; `summarize.py` in bảng trung vị (min–max) của 3 lần. Lần chạy **không hợp lệ** (chạy lại, `--exclude`): CPU máy chạy k6 TB > 90 %, chạy pin, `flow_failed` > 1 % do dữ liệu / giờ, bị gián đoạn; trượt threshold vẫn hợp lệ. Tag `phase` gắn vào từng request (`--tag testid` thay thế `options.tags`) | Không chụp Grafana bằng tay; trung vị bền với một lần nhiễu; tách lỗi môi trường khỏi kết quả |

### Phương án đã cân nhắc

| Phương án | Được | Mất |
|---|---|---|
| JMeter | Có GUI, recorder, báo cáo HTML sẵn | Kịch bản XML khó review; mỗi user ảo là một thread nặng; logic token và chuỗi id phải dựng bằng nhiều phần tử |
| Login tất cả trong `setup()` rồi chia token | Không có request login trong lúc đo | Nhiều VU dùng chung refresh token thì phiên bị thu hồi (ADR-0091) |
| Seed qua API | Đi đúng mọi rule | 20 000 lượt khám mất hàng chục phút và cần mở / đóng ca theo ngày cũ (BE không cho lùi ngày) |
| Đo trên stack dev | Không phải dựng thêm | Lẫn dữ liệu, cổng và volume của người dùng |

## Hệ quả

- Các điểm nghẽn dự đoán được ghi trước để đối chiếu với số đo: khóa dòng `branches` khi đặt lịch (mọi lượt đặt ở một chi nhánh chạy lần lượt), dòng `document_counters` cho mã Visit / Order / Payment (tuần tự trên toàn hệ thống), khóa các lô của một mặt hàng khi thu tiền, và pool Hikari 10.
- Số đo trên một laptop là cận dưới, không phải năng lực của máy chủ thật. Báo cáo phải ghi `env.txt`.
- Dữ liệu seed không có bài viết, đặt chỗ lưu trú hay đơn online: các endpoint đó trả danh sách rỗng hoặc không nằm trong tải.
- Script k6 đọc `k6/data/ids.json` do seed sinh, nên phải seed (hoặc `seed_perf.py --check`) trước khi chạy k6.
