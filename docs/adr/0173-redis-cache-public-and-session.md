# ADR-0173: Cache Redis cho API công khai và bước tra phiên

- **Trạng thái:** Proposed (BE-1, 6/12/2026)
- **Liên quan:** ADR-0172 (bài đo k6: BE bão hòa ~150 req/s, mỗi request có token lấy kết nối Hikari 2 lần), ADR-0003 / ADR-0091 (tra phiên ở mỗi request — **thay phần "đọc DB mỗi request"**), ADR-0046 dòng 70 và ADR-0071 dòng 63 ("không cache" — **thay cho các endpoint công khai**), ADR-0100 (Redis, breaker fail-open), ADR-0154 (việc chạy sau commit), D056 (Redis không mật khẩu, mở cổng).
- **Thay một phần:** D7 phần "bỏ qua cache toàn BE" thay bởi ADR-0178 (chỉ bỏ qua bản cache của nhóm bump lỗi); D7 phần "một lệnh quá timeout là mở breaker" thay bởi ADR-0179 (breaker chỉ mở khi lỗi kết nối hoặc ≥ 3 s không lệnh nào thành công).
- **Triển khai:** `platform/cache/` (mới), `SessionAuthenticationService`, `SessionService`, `RefreshTokenService`, `Account` / `StaffProfile` + `AccountCacheInvalidation`; facade `PublicCatalogCache`, `PublicBranchCache`, `PublicContentCache` + listener `*CacheInvalidation` trên entity của catalog / branch / content (module BE-2, ghi ở `06` §6); `StockLedger`, `StockReservationDao`. Không migration, không đổi contract.

## Bối cảnh

Bài đo C1 / C2 (ADR-0172) cho thấy CPU BE chạm 100 % ở ~150 req/s; tăng pool 10 → 30 không tăng throughput. 45 % lượt đọc là API công khai (đọc nhiều, ghi ít) và mọi request có token đọc lại dòng `sessions` + `accounts` + `staff_profiles` trong một transaction riêng. Redis 7 đã có (rate limit, ADR-0100). Người dùng chốt: cache bằng Redis cho API công khai + bước tra phiên, TTL 3 phút, sửa dữ liệu thì xóa cache.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Cache 10 endpoint `GET /api/public/{products,products/{id},product-categories,services,branches,branches/{id},article-categories,articles,articles/{slug},pages/{key}}` và dòng JOIN tra phiên (`SessionAuthView`) | Hai điểm nóng của bài đo; dữ liệu công khai không nhạy cảm |
| D2 | TTL 3 phút (`app.cache.ttl`); sửa dữ liệu thì làm mới **sau commit** (rollback thì không) | Quyết định của người dùng; TTL chỉ còn là lưới an toàn cho thay đổi theo thời gian (lô hết hạn qua nửa đêm, bài hẹn giờ) |
| D3 | Không xóa từng key: mỗi nhóm dữ liệu có số phiên bản `pc:v:<nhóm>` (không TTL). Bản cache `pc:c:<vùng>:<khóa>` mang vector phiên bản đọc **trước** khi nạp DB; đọc = một `MGET`, dùng khi vector khớp. Sửa = `INCR` sau commit | Không có race đọc cũ - ghi sau: request đọc DB trước commit lưu bản mang phiên bản cũ, bị bỏ ngay. Không cần `SCAN` / xóa hàng loạt |
| D4 | Nhóm: `catalog` (sản phẩm, loại, dịch vụ, loại chuồng), `branch` (chi nhánh, giờ mở cửa, ngày nghỉ, dịch vụ theo chi nhánh), `stock` (số dư lô, hàng giữ online), `content` (bài viết, chuyên mục, trang), `acct:<id>` (tài khoản, hồ sơ nhân viên, phiên của tài khoản) | Sản phẩm = catalog + branch + stock; dịch vụ = catalog + branch; bán hàng chỉ làm mới cache sản phẩm |
| D5 | Làm mới qua JPA listener `@PostPersist/@PostUpdate/@PostRemove` trên entity (lớp `*CacheInvalidation` trong `entity/`, `@EntityListeners`), trừ câu ghi không qua entity: `SessionRepository.revoke*` / `rotateAccess` (gọi `invalidateCachedSessions` ở `SessionService`, `RefreshTokenService`), `StockLedger.apply`, `StockReservationDao` | Không bỏ sót use case ghi nào qua entity; module catalog / branch / content không có câu UPDATE hàng loạt |
| D6 | Mỗi bản cache ký HMAC-SHA256 trên khóa + nội dung (`CACHE_HMAC_SECRET`, trống thì dẫn xuất từ `JWT_SECRET` bằng HMAC với nhãn riêng). Sai chữ ký = miss | Redis không mật khẩu và mở cổng 6379 (D056): không ký thì ai trong LAN cũng ghi được bản phiên có role ADMIN hoặc chèn nội dung bài viết |
| D7 | Redis lỗi / quá 300 ms: đọc DB, breaker 30 s (`petcare.cache.unavailable`). Không `INCR` được (Redis lỗi hoặc breaker đang mở) ⇒ bỏ qua cache toàn BE trọn một TTL | Không bao giờ trả bản cũ sau một lần sửa đã commit — kể cả phiên đã đăng xuất / bị khóa |
| D8 | Cache đứng **ngoài** transaction: facade cho API công khai; `SessionAuthenticationService.authenticate` bỏ `@Transactional` (một câu đọc khi trượt) | `JpaTransactionManager` lấy kết nối ngay khi `begin`; trúng cache thì không chạm Hikari |
| D9 | Không cache: tìm kiếm tự do (`q`), trang > 4 hoặc `size` > 50, slug / mã trang ngoài `[A-Za-z0-9_-]{1,80}`, danh sách / trang rỗng, kết quả lỗi (404…) | Số khóa hữu hạn: Redis `volatile-ttl` sẽ đá khóa rate limit (TTL ngắn hơn) trước khi đá cache |
| D10 | Redis `maxmemory` 48 → 128 MB, container 64 → 160 MB. `app.cache.enabled` tắt mặc định và trong profile `test`, bật ở profile `docker` (`CACHE_ENABLED`) | Chỗ cho cache; IT cũ không cần Redis |
| D11 | Khóa sản phẩm / chi nhánh có ngày hôm nay (VN) | Giờ mở cửa hiệu lực theo ngày; lô hết hạn theo ngày |

