# S1 — Tín hiệu sẵn có (T95) Implementation Plan

> **ĐÃ BỊ THAY THẾ (3/12/2026): không thực hiện plan này.** S1 (giới tính / triệt sản) bị bỏ khỏi phạm vi, xem spec §0. Chỉ **Task 4** (cùng danh mục theo loài + stub chặt + IT) được tái dùng, gộp vào plan S3. Số T95 / V69 / ADR-0165 chuyển cho S3. Giữ file để tra cứu.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. Chạy **tuần tự**: các task cùng sửa `ProfileCriteria` / `PetFacts`, và máy không chạy được hai Maven song song.

**Goal:** hồ sơ gợi ý (UC94) có thêm tiêu chí giới tính và triệt sản; điểm "cùng danh mục" không còn lấy đơn mua của thú khác loài; cache đổi khi giới tính / triệt sản đổi.

**Architecture:** thêm hai cột vào `ai_item_profiles` (V69), mở rộng `ProfileCriteria` → `RecoAttributes` (lọc + lý do) → DTO UC94 → hợp đồng `m_ai.py` → FE form + mock. `RecommendationService` nạp hồ sơ cho cả sản phẩm đã mua (kể cả không còn là ứng viên) để lọc "cùng danh mục" theo loài.

**Tech Stack:** Java 21, Spring Boot 3.5, Flyway, JUnit 5, Testcontainers; React 18 + TS, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-02-ai-personalized-recommendation-design.md` §5 S1, §6. Lộ trình: `docs/superpowers/plans/2026-12-03-ai-reco-v2-roadmap.md`.

## Global Constraints

- Mọi dòng "Global Constraints" và "Bước 0" của lộ trình áp dụng.
- Số của lát: **T95 · V69 · ADR-0165**; parity 248, `ConfigKey` 85, `ERD_TABLES` 81 **không đổi** (không op, khóa, bảng mới).
- Thú thiếu dữ liệu: `Sex.UNKNOWN` hoặc `isNeutered == null` = tiêu chí **không đánh giá** (không loại, không phạt), đúng BR-AI-20.
- **Quyết định của lát (ghi vào ADR-0165 như giả định đã chọn):** giới tính / triệt sản **không khớp thì loại mục**, giống loài / tuổi / cân nặng (không như giống, vốn chỉ mất điểm). Lý do: đây là sự kiện có cấu trúc từ danh sách cố định, và hồ sơ đặt tiêu chí này nghĩa là sản phẩm làm riêng cho nhóm đó.
- Chuỗi lý do (nguyên văn): `"Phù hợp thú đực"`, `"Phù hợp thú cái"`, `"Dành cho thú đã triệt sản"`, `"Dành cho thú chưa triệt sản"`. Thứ tự lý do: loài, giới tính, triệt sản, tuổi, cân nặng, giống.
- `neutered = false` là **một giá trị**, không phải "trống": mọi chỗ so (`isEmpty`, `sameAs`, audit `snapshot`, mock `empty`) kiểm `null`, không kiểm truthy.
- Ví dụ tính tay `docs/07` §7.3 phải giữ nguyên: Mochi 92,0 / "Cắt tỉa lông chó lớn" bị loại / "Spa" 37,0.

## Review Focus

1. Thú UNKNOWN giới tính + chưa rõ triệt sản (đa số thú demo) với hồ sơ có đặt cả hai tiêu chí → mục vẫn hiện, A tính như trước S1. Test: Task 2 `unknownSexOrNeuteredOfThePetLeavesThoseCriteriaUnevaluated`.
2. PUT chỉ có `neutered: false` → được lưu là hồ sơ, không bị xóa như "body rỗng". Test: Task 3 `aBodyWithOnlyNeuteredFalseIsAProfileNotAnEmptyBody` (BE) và Task 5 mock.
3. Client cũ gửi PUT không có `sex` / `neutered` → PUT thay toàn bộ nên hai trường bị xóa (hành vi PUT hiện có). Test: Task 3 mở rộng `putReplacesTheWholeProfileSoAnOmittedFieldIsCleared`.
4. Sản phẩm mèo đã mua nay hết hàng (không còn là ứng viên) → vẫn không cộng "cùng danh mục" cho chó. Test: Task 4 `aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus` (stub chặt) + IT.
5. Cache đang ấm rồi đổi triệt sản của thú → lượt sau thấy danh sách mới. Test: Task 4 IT `changingNeuteredChangesTheListEvenWhileTheCacheIsWarm`.

---

### Task 0: Bước 0

- [ ] **Step 1:** chạy Bước 0 của lộ trình. Thêm: `git ls-tree -r --name-only origin/dev BE/src/main/resources/db/migration | grep V69` và `git ls-tree -r --name-only origin/dev docs/adr | grep 0165` đều rỗng. Bị chiếm thì đổi số trong plan này trước.
- [ ] **Step 2:** nền xanh trước khi sửa, từ `BE/`:
  `mvn test -Dtest='RecoAttributesTest,ItemProfileServiceTest,RecommendationServiceTest'` → `BUILD SUCCESS`.

### Task 1: Cột V69 + `ProfileSex` + `ProfileCriteria` / entity

**Files:**
- Create: `BE/src/main/resources/db/migration/V69__ai_item_profile_sex_neutered.sql`
- Create: `BE/src/main/java/com/petcare/module/ai/entity/ProfileSex.java`
- Modify: `BE/src/main/java/com/petcare/module/ai/entity/ProfileCriteria.java` (thêm 2 thành phần, `isEmpty()`, `sameAs()`)
- Modify: `BE/src/main/java/com/petcare/module/ai/entity/AiItemProfile.java` (2 trường, `apply()`, `criteria()`)
- Modify: mọi chỗ gọi `new ProfileCriteria(` (3 main + 11 test: `ItemProfileServiceTest` 6, `RecommendationServiceTest` 4, `RecoAttributesTest` 1) — truyền `null, null`
- Test: `BE/src/test/java/com/petcare/AiSchemaIT.java` (cạnh ca P5 `itemProfileRangesSpeciesAndIntervalAreChecked`, :347–385), `BE/src/test/java/com/petcare/SchemaMigrationIT.java:228` (danh sách version thêm `"69"`)

**Interfaces:**
- Produces: `enum ProfileSex { MALE, FEMALE }`; `record ProfileCriteria(ProfileSpecies species, Integer minAgeWeeks, Integer maxAgeWeeks, BigDecimal minWeightKg, BigDecimal maxWeightKg, List<String> breedKeywords, Integer repeatIntervalDays, ProfileSex sex, Boolean neutered)`.

- [ ] **Step 1: Viết test schema (đỏ)** trong `AiSchemaIT`, theo mẫu ca CHECK `risk_level` (:267–281):

```java
@Test
void itemProfileSexIsCheckedAndNeuteredIsNullable() {
    // 'UNKNOWN' không thuộc tập MALE/FEMALE của hồ sơ item
    assertThatThrownBy(() -> insertProfile("sex", "'UNKNOWN'"))
            .hasMessageContaining("ck_ai_item_profiles_sex");
    insertProfile("sex", "'FEMALE'");      // hợp lệ
    insertProfile("neutered", "false");    // hợp lệ, null cũng hợp lệ (mặc định)
}
```
(`insertProfile` = cách ca P5 đang chèn một dòng hồ sơ; dùng lại helper sẵn có của lớp.) Thêm `"69"` vào danh sách version ở `SchemaMigrationIT:228`.

- [ ] **Step 2: Chạy, thấy đỏ** (Docker Desktop phải bật), từ `BE/`:
  `mvn verify -Dit.test='AiSchemaIT,SchemaMigrationIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL (cột `sex` chưa có; version 69 thiếu).

- [ ] **Step 3: Viết V69** (header theo mẫu V68: khối `-- ====`, dòng `-- V69 — ... (docs/adr/0165-...)`, gạch đầu dòng `*`):

```sql
ALTER TABLE ai_item_profiles ADD COLUMN sex VARCHAR(30);
ALTER TABLE ai_item_profiles ADD COLUMN neutered BOOLEAN;
ALTER TABLE ai_item_profiles
    ADD CONSTRAINT ck_ai_item_profiles_sex CHECK (sex IN ('MALE', 'FEMALE'));
```
`VARCHAR(30)` + CHECK chỉ ASCII là bắt buộc (`SchemaMigrationIT.enumCheckColumnsAreVarchar30`, :387).

- [ ] **Step 4: Sửa Java.** `ProfileSex` cùng package `entity`. `ProfileCriteria` thêm `sex`, `neutered` ở cuối; `isEmpty()` thêm `sex == null && neutered == null`; `sameAs()` so cả hai (`Objects.equals`). `AiItemProfile`: `@Enumerated(EnumType.STRING) @Column(name = "sex", length = 30) ProfileSex sex;` và `@Column(name = "neutered") Boolean neutered;`, cập nhật `apply(ProfileCriteria)` và `criteria()`. Sửa mọi chỗ gọi constructor (truyền `null, null`).

- [ ] **Step 5: Chạy lại** lệnh Step 2 → PASS; và `mvn test -Dtest='RecoAttributesTest,ItemProfileServiceTest,RecommendationServiceTest'` → PASS (chỉ đổi chữ ký, hành vi chưa đổi).

### Task 2: `RecoAttributes` đánh giá giới tính + triệt sản

**Files:**
- Modify: `BE/src/main/java/com/petcare/module/ai/service/PetFacts.java` → `record PetFacts(Species species, String breed, Long ageWeeks, BigDecimal weightKg, Sex sex, Boolean neutered)` (`Sex` = `com.petcare.module.customer.api.Sex`)
- Modify: `BE/src/main/java/com/petcare/module/ai/service/RecommendationService.java:184-185` (dựng `PetFacts` từ `PetProfile.sex()`, `PetProfile.isNeutered()`)
- Modify: `BE/src/main/java/com/petcare/module/ai/service/RecoAttributes.java` (`evaluate`, :31–80)
- Modify: mọi `new PetFacts(` trong test (7 chỗ ở `RecoAttributesTest`) — `MOCHI` thành `new PetFacts(Species.DOG, "Poodle", 20L, new BigDecimal("3.2"), Sex.MALE, null)`
- Test: `BE/src/test/java/com/petcare/module/ai/service/RecoAttributesTest.java`

**Interfaces:**
- Consumes: `ProfileCriteria.sex()`, `.neutered()` (Task 1).
- Produces: `static Optional<Match> evaluate(ProfileCriteria criteria, PetFacts pet)` — chữ ký không đổi; `PetFacts` 6 thành phần.

- [ ] **Step 1: Viết test (đỏ).** Helper mới trong lớp: `criteria(ProfileSpecies species, ProfileSex sex, Boolean neutered)` (các trường khác null / rỗng) và `dog(Sex sex, Boolean neutered)` = Mochi với giới tính / triệt sản cho trước.

```java
@Test
void sexMismatchExcludesTheItem() {
    assertThat(RecoAttributes.evaluate(criteria(DOG, ProfileSex.FEMALE, null), dog(Sex.MALE, null))).isEmpty();
}

@Test
void neuteredMismatchExcludesTheItemBothWays() {
    assertThat(RecoAttributes.evaluate(criteria(DOG, null, true), dog(Sex.MALE, false))).isEmpty();
    assertThat(RecoAttributes.evaluate(criteria(DOG, null, false), dog(Sex.MALE, true))).isEmpty();
}

@Test
void unknownSexOrNeuteredOfThePetLeavesThoseCriteriaUnevaluated() {
    var m = RecoAttributes.evaluate(criteria(DOG, ProfileSex.FEMALE, true), dog(Sex.UNKNOWN, null)).orElseThrow();
    assertThat(m.a()).isEqualByComparingTo("1");
    assertThat(m.reasons()).containsExactly("Phù hợp với chó");
}

@Test
void matchingSexAndNeuteredAreEvaluableWithReasonsRightAfterSpecies() {
    var m = RecoAttributes.evaluate(criteria(DOG, ProfileSex.FEMALE, true), dog(Sex.FEMALE, true)).orElseThrow();
    assertThat(m.a()).isEqualByComparingTo("1");
    assertThat(m.reasons()).containsExactly("Phù hợp với chó", "Phù hợp thú cái", "Dành cho thú đã triệt sản");
}

@Test
void sexAloneOnAProfileIsAFullMatchNotTheNeutralScore() {
    var m = RecoAttributes.evaluate(criteria(null, ProfileSex.MALE, false), dog(Sex.MALE, false)).orElseThrow();
    assertThat(m.a()).isEqualByComparingTo("1");
    assertThat(m.reasons()).containsExactly("Phù hợp thú đực", "Dành cho thú chưa triệt sản");
}

@Test
void sexAndNeuteredCountTowardsTheEvaluableShareWithABreedMismatch() {
    // loài khớp, giới tính khớp, giống lệch: 2/3
    var c = new ProfileCriteria(DOG, null, null, null, null, List.of("corgi"), null, ProfileSex.MALE, null);
    var m = RecoAttributes.evaluate(c, dog(Sex.MALE, null)).orElseThrow();
    assertThat(m.a()).isEqualByComparingTo(BigDecimal.valueOf(2).divide(BigDecimal.valueOf(3), MathContext.DECIMAL64));
}
```

- [ ] **Step 2: Chạy, thấy đỏ:** `mvn test -Dtest=RecoAttributesTest` → FAIL ở 6 ca mới.

- [ ] **Step 3: Cài trong `evaluate`**, ngay sau khối loài: giới tính đánh giá được khi `criteria.sex() != null && pet.sex() != Sex.UNKNOWN`; triệt sản đánh giá được khi `criteria.neutered() != null && pet.neutered() != null`. Lệch → `return Optional.empty()`; khớp → `matched++` + lý do (chuỗi ở Global Constraints). So giới tính bằng `name()` như loài.

- [ ] **Step 4: Chạy lại** `mvn test -Dtest='RecoAttributesTest,RecommendationServiceTest'` → PASS (11 ca cũ + 6 ca mới; ví dụ Mochi không đổi).

### Task 3: UC94 — DTO, service, hợp đồng

**Files:**
- Modify: `BE/src/main/java/com/petcare/module/ai/dto/ItemProfile.java` (thêm `ProfileSex sex`, `Boolean neutered` ở cuối; `toCriteria()`, `from(criteria)`)
- Modify: `BE/src/main/java/com/petcare/module/ai/service/ItemProfileService.java` (`snapshot()` thêm khóa `"sex"`, `"neutered"`)
- Modify: `docs/api/generator/m_ai.py:158-164` (schema `ProfileSex`, 2 trường của `ItemProfile`)
- Test: `BE/src/test/java/com/petcare/module/ai/service/ItemProfileServiceTest.java`, `BE/src/test/java/com/petcare/module/ai/ItemProfileIT.java` (era 2045 giữ nguyên)

**Interfaces:**
- Consumes: `ProfileCriteria` 9 thành phần (Task 1).
- Produces: JSON `ItemProfile` có `sex` (`"MALE"` | `"FEMALE"` | vắng) và `neutered` (`true` | `false` | vắng); FE (Task 5) dùng đúng hai tên này.

- [ ] **Step 1: Viết test service (đỏ).** Helper `body(...)` của lớp thêm hai tham số cuối `ProfileSex sex, Boolean neutered`.

```java
@Test
void aBodyWithOnlyNeuteredFalseIsAProfileNotAnEmptyBody() {
    var row = service.save(ItemType.PRODUCT, PRODUCT_ID, body(null, null, null, null, null, List.of(), null, null, false));
    assertThat(row.hasProfile()).isTrue();
    assertThat(row.profile().neutered()).isFalse();
    // repository.saveAndFlush được gọi một lần; audit AI_ITEM_PROFILE_SAVED có after.neutered == false
}

@Test
void changingOnlySexIsARealWriteWithAudit() {
    // dòng hiện có sex = MALE; PUT giống hệt nhưng sex = FEMALE
    // → saveAndFlush một lần, audit SAVED với before.sex = "MALE", after.sex = "FEMALE", cache bị xóa sau commit
}

@Test
void anUnchangedPutWithSexAndNeuteredWritesNothing() {
    // dòng hiện có (DOG, FEMALE, true); PUT y hệt → không saveAndFlush, không audit, cache giữ
}
```
Mở rộng `putReplacesTheWholeProfileSoAnOmittedFieldIsCleared`: dòng cũ có `sex = MALE, neutered = true`, PUT không có hai trường → dòng mới `sex == null && neutered == null`.

- [ ] **Step 2: Viết test IT (đỏ)** trong `ItemProfileIT`: helper `profile(...)` thêm overload nhận `String sex, Boolean neutered`.
  - `invalidBodiesAreRejectedWith400AndNothingIsWritten` (:268): thêm `bad.add(profile("DOG", ..., "UNKNOWN", null))` → 400, không dòng nào được ghi.
  - Ca mới `sexAndNeuteredRoundTripThroughPutAndList`: PUT `{species: "DOG", sex: "FEMALE", neutered: false, breedKeywords: []}` → 200, `profile.sex == "FEMALE"`, `profile.neutered == false`; GET #12 trả đúng hai giá trị ở hàng đó; truy vấn DB `SELECT sex, neutered FROM ai_item_profiles WHERE product_id = ?` → `('FEMALE', false)`.

- [ ] **Step 3: Chạy, thấy đỏ:** `mvn test -Dtest=ItemProfileServiceTest` → FAIL; `mvn verify -Dit.test=ItemProfileIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL.

- [ ] **Step 4: Cài.** `ItemProfile`: `@Schema(nullable = true, description = "Vắng = mọi giới tính") ProfileSex sex`, `@Schema(example = "true", nullable = true, description = "Vắng = không xét; true = chỉ thú đã triệt sản; false = chỉ thú chưa triệt sản") Boolean neutered` (parity bắt mọi leaf không phải enum / `$ref` phải có `example`, `OpenApiContractParityIT:255`). `snapshot()` thêm hai khóa. `m_ai.py`: `m.schema("ProfileSex", None, enum=["MALE", "FEMALE"])`, `"sex": "ref:ProfileSex?|Vắng = mọi giới tính"`, `"neutered": "bool?|Vắng = không xét; true = chỉ thú đã triệt sản; false = chỉ thú chưa triệt sản"`.

- [ ] **Step 5: Sinh hợp đồng**, từ gốc repo: `python docs/api/generator/generate.py ai && node docs/api/check-contracts.mjs` → không lỗi; `git diff --stat docs/api` chỉ đổi `ai-v1.*`.

- [ ] **Step 6: Chạy lại** Step 3 + `mvn verify -Dit.test=OpenApiContractParityIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → PASS (vẫn 248 op).

### Task 4: "Cùng danh mục" theo loài + khóa cache

**Files:**
- Modify: `BE/src/main/java/com/petcare/module/ai/service/RecommendationService.java` (:135 purchases, :208–210 nạp hồ sơ, :302–340 `rankProducts`, :168–175 `trace()`)
- Test: `BE/src/test/java/com/petcare/module/ai/service/RecommendationServiceTest.java`, `BE/src/test/java/com/petcare/module/ai/RecommendationIT.java` (era 2044 giữ nguyên)

**Interfaces:**
- Consumes: `PetFacts.sex()`, `.neutered()` (Task 2); `AiItemProfileRepository.findByProductIdIn(Collection<Long>)` (sẵn có); `AiReadFixtures.sexAndNeutered(petId, sex, Boolean)`, `.order(...)`, `.goodsLine(...)` (sẵn có).

- [ ] **Step 1: Siết stub.** Trong `RecommendationServiceTest`, stub `findByProductIdIn` chỉ trả hồ sơ có id **nằm trong tham số được hỏi** (hiện trả mọi hồ sơ bất kể id, nên đột biến "quên nạp hồ sơ hàng đã mua" sẽ sống). Chạy `mvn test -Dtest=RecommendationServiceTest` → vẫn PASS (nếu đỏ: ca nào dựa vào hành vi cũ thì sửa ca đó cho đúng ý).

- [ ] **Step 2: Viết test unit (đỏ):**

```java
@Test
void aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus() {
    // DOG_FOOD: ứng viên, danh mục 9. CAT_FOOD: không phải ứng viên (hết hàng), hồ sơ species = CAT.
    purchases.put(CAT_FOOD, TODAY.minusDays(10));
    productProfiles.put(CAT_FOOD, speciesOnly(ProfileSpecies.CAT));
    var dogFood = productItem(recommendForDog(), DOG_FOOD);
    assertThat(dogFood.reasons()).doesNotContain("Bạn từng mua sản phẩm cùng danh mục");
}

@Test
void aPurchasedProductWithoutAProfileOrWithoutASpeciesStillCountsForTheSameCategoryRule() {
    purchases.put(OTHER_GOODS, TODAY.minusDays(10));      // không hồ sơ
    assertThat(productItem(recommendForDog(), DOG_FOOD).reasons()).contains("Bạn từng mua sản phẩm cùng danh mục");
    productProfiles.put(OTHER_GOODS, speciesOnly(null));   // hồ sơ không đặt loài
    assertThat(productItem(recommendForDog(), DOG_FOOD).reasons()).contains("Bạn từng mua sản phẩm cùng danh mục");
}

@Test
void changingSexOrNeuteredChangesTheCacheKey() {
    // cùng thú, đổi Sex.MALE → Sex.FEMALE, rồi isNeutered null → true: mỗi lần là một khóa cache khác
}
```
(`recommendForDog`, `productItem`, `speciesOnly` = helper đặt theo tên thật của lớp; giữ ý nghĩa như trên.)

- [ ] **Step 3: Viết test IT (đỏ)** trong `RecommendationIT`, helper mới `profileOfProduct(long productId, String species, String sex, Boolean neutered)` (raw INSERT như `profileOfService`):
  - `aCatFoodPurchaseDoesNotBoostDogFoodOfTheSameCategory`: hai sản phẩm (fixture `product()` đặt mọi sản phẩm cùng `category_id = 999999`), hồ sơ `catFood` species CAT, đơn PAID của chủ chó có `goodsLine(order, catFood, 1)` → `GET /api/me/ai/pets/{dog}/recommendations` → mục `dogFood` không có lý do "Bạn từng mua sản phẩm cùng danh mục".
  - `changingNeuteredChangesTheListEvenWhileTheCacheIsWarm`: hồ sơ sản phẩm `neutered = true`; `sexAndNeutered(dog, "MALE", false)` → GET không có sản phẩm; `sexAndNeutered(dog, "MALE", true)` → GET (cache còn ấm) có sản phẩm, lý do chứa "Dành cho thú đã triệt sản".

- [ ] **Step 4: Chạy, thấy đỏ:** `mvn test -Dtest=RecommendationServiceTest` và `mvn verify -Dit.test=RecommendationIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL ở ca mới.

- [ ] **Step 5: Cài.** Nạp hồ sơ **một lần** cho hợp của id ứng viên sản phẩm và `purchases.keySet()`. `boughtCategories` chỉ lấy sản phẩm đã mua có hồ sơ vắng, hoặc `species == null`, hoặc `species.name().equals(pet.species().name())`. `trace()` thêm `String.valueOf(pet.sex())` và `String.valueOf(pet.isNeutered())`.

- [ ] **Step 6: Chạy lại** Step 4 → PASS; ca `workedExampleThroughTheRealQueryApisGives92...` vẫn PASS.

### Task 5: FE — form UC94, mock, engine mock

**Files:**
- Modify: `FE/src/shared/types/ai.ts` (:27, :35, :231–241: `ProfileSex`, `PROFILE_SEX`, `ItemProfile.sex?`, `ItemProfile.neutered?`)
- Modify: `FE/src/pages/admin/ai/labels.ts` (`PROFILE_SEX_LABELS = { MALE: 'Đực', FEMALE: 'Cái' }`)
- Modify: `FE/src/pages/admin/ai/ProfileForm.tsx` (2 select mới, `Draft`, `draftOf`, `bodyOf`)
- Modify: `FE/src/pages/admin/ai/ProfilesTab.tsx:21-33` (`summaryOf` thêm "Đực"/"Cái", "Đã triệt sản"/"Chưa triệt sản")
- Modify: `FE/src/shared/api/mock/ai.mock.ts` (`saveItemProfile` :629–695 kiểm enum `sex` như BE, biến `empty` :689; engine: `RecoPet` :819, `attributeFit` :838, `historyOf` :903)
- Test: `FE/src/pages/admin/AdminAIPage.test.tsx` (khối "tab Hồ sơ gợi ý", :301), `FE/src/shared/api/mock/ai.mock.test.ts` (:476, :497, :1272)

**Interfaces:**
- Consumes: JSON `sex`, `neutered` (Task 3), chuỗi lý do (Global Constraints).

- [ ] **Step 1: Viết test (đỏ):**
  - `AdminAIPage.test.tsx`: `"lưu giới tính và triệt sản: tóm tắt hiện 'Cái · Đã triệt sản'"`. Chọn "Cái" ở select giới tính, "Đã triệt sản" ở select triệt sản, lưu → hàng có `/Cái · Đã triệt sản/`.
  - `ai.mock.test.ts`, khối #13: `"sex ngoài MALE/FEMALE bị từ chối đúng như BE"` (mã + status khớp ca `"HAMSTER"` ở `ItemProfileIT:268`); `"chỉ neutered=false vẫn là hồ sơ, không bị xóa"`.
  - `ai.mock.test.ts`, engine: `"attributeFit: giới tính/triệt sản lệch thì loại; thú UNKNOWN/null thì không xét"`; `"historyOf: mua sản phẩm hồ sơ CAT không cộng 'cùng danh mục' cho chó"`. Ca `"ví dụ tính tay 07 §7.3"` (:1272) giữ nguyên.

- [ ] **Step 2: Chạy, thấy đỏ**, từ `FE/`: `npx vitest run src/pages/admin/AdminAIPage.test.tsx src/shared/api/mock/ai.mock.test.ts --maxWorkers=2` → FAIL ở ca mới.

- [ ] **Step 3: Cài.** Select giới tính: `<option value="">Mọi giới tính</option>` + `PROFILE_SEX`; select triệt sản: `""` = "Không xét", `"true"` = "Đã triệt sản", `"false"` = "Chưa triệt sản"; `bodyOf` gửi `null` khi trống, boolean thật khi chọn. Mock và engine mock lặp đúng luật BE (Task 2, Task 4); `empty` kiểm `=== null`.

- [ ] **Step 4: Chạy lại** Step 2 + `npx vitest run src/pages/recommend/RecommendPage.test.tsx --maxWorkers=2` → PASS; `npx tsc --noEmit` → 0 lỗi; `npm run lint` → 0 cảnh báo. Quét emoji trên file FE đã sửa: `grep -nP "[\x{1F300}-\x{1FAFF}\x{2600}-\x{27BF}]" <các file>` → rỗng.

### Task 6: Kiểm toàn lát, đột biến, docs, script commit

**Files:**
- Create: `docs/adr/0165-ai-reco-sex-neutered-species-purchases.md` (mẫu ADR-0164: `# ADR-0165: …`, `- **Trạng thái:** Proposed (…)`, `- **Liên quan:**`, `- **Triển khai:**`, `## Bối cảnh`, `## Quyết định` dạng bảng `| # | Quyết định | Lý do |`, `## Hệ quả`, bảng đột biến)
- Modify: `docs/adr/INDEX.md` (hàng 0165 sau hàng 0164, :186); `docs/adr/0133-ai-recommendations-t78.md` (dòng đầu: "Bị thay một phần bởi ADR-0165: D3, D4 giả định 4, D7, D8")
- Modify: `docs/07-ai-subsystem.md`: BR-AI-20 (:139) thêm giới tính / triệt sản; BR-AI-23 (:142) khóa cache thêm hai trường; §7.2 (:349–353); §7.3 định nghĩa A (:357–361) và hàng "cùng danh mục" của bảng H (:364–376); §8 bảng `ai_item_profiles` (:470–488) thêm 2 hàng
- Modify: `docs/architecture/system-overview.md` (§3.2 mục ai, §4b hàng V69); `CLAUDE.md` (số kế tiếp: Flyway V70, ADR 0166); `docs/time.md` (hàng T95 sau T94, ~:215)
- Create: `D:/Do-an/.c2-tmp/final2/s1-reco-commit.sh`

- [ ] **Step 1: Kiểm toàn bộ**, từ `BE/`:
  - `mvn test` (cả unit) → `BUILD SUCCESS`, 0 đỏ.
  - `mvn verify -Dit.test='com/petcare/module/ai/**/*IT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → 0 đỏ.
  - `mvn verify -Dit.test='AiSchemaIT,SchemaMigrationIT,OpenApiContractParityIT,CatalogAiReadIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → 0 đỏ.
  - FE: Task 5 Step 4 chạy **hai lần** → cả hai xanh.

- [ ] **Step 2: Đột biến.** Quy trình (không có script trong repo): (1) chép `BE/` (đã build xanh) sang `D:/Do-an/.c2-tmp/mut-s1/`; (2) mỗi lần một đột biến; ca unit thì `javac` riêng lớp bị đột biến với classpath lấy từ `target/surefire-reports/TEST-*.xml` (thuộc tính `surefire.test.class.path`) rồi chạy JUnit Platform Launcher cho lớp test; ca IT thì `mvn verify -Dit.test=<IT>` trong bản sao; (3) hoàn tác rồi làm đột biến kế tiếp. FE: sửa tạm mock, chạy Vitest file tương ứng, hoàn tác. Mọi đột biến phải làm đỏ đúng test dự kiến:

| # | Đột biến | Test phải đỏ |
|---|---|---|
| M1 | `RecoAttributes`: giới tính lệch thì `matched++` thay vì loại | `sexMismatchExcludesTheItem` |
| M2 | Triệt sản lệch không loại | `neuteredMismatchExcludesTheItemBothWays` |
| M3 | `Sex.UNKNOWN` được coi là đánh giá được | `unknownSexOrNeuteredOfThePetLeavesThoseCriteriaUnevaluated` |
| M4 | `isNeutered == null` coi như `false` | như M3 |
| M5 | `ProfileCriteria.isEmpty()` bỏ qua `neutered` | `aBodyWithOnlyNeuteredFalseIsAProfileNotAnEmptyBody` |
| M6 | `sameAs()` bỏ qua `sex` | `changingOnlySexIsARealWriteWithAudit` |
| M7 | `AiItemProfile.apply()` không gán `neutered` | `sexAndNeuteredRoundTripThroughPutAndList` (IT) |
| M8 | `boughtCategories` không lọc theo loài | `aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus` |
| M9 | Chỉ nạp hồ sơ cho id ứng viên (quên `purchases.keySet()`) | như M8 (stub chặt) + `aCatFoodPurchaseDoesNotBoostDogFoodOfTheSameCategory` (IT) |
| M10 | `trace()` thiếu `isNeutered` | `changingSexOrNeuteredChangesTheCacheKey` + `changingNeuteredChangesTheListEvenWhileTheCacheIsWarm` (IT) |
| M11 | Mock `attributeFit` bỏ qua triệt sản | ca engine `attributeFit` mới |
| M12 | Mock `empty` kiểm truthy `neutered` | `"chỉ neutered=false vẫn là hồ sơ, không bị xóa"` |

  Ghi bảng (cột "Test đỏ đầu tiên" theo kết quả thật) vào ADR-0165. Đột biến nào sống: thêm hoặc sửa test, chạy lại.

- [ ] **Step 3: Docs + ADR** theo danh sách Files. ADR-0165 ghi: quyết định "lệch thì loại" và lý do; chuỗi lý do và thứ tự; `neutered=false` là giá trị; lọc "cùng danh mục" theo loài thay giả định 4 của ADR-0133; `trace()` thêm hai trường (D7).

- [ ] **Step 4: Script commit** `D:/Do-an/.c2-tmp/final2/s1-reco-commit.sh`: `cd /d/Do-an/Pet-care-new`, liệt kê **đúng** file của lát (code, test, migration, docs, hợp đồng sinh ra, ADR, plan và spec nếu chưa commit), `git add -- <files>` rồi `git commit -m "feat(ai): S1 gợi ý theo giới tính, triệt sản; cùng danh mục theo loài (T95, V69, ADR-0165)" -- <files>`. Không `Co-Authored-By`. Không để file nào staged sau khi viết script; báo Hiến chạy.
