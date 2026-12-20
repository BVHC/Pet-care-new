# ADR-0178: Cache Redis — bump lỗi chỉ bỏ qua bản cache của đúng nhóm đó

- **Trạng thái:** Proposed (BE-1, 13/12/2026)
- **Liên quan:** ADR-0173 D7 (bump lỗi ⇒ bỏ qua cache **toàn BE** một TTL): ADR này thay phần "toàn BE". ADR-0172 (đo tải k6). Nợ D093 (cách bump `stock`) không đổi.
- **Triển khai:** `platform/cache/RedisVersionedCache` (một file).
- **Test:** `VersionedCacheIT`, gồm 7 test mới: `failedBumpOnlyBypassesEntriesOfThatGroup`, `entryWithSeveralGroupsIsBypassedWhenAnyFails`, `bumpWhileBreakerOpenMarksOnlyItsGroups`, `partialBumpMarksOnlyUnconfirmedGroups`, `entryLoadedAcrossAFailedBumpIsNotStored`, `tooManyFailedGroupsFallsBackToBypassingEverything`, `expiredGroupsAreCleanedBeforeTheLimit`.

## Bối cảnh

Đo C2 ở 500 VU ngày 13/12 (`results/20261213-1709_C2_mix_500vu_r1`): ≈ 95 % lượt đọc qua cache bị bỏ qua. Trong đó ≈ 99 000 lượt có lý do `bump-failed` và ≈ 18 700 lượt `breaker`. Khi cache thật sự được hỏi thì tỉ lệ trúng là 70 %.

Chuỗi gây ra:
1. Lệnh Redis quá 300 ms vì BE bão hòa CPU và GC dừng lâu, chứ Redis không chậm.
2. Breaker mở 30 s.
3. Mọi commit trong 30 s đó (bán hàng thì bump `stock`, đăng nhập hoặc refresh thì bump `acct:<id>`) không tăng được phiên bản.
4. **Mọi** vùng bị bỏ qua 3 phút, rồi vòng lặp lặp lại.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| 1 | Nhớ lỗi theo nhóm: `ConcurrentHashMap<nhóm, hạn>` với hạn = lúc lỗi + TTL. `getOrLoad` bỏ qua cache (`bump-failed`) khi **một** trong các `versionKeys` của nó còn trong hạn | Bản cache chỉ hết hiệu lực qua các nhóm nó khai báo, nên chỉ những bản cache đó có thể cũ |
| 2 | Bump lỗi giữa chừng: đánh dấu nhóm đang lỗi và các nhóm sau nó; nhóm đã `INCR` xong thì không đánh dấu. Breaker đang mở thì đánh dấu cả tập | Nhóm đã tăng thì bản cũ của nó đã hết hiệu lực; timeout mơ hồ thì coi như chưa tăng |
| 3 | Trần 10 000 nhóm (dọn mục hết hạn trước). Vượt trần thì bỏ qua mọi bản cache một TTL, như hành vi cũ | Bộ nhớ có giới hạn, và không bao giờ quên một nhóm còn trong hạn |
| 4 | Không lưu kết quả vừa nạp nếu trong lúc nạp, một nhóm của nó bị bump lỗi | Bản nạp trước lần sửa vẫn mang vector khớp trong Redis, nên sẽ sống quá hạn bỏ qua |
| 5 | Dọn mục hết hạn bằng `remove(key, value)` | Không xóa nhầm một nhóm vừa được luồng khác gia hạn |
| 6 | Không thêm metric; giữ nguyên `petcare.cache.bypass{region, reason}` | Đã đủ để đo trước / sau |

## Hệ quả

- Bảo đảm của ADR-0173 D7 ("không trả bản cũ sau một lần sửa đã commit") vẫn giữ, với điều kiện có sẵn: mỗi bản cache khai đủ các nhóm nó phụ thuộc (D093 #4).
- Ví dụ: bump `stock` lỗi chỉ làm `public-product(s)` đọc DB; bump `acct:42` lỗi chỉ làm phiên của tài khoản 42 đọc DB.
- Trạng thái vẫn nằm trong bộ nhớ của một instance, như trước.
- Chưa làm (ngoài phạm vi): breaker bớt nhạy (SET lỗi không mở breaker, cần N lần lỗi liên tiếp), gửi lại bump bị lỡ khi Redis hồi, bump `stock` chỉ khi đổi trạng thái còn / hết hàng (D093 #1). Hai việc đầu đã làm ở ADR-0179.
