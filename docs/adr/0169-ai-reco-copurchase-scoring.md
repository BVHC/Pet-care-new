# ADR-0169: Thành phần đồng xuất hiện mua chung C trong gợi ý sản phẩm (UC92 S6)

**Trạng thái:** Proposed (4/12/2026) · **Tác giả:** FE-1 · **Liên quan:** `docs/07-ai-subsystem.md` (`BR-AI-21`, `BR-AI-40`, §4.6, §7.3, §11 `I-15`), `docs/06-module-contracts.md` §6b `#29`, `docs/superpowers/specs/2026-12-02-ai-personalized-recommendation-design.md` §0.4 & §3, ADR-0133, ADR-0166, Flyway `V71`.

> Phần `sales`: method `OrderQueryApi.findCoPurchaseCounts`, câu SQL trên `SalesOrderRepository`, và `OrderAiReadIT` được FE-1 cài thay BE-2 theo duyệt của Hiến (3/12/2026); chờ BE-2 xác nhận.

## Bối cảnh

Theo spec §3, LightFM không phù hợp với dữ liệu thực tế hiện tại (ngừng bảo trì từ 2023, lỗi build trên Windows, thêm sidecar Python cho backend monolith). Để có gợi ý bán chéo *"Khách mua A thường mua thêm B"* hoàn toàn tất định, giải thích được và không thêm hạ tầng, lớp S6 bổ sung thành phần đồng xuất hiện `C` trực tiếp từ SQL trên đơn hàng `PAID` (bổ sung cho `P`, không thay `P`).

## Quyết định

1. **Hợp đồng chéo `I-15` (`sales` → `ai`, `06` §6b `#29`):**
   - Thêm `OrderQueryApi.CoPurchaseStat(Long anchorProductId, Long otherProductId, long sharedOrders, long anchorOrders)` và `findCoPurchaseCounts(Collection<Long> anchorProductIds, LocalDate since)` (`SalesOrderRepository.findCoPurchases`).
   - Câu SQL native lọc `orders.status = 'PAID'` và `orders.paid_at >= since (GMT+7)` (90 ngày gần nhất), **khử trùng lặp theo `(order_id, product_id)` bằng CTE `distinct_items`** trước khi tự nối `anchor` × `other` (`anchor.product_id <> other.product_id`) để một đơn có nhiều dòng cùng sản phẩm chỉ tính một đơn.

2. **Chỉ dùng neo cùng loài hoặc chưa gắn loài (`validAnchors`):**
   - Trong `RecommendationService.rankProducts`, chỉ giữ các `anchorId` trong `purchases.keySet()` có hồ sơ `species == null` hoặc `species == pet.species()`, tránh nhà nhiều thú trộn lịch sử mua hạt mèo vào gợi ý mua thêm cho chó.
   - Tên neo đọc ưu tiên từ `goods`; nếu neo đã ngừng kinh doanh hoặc là sản phẩm kê đơn nên vắng trong `goods`, đọc bổ sung qua `catalog.findProducts(missingNames)`.

3. **`CoPurchaseScorer` & luật hòa:**
   - Giữ cặp có `sharedOrders >= ai.reco.copurchase_min_support` (mặc định `3`, `[1..50]`, `[CFG]` V71) và `anchorOrders > 0`.
   - Tính `c = sharedOrders / anchorOrders` (`BigDecimal`, `DECIMAL64`). Khi nhiều neo cùng kéo tới một `otherId`, chọn `c` lớn nhất → `sharedOrders` lớn nhất → `anchorId` nhỏ nhất.

4. **Công thức điểm & fallback `0,5 / 0,3 / 0,2` (spec §0.4, `BR-AI-40`):**
   - `RecoWeights` chuẩn hóa ba trọng số `(wA, wH, wP)` trước như `BR-AI-21`.
   - Khi nhóm `PRODUCT` có ít nhất một sản phẩm đạt đồng xuất hiện và `wC = ai.reco.weight_copurchase > 0` (mặc định `0,2`, `[0..0.5]`, `[CFG]` V71):
     `score = 100 × ((1 − wC) × (wA·A + wH·H + wP·P) + wC·C)` (tức mặc định **0,4 / 0,24 / 0,16 / 0,2**), chụp `weights = { wA·(1−wC), wH·(1−wC), wP·(1−wC), wC }` khi `group` là `null` hoặc `PRODUCT`, và thêm `ReasonCode.CO_PURCHASE` (`"Khách mua {anchorName} thường mua thêm"`).
   - Nếu không có sản phẩm nào đạt ngưỡng `min_support` (hoặc `wC = 0`, hoặc đang lọc `GROOMING` / `BOARDING`), giữ nguyên công thức gốc **0,5 / 0,3 / 0,2** và `wC = null`.

5. **Khóa cache & đồng bộ mock FE:**
   - `RecommendationService.trace()` đưa thêm `wC`, `minSupport` và chuỗi sắp xếp `coStats` vào SHA-256 để đổi tham số `[CFG]` hoặc có đơn hàng `PAID` mới làm mất hiệu lực cache ngay dù `cache_minutes > 0`.
   - Mock `FE/src/shared/api/mock/ai.mock.ts` nhân bản cùng quy tắc `coPurchaseHitsOf` trên `allOrderRows()` (90 ngày gần nhất, `PAID`, khử trùng lặp sản phẩm theo đơn) và trọng số `weight_copurchase` / `copurchase_min_support`.

## Rà soát đột biến cô lập (`mut-s6`)

Chạy trên bản sao cô lập (`D:/Do-an/.c2-tmp/run_mut_s6.py`), 4/4 đột biến bị bắt:

| # | Đột biến | Test đỏ đầu tiên |
|---|---|---|
| 1 | `CoPurchaseScorer.java`: đổi `sharedOrders < minSupport` thành `<= minSupport` | `CoPurchaseScorerTest.respectsMinSupportThresholdAndExcludesInvalidAnchors()` |
| 2 | `RecoWeights.java`: bỏ nhân `scale = 1 - wC` trong `scoreWithCoPurchase` | `RecommendationServiceTest.coPurchaseAppliesScaledWeightsAndReasonWhenSupportReachedAndFallsBackBelowThreshold()` |
| 3 | `RecommendationService.java`: bỏ kiểm trùng loài `validAnchors` trong `rankProducts` | `RecommendationServiceTest.aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus()` / `coPurchaseIgnoresPurchasedAnchorOfAnotherSpecies()` |
| 4 | `RecommendationService.java`: bỏ `minSupport` khỏi chuỗi `trace()` | `RecommendationServiceTest.coPurchaseAppliesScaledWeightsAndReasonWhenSupportReachedAndFallsBackBelowThreshold()` |

