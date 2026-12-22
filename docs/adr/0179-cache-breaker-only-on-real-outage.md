# ADR-0179: Cache Redis — breaker chỉ mở khi Redis hỏng thật, gửi lại bump bị lỡ

- **Trạng thái:** Proposed (BE-1, 13/12/2026)
- **Liên quan:** ADR-0173 D7 (Redis lỗi / quá 300 ms ⇒ bỏ qua Redis 30 s): ADR này thay phần "một lệnh quá timeout là mở breaker". ADR-0178 (bỏ qua theo nhóm): làm hai việc mà nó ghi là "chưa làm" (breaker bớt nhạy, gửi lại bump bị lỡ). ADR-0100 (rate limiter dùng chung client Lettuce). ADR-0172 (đo tải k6).
- **Triển khai:** `platform/cache/RedisVersionedCache`, `CacheProperties` (`stall-seconds`), `platform/config/RedisClientConfig` (mới), `application.yml`.
- **Test:** `RedisVersionedCacheBreakerTest` (16 test), `RedisClientConfigTest`, `RedisStallIT` (Redis thật bị `docker pause` / `docker stop`), `VersionedCacheIT` (thêm `lostBumpIsReplayedOnTheNextReadAndTheOldEntryStaysInvalid`).

## Bối cảnh

13 lần đo C2 500 VU (11–13/12):
- Phía Redis, SET có p99 ≈ 0,1 ms. Phía BE, thời gian chờ một lệnh có p99 200–480 ms, vì BE dùng 230–266 % CPU trên trần 250 % và GC dừng tới 430 ms. Không lệnh nào chờ quá 1,3 s.
- Mỗi lần đo có 25–173 lệnh quá 300 ms, và số lần mở breaker gần bằng số đó. Sau ADR-0178 (13/12 17:58), 60 % lượt đọc cache bị chặn vì breaker và hit `auth` chỉ còn 17 %. Lần đo có 2 timeout (11/12) đạt hit 32 % và 201 RPS.

Breaker đang tắt cache đúng vào lúc BE cần nó nhất, vì một nguyên nhân không nằm ở Redis.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| 1 | Lỗi không phải timeout (kết nối bị từ chối, mất kết nối, lệnh bị từ chối) vẫn mở breaker ngay. Lettuce đặt `DisconnectedBehavior.REJECT_COMMANDS` qua `LettuceClientOptionsBuilderCustomizer` | Mặc định Lettuce xếp lệnh chờ kết nối lại cho tới timeout, nên Redis tắt trông giống "chậm". Từ chối ngay thì timeout chỉ còn nghĩa "chậm" |
| 2 | Timeout không mở breaker, chỉ request đó đọc DB (`bypass{reason=timeout}`). Breaker chỉ mở khi các lệnh liên tục quá timeout ít nhất `stall-seconds` (mặc định 3 s) mà không có lệnh nào thành công (`CACHE_STALLED`) | Phân biệt "Redis treo" với "BE bận". Chuỗi tính từ lần timeout đầu, không tính từ lần thành công cuối, nên một lần GC sau một quãng yên lặng không mở breaker. Ngưỡng 3 s gấp hơn 2 lần mức chờ tệ nhất đã đo |
| 3 | SET lỗi không bao giờ mở breaker, chỉ được đo | Mất một bản cache chỉ làm lần sau miss |
| 4 | Một INCR thành công xóa dấu `bump-failed` của nhóm đó, nếu dấu đã có **trước** lệnh. Sau một MGET thành công, gửi lại các bump bị lỡ trên đường đọc (ngoài transaction): tối đa 16 nhóm, một lượt mỗi giây, một luồng, dừng ở lỗi đầu tiên (`bumps{outcome=replayed}`) | Phiên bản tăng sau lần sửa thì bản cũ không còn khớp vector. Dấu chỉ còn sống tới khi Redis trả lời lại, thay vì cả TTL |
| 5 | Mỗi lần đánh dấu tạo một đối tượng `Mark` mới, và xóa bằng `remove(nhóm, dấu đã chụp)` | Nếu nhóm bị đánh dấu lại trong lúc gửi, kể cả cùng một `Instant`, dấu mới không bị xóa nhầm |
| 6 | Không đổi `breaker-seconds` (30), timeout 300 ms, tên metric | Breaker giờ chỉ mở khi Redis hỏng thật. Thêm hai giá trị tag mới là đủ để so trước / sau |

## Hệ quả

- Bảo đảm của ADR-0173 D7 / ADR-0178 ("không trả bản cũ sau một lần sửa đã commit") vẫn giữ: một dấu chỉ bị xóa sau một INCR thành công bắt đầu sau lúc đánh dấu.
- Redis treo thì mỗi request chờ thêm tối đa 300 ms trong ≤ 3 s trước khi breaker mở. Redis tắt thì breaker mở ngay, không chờ.
- Rate limiter (cùng client) cũng lỗi nhanh hơn khi mất kết nối. Breaker riêng của nó vẫn mở khi timeout; chấp nhận được vì nó fail-open và chỉ chạy trên đăng nhập.
- Không bảo đảm p95 đạt chuẩn: nguyên nhân gốc vẫn là CPU / GC của BE. Phải đo lại.
- Trạng thái vẫn ở trong bộ nhớ một instance. Khi không ai đọc cache thì không có lượt gửi lại, và dấu sống tối đa một TTL như trước.
