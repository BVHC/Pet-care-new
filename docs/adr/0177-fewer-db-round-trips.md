# ADR-0177: Bớt lượt khứ hồi DB — `available-slots` đọc quota cả ngày một lần

- **Trạng thái:** Proposed (12/12/2026)
- **Liên quan:** ADR-0046 §8 ghi phương án "thêm `BranchQueryApi.quotasOn`… để lại tới khi đo thấy chậm"; ADR này thay phần đó. ADR-0172 (đo tải k6). ADR-0173 (cache).
- **Lưu ý số:** các báo cáo đo tải ngày 09/12 trong `BE/scripts/perf/results/` gọi "ADR-0176" (quota cả ngày, chính là nội dung ở đây) và "ADR-0177" (đọc lô thú / khách bằng projection). Cả hai đã revert và chưa từng vào repo; ADR này là ADR-0177 duy nhất.
- **Triển khai:** `branch/api/BranchQueryApi` (`quotasOn`, record `DayQuotas`), `branch/service/BranchQueryService`, `appointment/service/AvailableSlotService`; `run.ps1 -PgStat` (đếm câu SQL mỗi lần chạy).
- **Test:** `AvailableSlotServiceTest`, `BranchQueryServiceTest`, `BranchSettingsIT` (so khớp `quotasOn` với `quotaFor`), `AvailableSlotsIT.readsQuotasOnceForTheWholeDay`.

## Bối cảnh

Đo tải C2, 500 VU cho thấy thời gian giữ kết nối tăng theo **số lượt khứ hồi tới DB**, không theo độ nặng của câu: khoảng 42 ms mỗi câu khi CPU của BE bão hòa, r = 0,94 trên 29 API. Ngày 09/12 đã thử đổi dạng câu mà giữ nguyên số lần gọi (projection `SELECT new`): chỉ được khoảng 1 % CPU. Vì vậy chỉ làm những việc **bớt câu**.

Đợt mốc 12/12 (3 lần, `pg_stat_statements`): trung bình mỗi request có **1,65 câu `slot_quotas`**, vì `available-slots` đọc quota cho từng khung giờ (khoảng 47 câu cho mỗi lần gọi API này).

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| 1 | Thêm `DayQuotas quotasOn(branchId, group, date)` vào `BranchQueryApi`. Method đọc quota riêng của cả ngày (dùng method có sẵn `findBy…SlotDateBetween…`) và quota mặc định: tổng 2 câu. `DayQuotas.quotaAt(start)` trả quota riêng nếu có, không thì quota mặc định (đã gồm mức tối thiểu 1) | Thứ tự BR-LH-03 vẫn nằm ở module `branch`; không thêm câu truy vấn mới |
| 2 | Method trừu tượng. `AvailableSlotService` gọi đúng một lần, sau câu đếm; nếu không có khung nào thì không gọi | Chỉ có một lớp cài, không có stand-in nào; giữ thứ tự đọc của ADR-0046 |
| 3 | `quotaFor` giữ cho đặt lịch / đổi lịch (một khung, dưới khóa) | IT so khớp hai method trên cùng dữ liệu |

## Hệ quả

- `BranchQueryApi` (do BE-2 sở hữu) có thêm một method do BE-1 cài. Đã ghi ở `docs/06-module-contracts.md` §6 để BE-2 xác nhận.
- BR-LH-03 có hai bản cài: `quotaFor` dùng khi đặt lịch, `quotasOn` dùng khi hiển thị. `BranchSettingsIT` giữ hai bản khớp nhau.
- **Đã thử, đã revert: đặt mức cô lập bằng một câu trong transaction.**
  - Với transaction REPEATABLE READ, Spring gửi 3 câu để đổi mức cô lập trên kết nối: `SHOW TRANSACTION ISOLATION LEVEL`, rồi 2 lần `SET SESSION CHARACTERISTICS …`. Mỗi request trung bình tốn 1,25 câu loại này.
  - Đã thử thay 3 câu đó bằng một câu `SET TRANSACTION ISOLATION LEVEL …`, qua một lớp con của `HibernateJpaDialect` gắn vào EntityManagerFactory. Số câu giảm đúng như tính toán, nhưng đo tải không thấy nhanh hơn (đợt 2 bên dưới). Cách này lại phụ thuộc vào chi tiết bên trong Spring, nên đã revert.
  - Nếu làm lại, phải gắn dialect vào EntityManagerFactory. Nếu chỉ gắn vào `JpaTransactionManager`, `afterPropertiesSet` sẽ ghi đè mà không báo lỗi. Definition được bọc phải vẫn là `ResourceTransactionDefinition`, nếu không phiên Hibernate mất chế độ read-only.
- Chưa làm: đọc lô cho `PetViews` (N+1 của `GET /me/pets`, ADR-0041 đã chấp nhận).

## Kết quả đo

Chạy C2, 500 VU, mỗi đợt 3 lần, cùng một máy, ngày 12/12/2026, với `-Reset -PgStat`. Dữ liệu trong `BE/scripts/perf/results/20261212-{0934,1044,1219}_C2_mix_500vu_r{1,2,3}`. Bảng ghi trung vị; trong ngoặc là từng lần chạy.

| | Đợt 0 — mốc | Đợt 1 — ADR này | Đợt 2 — thêm phần đã revert |
|---|---|---|---|
| req/s | 122 (114 / 168 / 122) | 176 (176 / 176 / 156) | 129 (170 / 129 / 116) |
| p95 ms | 4183 | 1791 | 3813 |
| Giữ kết nối trung bình (ms) | 125 | 83 | 118 |
| Câu SQL / request | 12,3 | 11,2 | 10,1 |
| `slot_quotas` / request | 1,65 | 0,06 | 0,06 |
| Câu đổi mức cô lập / request | 1,25 | 1,23 | 0,41 |
| p95 `available-slots` (ms) | 5552 | 1889 | 3951 |

- Bằng chứng chắc chắn là số câu: `available-slots` giảm từ khoảng 47 câu xuống 2 câu mỗi lần gọi.
- Độ trễ dao động giữa các lần chạy tới khoảng 40 %, nên mức cải thiện độ trễ chỉ là ước lượng.
- CPU của BE vẫn bão hòa (0,93–0,95) ở cả ba đợt.
