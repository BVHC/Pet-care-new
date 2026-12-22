# Script đo performance 9 module

Kịch bản: [../scenarioes/00-tong-quan.md](../scenarioes/00-tong-quan.md). Dùng lại stack và tiện ích của `BE/scripts/perf/` (ADR-0172), không sửa file nào ở đó.

> Trạng thái 22/12/2026: **mới viết, chưa chạy lần nào** trên BE thật. Seed bổ sung và 9 kịch bản phải qua bước chạy thử trước khi đo.

## Chạy

Cần Docker Desktop, `.env` ở gốc repo, k6 và Python 3.11. Chạy từ gốc repo:

```powershell
# 1. Chạy thử 1 VU cả 9 module: mọi API phải đúng status và không còn API "chưa gọi"
.\docs\testcases\be\pref_test\scripts\run-module.ps1 -Module all -Smoke -Reset

# 2. Đo từng module (500 VU, giữ 15 phút) hoặc -Module all (3-4 giờ, trong khung 08:00-22:30)
.\docs\testcases\be\pref_test\scripts\run-module.ps1 -Module catalog -Reset
```

`-Reset` **xóa volume của project `petcare-perf`**, gồm số liệu Prometheus / Grafana của các lần đo trước. Không đụng stack dev. File trong `results/` không bị xóa.

## File

| File | Việc |
|---|---|
| `run-module.ps1` | Dựng stack C2, gọi seed, chạy k6, gom số liệu |
| `seed_pref.py` | Seed (gốc + bổ sung), đặt token sống 720 phút, đăng nhập 746 tài khoản, đối soát |
| `docker-compose.pref.yml` | VietQR / SePay giả; ép SMTP về Mailpit và bỏ khóa Stripe của `.env` |
| `doi-soat-payment.sql` | Kiểm tiền và kho sau khi đo payment; mọi dòng phải bằng 0 |
| `k6/<module>.js` | 9 kịch bản |
| `k6/lib/pref.js` | Pha tải, chia luồng, gọi API theo mã, bảng kết quả |
| `data/` | `pref-ids.json`, `tokens.json` (sinh ra, đã gitignore) |

## Kết quả

Mỗi lần chạy tạo `../results/<ngày-giờ>_<module>_500vu/`:

- `bang-api.md`: p50 / p95 / p99, số mẫu, tỉ lệ lỗi, kết luận từng API; số lượt hoàn tất mỗi phút của từng luồng.
- `summary.json`, `server.json` (Hikari, CPU, heap, GC, cache), `report.html`, `env.txt`, `window.json`, `k6.log`.
- `doi-soat.txt`: chỉ có ở payment.

Chỉ pha giữ tải được tính. k6 trả mã 99 khi trượt ngưỡng: đó vẫn là kết quả hợp lệ.

## Khác với tài liệu kịch bản

- Thêm 1 000 lịch hẹn cho hôm nay và ngày mai (100 / ngày / chi nhánh). Không có chúng thì danh sách lịch ở quầy (LH-03) luôn rỗng và LH-04 không có mã để gọi.
- Bác sĩ gọi KH-11 trên thú có lịch sử, 30 % số lượt của họ, thay cho bước tạo khách.
- Chạy thử không tính ngưỡng thời gian, chỉ kiểm status và luồng.
