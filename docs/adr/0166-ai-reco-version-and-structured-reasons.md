# ADR-0166: AI v2 S9 — Phiên bản thuật toán, ảnh chụp trọng số và mã lý do có cấu trúc (`T96`)

**Ngày:** 2026-12-04  
**Trạng thái:** Proposed (đã cài trên `dev`)  
**Task:** T96 (lát S9 của lộ trình AI gợi ý cá nhân hóa v2)  
**Liên quan:** ADR-0133 (bổ sung cho `RecommendationResponse` và `RecommendedItem`), ADR-0165, `docs/07-ai-subsystem.md` (`BR-AI-37`)

## Quyết định

1. **`RecommendationResponse`** thêm:
   - `algorithmVersion` (`"reco-v2.0"`): hằng phiên bản thuật toán, đổi khi công thức hoặc luật xếp hạng đổi.
   - `weights` (`RecoWeightsSnapshot{wA, wH, wP, wC}`): ảnh chụp trọng số chuẩn hóa đang có hiệu lực lúc tính điểm (`wC` là `null` cho tới khi áp thành phần đồng xuất hiện ở S6).
2. **`RecommendedItem`** giữ nguyên `reasons: List<String>` (tương thích ngược tuyệt đối) và thêm `reasonCodes: List<ReasonRef(code, params)>` do `RecoReasonGenerator` dựng trực tiếp từ dữ kiện đầu vào (`ReasonCode` 15 giá trị: `GENERIC`, `SPECIES_MATCH`, `AGE_RANGE`, `WEIGHT_RANGE`, `BREED_MATCH`, `KENNEL_MAX_WEIGHT`, `SERVICE_DUE`, `SERVICE_RECENT`, `USED_OTHER_GROOMING`, `STAYED_SAME_KENNEL`, `STAYED_BEFORE`, `PRODUCT_DUE`, `SAME_CATEGORY`, `COHORT_POPULAR`, `RECENTLY_POPULAR`). Mọi chuỗi `reasons[]` được dựng từ `RecoReasonGenerator.render(ref)` với câu chữ giống hệt ADR-0133.
3. **Cache key (`RecommendationService.trace`)** bổ sung `ALGORITHM_VERSION` và ảnh chụp trọng số `(wA, wH, wP)` để đổi `[CFG]` trọng số có hiệu lực ngay cả khi `ai.reco.cache_minutes > 0`.

## Kiểm chứng

| # | Kiểm tra / Đột biến | Nguồn chứng minh |
|---|---|---|
| 1 | Mọi `ReasonCode` (15 mã) dựng đúng câu tiếng Việt từ `params` | `RecoReasonGeneratorTest` |
| 2 | Đổi `ai.reco.weight_attr` trong lúc cache đang bật làm đổi `weights` trả về | `RecommendationServiceTest.responseCarriesVersionNormalizedWeightsAndStructuredReasonCodesDeterministically` |
| 3 | Bỏ `weights` khỏi `trace()` (đột biến giữ nguyên cache cũ) | Đỏ ở test trên (`updated.weights().wA()` kẹt ở `0.5`) |
| 4 | Contract OpenAPI parity & FE mock parity | `OpenApiContractParityIT`, `ai.mock.test.ts` |