Ngoại lệ có chủ đích với 07 §7.2: việc làm mới cache chạy **sau commit** (như ADR-0154), đồng bộ, không `@Async`, không `REQUIRES_NEW`, lỗi không ném ra (đã commit).

## Hệ quả

- Khóa / thu hồi / đổi vai trò / chuyển chi nhánh / refresh vẫn có hiệu lực ở request kế tiếp; điều kiện hạn phiên và `jti` luôn kiểm lại trên bản cache với `Clock`.
- **Trade-off (D093):** khi bán nhiều, nhóm `stock` tăng liên tục nên cache sản phẩm trúng ít; Redis khởi động lại từ snapshot RDB cũ có thể trả bản cache cũ ≤ 3 phút (phiên bản và bản cache cùng quay về snapshot); `findAuthView` khi trượt chạy ngoài transaction (một câu, autocommit).
- Đăng nhập làm mới cache phiên của tài khoản (ghi `last_login_at` qua entity) — chấp nhận, chỉ một lần trượt.

## Kiểm chứng

`VersionedCacheIT` (Redis thật, không Spring): trúng / trượt, race D3, commit một lần / rollback không, bản giả, bản chép sang khóa khác, bản ký bằng khóa khác, không lưu khi rỗng / lỗi, `INCR` lỗi ⇒ bỏ qua cache một TTL, Redis chết ⇒ trả dữ liệu < 3 s. `SessionAuthCacheIT`: đăng xuất, hủy mọi phiên, khóa qua entity, đổi vai trò, chuyển chi nhánh, refresh (token mới 200, token cũ 401), rollback, bản giả role ADMIN. `PublicCacheIT`: lần đọc thứ hai không chạm `BranchRepository` và body y hệt, sửa qua entity thấy ngay, sửa thẳng SQL vẫn thấy bản cache, 404 và `q` không cache. Unit: `CacheKeysTest`, `StockCacheInvalidationTest`, `SessionCacheInvalidationTest`. Đo lại: `run.ps1 -Config C2 -Script rate`.

## Bổ sung 10/12/2026: metric chẩn đoán

Ở 500 VU, tỷ lệ hit của cache `auth` rơi xuống 2–20 %. Để biết nguyên nhân, `RedisVersionedCache` đếm thêm ba metric. Các metric cũ giữ nguyên.

| Metric | Đếm gì |
|---|---|
| `petcare.cache.bypass{region, reason}` | Lượt bỏ qua cache, theo lý do: `breaker` (breaker đang mở), `bump-failed` (đang trong một TTL sau lần bump lỗi), `error` (MGET lỗi) |
| `petcare.cache.bumps{outcome}` | Kết quả tăng phiên bản: `ok`, `breaker-open` (không gửi được), `error` |
| `petcare.cache.redis{op, outcome}` | Thời gian luồng gọi phải chờ mỗi lệnh Redis, có bucket từ 1 ms đến 2 000 ms |

Thời gian chờ trong `petcare.cache.redis` gồm cả lúc luồng bị đói CPU hoặc JVM dừng vì GC, nên so được với timeout 300 ms. Trong khi đó `lettuce_command_completion_seconds` chỉ đo trên luồng netty.

Khi đo tải, `run.ps1` ghi thêm hai file:
- `redis.txt`: `INFO`, `LATENCY`, `SLOWLOG` của Redis;
- `containers.csv`: CPU từng container, lấy bằng `docker stats`.
