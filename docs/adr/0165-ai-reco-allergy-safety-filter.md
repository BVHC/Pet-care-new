# ADR-0165: Dị ứng của thú cưng và bộ lọc an toàn gợi ý sản phẩm (UC24, UC92, UC94; V69, BR-KH-15, BR-AI-36)

- **Trạng thái:** Proposed (FE-1, 4/12/2026; phần `customer` #22 / #23, `PetQueryApi.findAllergens` và V69 `pet_allergies` cài thay BE-2 theo duyệt của Hiến 3/12/2026, chờ BE-2 xác nhận)
- **Liên quan:** `docs/02-business-rules.md` (BR-KH-15, BR-KH-05, BR-KH-06), `docs/07-ai-subsystem.md` (§4.4 BR-AI-36, §7.1, §7.3, §7.4, §8, §11 I-13), `docs/06-module-contracts.md` (§6b hàng 27), ADR-0006, 0028, 0040, 0041, 0130, 0133 *(thay một phần D1, D4, D7, D8)*
- **Triển khai:**
  - Migration `V69__pet_allergies_and_item_ingredients.sql`
  - `customer`: `Allergen`, `PetAllergy`, `PetAllergyRepository`, `PetAllergyService`, `PetController` (#22 `GET` / #23 `PUT /api/pets/{petId}/allergies`), `PetQueryApi.findAllergens` / `PetQueryService`, `PetLifecycleService.deletePet`, `PetMapper`
  - `ai`: `ProfileCriteria`, `AiItemProfile`, `ItemProfile`, `ItemProfileService`, `SafetyNoteCode`, `SafetyNote`, `RecoSafetyFilter`, `RecommendationService`, `RecommendationCache`, `RecommendationResponse`
  - Contract & test parity: `m_customer.py`, `m_ai.py` (parity **250** operations, `SchemaMigrationIT` **82** bảng / **71** FK→`accounts`)
  - Frontend & mock: `PetAllergies.tsx`, `PetFormDialog.tsx`, `PetDetailDrawer.tsx`, `MedicalRecordEditor.tsx`, `domains/pets/*`, `ProfileForm.tsx`, `ProfilesTab.tsx`, `RecommendPage.tsx`, `shared/types/ai.ts`, `customer-pet.mock.ts`, `ai.seed.ts`, `ai.mock.ts`

## Bối cảnh

Gợi ý sản phẩm UC92 hiện xếp hạng hàng bán lẻ theo loài, tuổi, cân nặng, giống, lịch sử mua và độ phổ biến (ADR-0133), nhưng chưa xét dị ứng thành phần của thú cưng. Nếu một bé dị ứng thịt gà mà hệ thống vẫn gợi ý thức ăn hay dầu gội có chiết xuất gà, hoặc đồ ăn không rõ thành phần, gợi ý sẽ gây hại. Cần (1) lưu khai báo dị ứng của thú theo danh mục chuẩn tại module `customer` (`BR-KH-15`), (2) bổ sung thuộc tính thành phần trên `ai_item_profiles` (`UC94`), (3) áp bộ lọc cứng tất định + ghi chú minh bạch (`BR-AI-36`) cho nhóm `PRODUCT`, và (4) sửa điểm lịch sử "cùng danh mục" không cộng nhầm đơn mua thức ăn của loài khác sang loài đang xét.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| D1 | **Thứ tự lọc cứng §0.3 (`RecoSafetyFilter`) trên nhóm `PRODUCT`:** khi thú có ≥ 1 dị ứng, mỗi sản phẩm qua đúng 3 nhánh: (1) `ingredientTags` giao tập dị ứng của thú → `HIDE_ALLERGEN` *(kể cả khi `edible = false`, vd dầu gội gắn nhãn gà)*; (2) ngược lại, nếu chưa có hồ sơ hoặc `(edible != false && !ingredientsVerified)` → `HIDE_UNKNOWN`; (3) còn lại → `SHOW`. Thú chưa khai dị ứng → `SHOW` toàn bộ và phát `NO_ALLERGY_DECLARED` | Kiểm chứng bằng kiểm thử vét cạn 392 cặp (8 tập con dị ứng × 49 trạng thái hồ sơ) ở cả BE và FE (`0` vi phạm). Sản phẩm ngoài thực phẩm vẫn phải bị ẩn nếu gắn nhãn trùng dị nguyên tiếp xúc/ăn phải |
| D2 | **Phạm vi và vị trí chạy:** lọc cứng chỉ áp cho nhóm `PRODUCT` (`GROOMING` / `BOARDING` không lọc) và chạy **trước** `RecoAttributes`. Mẫu số độ phổ biến `c_max` vẫn tính trên mọi ứng viên `PRODUCT` sau `BR-AI-19` trước khi lọc | Giữ nguyên quy ước `BR-AI-21` / ADR-0133 D5: ẩn sản phẩm vì dị ứng không làm vọt điểm phổ biến `P` của các sản phẩm còn lại |
| D3 | **Quy tắc `safetyNotes` và ranh giới ngôn từ:** `ALLERGEN_MATCH` đếm mọi sản phẩm `HIDE_ALLERGEN` và điền `params.allergens` theo thứ tự enum `Allergen` (`label()` nối bằng `", "`); `INGREDIENTS_UNKNOWN` đếm mọi `HIDE_UNKNOWN`; thú chưa khai dị ứng trả `NO_ALLERGY_DECLARED` (`count = 0`). Khi có dị ứng nhưng không ẩn mục nào → `notes = []`. `safetyNotes` chỉ trả về khi `group` là null hoặc `PRODUCT` (`GROOMING` / `BOARDING` trả `[]`). Tuyệt đối **không** câu chữ hay nhãn nào khẳng định sản phẩm `"an toàn"` | Minh bạch lý do ẩn mà không tạo hiểu nhầm cam kết y khoa; `RecommendPage` hiển thị `safetyNotes` trước nhánh rỗng để người dùng vẫn thấy lý do ngay cả khi mọi sản phẩm đều bị ẩn |
| D4 | **Đính chính 1 (danh mục dị nguyên cố định):** 10 mã cố định trong enum `Allergen` (`CHICKEN`, `BEEF`, `PORK`, `FISH`, `LAMB`, `DAIRY`, `EGG`, `WHEAT`, `CORN`, `SOY`) + CHECK DB `ck_pet_allergies_allergen` & `ck_ai_item_profiles_ingredient_tags` | Tránh nhập liệu tự do lệch chuỗi giữa chủ/VET và `ai_item_profiles`; dễ đối chiếu 1–1 giữa Java enum, SQL CHECK, OpenAPI và TypeScript |
| D5 | **Đính chính 2 (lưu trữ & xóa mềm `pet_allergies`):** thay cả danh sách mỗi lần `PUT #23`; dòng bỏ đi hoặc đổi ghi chú bị xóa mềm (`removed_at`, `removed_by`); unique một phần `(pet_id, allergen) WHERE removed_at IS NULL`; service **`saveAllAndFlush(removed)` trước** khi chèn dòng mới | Khớp `PetAllergyService`: cột identity chèn ngay và index một phần sẽ lỗi 409 nếu chưa flush bản ghi cũ đã gắn `removed_at`; giữ lịch sử `recorded_by` / `removed_by` |
| D6 | **Đính chính 3 (phân quyền & audit #22/#23):** `GET #22` mở cho chủ hiện tại và nhân viên mọi chi nhánh; `PUT #23` chỉ cho chủ hiện tại (`CUSTOMER`) và bác sĩ (`VET`) — lễ tân (`RECEPTIONIST`) và chăm sóc (`CARETAKER`) nhận 403; không ghi bảng `audit_logs` (dấu vết qua `recorded_by`, `removed_by`, `created_at`, `removed_at`, giống `weight_records`) | Chủ và VET chịu trách nhiệm khai báo y khoa/chế độ ăn; lỗi thân `@Valid` (trùng / >10 / ghi chú >200) chạy trước `@PreAuthorize` theo ADR-0028, mã lạ → 400 `MALFORMED_REQUEST` trước 403 |
| D7 | **Đính chính 4 (vòng đời thú & xóa cứng):** thú đã mất (`BR-KH-05`) chỉ đọc (PUT → 400); xóa cứng thú chưa phát sinh giao dịch (`BR-KH-06`, `PetLifecycleService.deletePet`) xóa cứng cả `pet_allergies` (kể cả dòng đã xóa mềm) trước `pets` | Bảng dùng FK `RESTRICT`; nếu bỏ qua dòng đã xóa mềm sẽ dính lỗi ràng buộc khóa ngoại |
| D8 | **Đính chính 5–7 (`ai_item_profiles` & `RecoAttributes`):** UC94 thêm `edible` (`Boolean`), `ingredientsVerified` (`boolean`), `ingredientTags` (`List<Allergen>` chuẩn hóa bỏ null, bỏ trùng, sắp enum); gửi thông tin thành phần cho `SERVICE` → 400 `VALIDATION_FAILED` + CHECK DB; định nghĩa hồ sơ rỗng thêm `edible == null && !ingredientsVerified && ingredientTags.isEmpty()` *(chỉ đặt `edible = false` vẫn là hồ sơ)*; `RecoAttributes` giữ thuần, không đọc thành phần | Thức ăn và phụ kiện cùng dùng một bảng cấu hình nhưng không cho dịch vụ thẩm mỹ mang thành phần sản phẩm; đặt `edible = false` trên đồ chơi cho phép không cần xác minh thành phần vẫn vượt qua bộ lọc an toàn khi không gắn nhãn dị nguyên |
| D9 | **Đính chính 8 ("cùng danh mục" đúng loài):** khi tính `boughtCategories` của `PRODUCT`, nạp `ai_item_profiles` cho hợp ứng viên **và** `purchases.keySet()`, chỉ lấy sản phẩm khách đã mua nếu hồ sơ vắng, `species` null, hoặc cùng loài với thú đang xét | Chặn việc khách mua hạt cho mèo (cùng `product_category_id` "Thức ăn") lại kéo điểm "cùng danh mục" cho chó; bảo toàn công thức ví dụ 07 §7.3 (`92.0` / `37.0`) |
| D10 | **Đính chính 9 (khóa cache gợi ý):** `RecommendationService.trace` đưa thêm `new TreeSet<>(allergens).toString()`; `RecommendationCache.Ranked` lưu kèm `List<SafetyNote>` | Khai báo hoặc bỏ dị ứng ở #23 đổi khóa cache ngay (hết phải đợi 10 phút), trong khi `safetyNotes` vẫn đi kèm khi trúng cache và tuân thủ lọc `group` ở `respond` |

### Phương án bị loại

| Phương án | Vì sao loại |
|---|---|
| Lọc dị ứng **sau** `RecoAttributes` (gộp thành một bước lọc chung) | Nếu gộp sau, sản phẩm gắn dị nguyên hoặc chưa rõ thành phần vẫn tham gia hoặc che khuất bộ đếm `safetyNotes` phụ thuộc ứng viên; tách rõ bộ lọc cứng `RecoSafetyFilter` trước `RecoAttributes` làm thứ tự bất biến và đếm được chính xác toàn bộ sản phẩm đủ điều kiện bán (`BR-AI-19`) bị ẩn |
| `SafetyNote.params` có kiểu đa hình riêng theo từng `code` | Mỗi thông báo chỉ có 0–1 tham số chuỗi (hiện chỉ `allergens`); dùng `Map<String, String>` giữ OpenAPI schema phẳng, dễ mở rộng thêm tham số sau này mà không gãy sinh DTO FE/BE |

## Hệ quả

- **Schema & Parity:** V69 nâng tổng số bảng ERD lên **82** (`SchemaMigrationIT`) và FK→`accounts` lên **71**; tổng operation được `OpenApiContractParityIT` ghim tăng từ **248 → 250** (`customer-v1` thêm #22, #23; tổng toàn bộ 23 file YAML là **336** sau ADR-0156/0162).
- **Hợp đồng chéo module:** `PetQueryApi.findAllergens(Long petId)` và `customer-v1` #22/#23 được FE-1 cài thay BE-2 (Hiến duyệt 3/12/2026) và ghi nhận ở `docs/06-module-contracts.md` §6b hàng 27, chờ BE-2 xác nhận khi rà nhánh.
- **Vận hành DB demo:** V69 chưa áp lên DB demo (`5433` / `5434`); cần áp V69 (và V65/V66–V68 nếu còn thiếu theo thứ tự) trước khi chạy FE với BE thật ở màn dị ứng và UC94.

## Đột biến

Tất cả **21/21** đột biến (M1–M18 chạy trên bản sao cô lập `D:/Do-an/.c2-tmp/mut-s3/BE`; M19–M21 trên FE mock/page) đều bị test tương ứng bắt trên lần chạy đầu (**0 sống sót**).

| # | Đột biến | Test đỏ đầu tiên |
|---|---|---|
| M1 | `RecoSafetyFilter.verdict`: đảo luật 2 (`HIDE_UNKNOWN`) trước luật 1 (`HIDE_ALLERGEN`) | `RecoSafetyFilterTest.everyAllergenSubsetTimesEveryProfileHasZeroViolationsAgainstTheOracle` |
| M2 | `RecoSafetyFilter.verdict`: `edible = false` trả `SHOW` trước khi xét nhãn | `RecoSafetyFilterTest.everyAllergenSubsetTimesEveryProfileHasZeroViolationsAgainstTheOracle` *(cùng `aNonFoodTaggedWithADeclaredAllergenIsStillHidden`)* |
| M3 | `RecoSafetyFilter.verdict`: bỏ luật 2 (chưa biết thành phần vẫn `SHOW`) | `RecoSafetyFilterTest.everyAllergenSubsetTimesEveryProfileHasZeroViolationsAgainstTheOracle` *(cùng `notesListOnlyMatchedAllergensInEnumOrderAndCountEveryHiddenItem`, `aProductWithoutAProfileIsHiddenAsUnknownIngredients`)* |
| M4 | `RecommendationService.rank`: lọc cả dịch vụ `GROOMING` khi thú có dị ứng | `RecommendationServiceTest.allergiesHideMatchingAndUnknownProductsButNeverServices` |
| M5 | `RecommendationService.rankProducts`: tính `max` độ phổ biến chỉ trên `keptIds` | `RecommendationServiceTest.hidingAProductDoesNotRescaleThePopularityOfTheOthers` |
| M6 | `RecommendationService.trace`: bỏ `allergens` khỏi khóa cache | `RecommendationServiceTest.declaringAnAllergyChangesTheCacheKey` |
| M7 | `RecommendationCache.get`: trả `List.of()` cho `safetyNotes` khi trúng cache | `RecommendationServiceTest.safetyNotesSurviveACacheHit` |
| M8 | `RecommendationService.respond`: trả `safetyNotes` cả khi `group = GROOMING` | `RecommendationServiceTest.safetyNotesFollowTheGroupFilter` |
| M9 | `PetAllergyService.replace`: xóa cứng dòng bị bỏ thay vì xóa mềm | `PetAllergyIT.changingOnlyTheNoteSoftDeletesTheOldRowAndInsertsANewOne` *(cùng `putReplacesTheSetBySoftDeletingRemovedRowsAndInsertingAddedOnes`)* |
| M10 | `PetAllergyRepository.findByPetIdAndRemovedAtIsNull`: bỏ điều kiện `removed_at IS NULL` | `PetAiReadIT.allergensAreTheActiveRowsOnly` |
| M11 | `PetAllergyService.replace`: `saveAllAndFlush(added)` trước `saveAllAndFlush(removed)` | `PetAllergyIT.changingOnlyTheNoteSoftDeletesTheOldRowAndInsertsANewOne` |
| M12 | `PetController.replaceAllergies`: đổi `@PreAuthorize` sang `OWNER_OR_FRONT_DESK` | `PetAllergyIT.vetDeclaresForAnyPetAndIsTheRecorder` *(cùng `deceasedPetIsReadOnlyButReadable`, `roleMatrix`)* |
| M13 | `PetController.replaceAllergies`: mở thêm quyền `CARETAKER` | `PetAllergyIT.roleMatrix` |
| M14 | `PetLifecycleService.deletePet`: bỏ `allergies.deleteByPet(petId)` | `PetLifecycleIT.ownerAndReceptionistDeleteAFreshPetAndItsOwnWeights` |
| M15 | `ProfileCriteria.hasIngredientInfo`: bỏ kiểm `edible != null` | `ItemProfileServiceTest.aBodyWithOnlyEdibleFalseIsAProfileNotAnEmptyBody` |
| M16 | `ProfileCriteria.sameAs`: bỏ so khớp `ingredientTags` | `ItemProfileServiceTest.changingOnlyIngredientTagsIsARealWriteWithAudit` |
| M17 | `RecommendationService.rankProducts`: `boughtCategories` bỏ lọc theo loài | `RecommendationServiceTest.aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus` |
| M18 | `RecommendationService.rank`: chỉ nạp hồ sơ cho ứng viên, quên `purchases.keySet()` | `RecommendationServiceTest.aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus` |
| M19 | `ai.mock.ts` `recoSafetyFilter`: `edible === false` trả `SHOW` trước khi xét nhãn | `bất biến: mọi tập dị nguyên × mọi hồ sơ (392 cặp) — 0 vi phạm so với oracle §0.3` *(cùng ca dầu gội)* |
| M20 | `ai.mock.ts` `saveItemProfile`: biến `empty` kiểm truthy `!edible` | `chỉ edible=false vẫn là hồ sơ, không bị xóa` |
| M21 | `RecommendPage.tsx`: trả `EmptyBox` khi `items.length === 0` mà bỏ qua `safetyNotes` | `không còn mục nào vẫn hiện safetyNotes` |

