# ADR-0167: AI v2 S4 — Nhật ký sự kiện phản hồi gợi ý, ẩn theo thú và thống kê (`T97`)

**Ngày:** 2026-12-04  
**Trạng thái:** Proposed (đã cài trên `dev`)  
**Task:** T97 (lát S4 của lộ trình AI gợi ý cá nhân hóa v2)  
**Liên quan:** ADR-0133, ADR-0165, ADR-0166, `docs/07-ai-subsystem.md` (`BR-AI-38`, `ST25`)

## Quyết định

1. **Bảng LOG `ai_reco_events` (V70):**
   - Lưu sự kiện phản hồi gợi ý (`SHOWN`, `CLICKED`, `DISMISSED`, `ADDED_TO_CART`) cùng `customer_id`, `pet_id`, `reco_group`, `item_type`, `item_id`, `event_date` (giờ VN), `score`, `reason_codes` (JSONB), `algorithm_version`, `weights` (JSONB) và `created_at`.
   - Không đặt khóa ngoại tới `customers`, `pets` hay danh mục mục để giữ lịch sử thống kê và không cản xóa cứng thú chưa phát sinh giao dịch (`BR-KH-06`).
   - `SHOWN` được khử trùng lặp mỗi ngày giờ VN theo `(pet_id, item_type, item_id, event_date)` bằng partial unique index `ux_ai_reco_events_shown_daily` + `ON CONFLICT DO NOTHING` để tránh phình mẫu số khi khách tải lại trang.
   - Không thêm công tắc đồng ý riêng trong UI (chốt ngày 3/12/2026); `PURCHASED` / `BOOKED` không ghi trực tiếp ở S4 (giữ hướng phát triển).
2. **Hai endpoint `ai-v1` (#15, #16):**
   - `#15 POST /me/ai/recommendations/events` (`CUSTOMER`, chủ thú còn sống, HTTP `204`, lô 1–18 sự kiện): kiểm khớp `group` ↔ `itemType`, `ADDED_TO_CART` chỉ cho `PRODUCT` (`BR-AI-38`), `score` trong `[0, 100]`, thú thuộc khách và còn sống (`BR-KH-05`).
   - `#16 GET /ai/reco-stats` (`SUPER_MANAGER`, chỉ đọc, transaction `REPEATABLE_READ`): tổng hợp theo `(group, algorithmVersion)` trong `days` ngày gần nhất (`1..365`, mặc định `30`): `shown`, `clicked`, `dismissed`, `addedToCart`, `ctr`, `dismissRate`, `addToCartRate` (`0` cho `GROOMING`/`BOARDING`).
3. **Ẩn mục `DISMISSED` theo thú và tính bất biến `c_max`:**
   - `RecommendationService` đọc `RecoEventService.findDismissedItems(petId, now)` trong `[now - ai.reco.dismiss_days, now]` và đưa danh sách khóa bị ẩn vào `RecommendationCache` `trace()` để nút "Không phù hợp" có hiệu lực ngay cả khi bật cache.
   - Việc bỏ qua mục đã ẩn diễn ra **sau** khi tính `c_max` (`popularity` max của từng nhóm) trong `rankGrooming`, `rankBoarding`, `rankProducts`, nên ẩn mục phổ biến nhất không làm tăng điểm các mục còn lại. `RecoSafetyFilter` vẫn đếm `safetyNotes` trên toàn bộ ứng viên sản phẩm trước bước lọc ẩn.
4. **Tham số `[CFG]` & Job dọn dữ liệu `ST25`:**
   - Thêm `ai.reco.dismiss_days` (`90`, `1–365`) và `ai.reco.event_retention_days` (`365`, `30–730`, tách khỏi `ai.log.retention_days` vì `ai.log.retention_days` tối đa `180`).
   - Job `RecoEventCleanupJob` (`cron: "43 10 4 * * *"`, profile `test` dùng `"-"`) xóa theo lô (`500` dòng/lần, tối đa `20` lô/lượt) qua `RecoEventCleanupService` và ghi `jobMetrics.record("reco_event_cleanup", ...)` theo mẫu `ST23`.
5. **Giao diện & Mock FE:**
   - `RecommendPage` gửi lô `SHOWN` một lần mỗi lượt hiển thị, gửi `CLICKED` khi bấm CTA, gắn `?from=reco&petId=&algo=` vào liên kết sản phẩm để `AddToCartButton` gửi `ADDED_TO_CART` khi thêm giỏ thành công, và nút "Không phù hợp" (icon `EyeOff`, không emoji) gửi `DISMISSED` rồi làm mới danh sách.
   - `AdminAIPage` thêm tab "Thống kê gợi ý" (`RecoStatsTab`); `ai.mock.ts` nhân bản đúng hành vi khử trùng lặp `SHOWN`, lọc `DISMISSED` sau `c_max` và `safetyNotes`, cùng các ràng buộc lỗi của `#15`, `#16`.

## Kiểm chứng & Đột biến

- BE unit (`RecoReasonGeneratorTest`, `RecoAttributesTest`, `RecommendationServiceTest`, `RecoEventServiceTest`, `JobMetricsCoverageTest`): 62/62 PASS.
- BE IT (`AiSchemaIT`, `SchemaMigrationIT`, `OpenApiContractParityIT`, `AiJobScheduleIT`, `RecommendationIT`, `RecoEventIT`, `RecoEventCleanupIT`): 124/124 PASS.
- FE gate (`tsc --noEmit`, `eslint`, 5 file Vitest gồm `identity-admin.mock.test.ts`, `ai.mock.test.ts`, `RecommendPage.test.tsx`, `AdminAIPage.test.tsx`, `AddToCartButton.test.tsx`): 349/349 PASS.
- Kiểm đột biến cô lập (`D:/Do-an/.c2-tmp/run_mut.py`):

| # | Đột biến | Test đỏ đầu tiên |
|---|---|---|
| 1 | `RecoEventService`: bỏ điều kiện `!productType` cho phép `ADDED_TO_CART` trên `SERVICE` | `RecoEventServiceTest.rejectsForeignOrDeceasedPetAndInvalidInputsBeforeWriting` |
| 2 | `RecoEventService`: bỏ rẽ nhánh `raw.group() == PRODUCT` khi tính `addToCartRate` | `RecoEventServiceTest.computesRatesZeroSafeAndZeroAddToCartRateForServices` |
| 3 | `RecoEventService`: bỏ chặn thú đã mất `BR-KH-05` trong `recordEvents` | `RecoEventServiceTest.rejectsForeignOrDeceasedPetAndInvalidInputsBeforeWriting` |
| 4 | `RecommendationService`: bỏ `dismissed` khỏi khóa cache `trace()` | `RecommendationServiceTest.dismissedItemChangesCacheKeyAndDoesNotRescaleRemainingPopularityScores` |
| 5 | `RecommendationService`: tính `max` (`c_max`) sau khi lọc bỏ mục đã `DISMISSED` | `RecommendationServiceTest.dismissedItemChangesCacheKeyAndDoesNotRescaleRemainingPopularityScores` |

