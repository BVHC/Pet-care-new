# S3 — Dị ứng + bộ lọc an toàn (T95) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:subagent-driven-development hoặc superpowers:executing-plans, làm từng task. Bước dùng checkbox (`- [ ]`). Chạy **tuần tự**: máy ít RAM, không chạy hai Maven song song. **Không commit, không `git add`**: mỗi task kết thúc khi test của nó xanh; controller tự lo điểm dừng và commit.

**Goal:** thú có dị ứng đã khai thì UC92 ẩn mọi sản phẩm có thành phần trùng dị nguyên hoặc chưa rõ thành phần, theo đúng thứ tự spec §0.3. Phản hồi kèm `safetyNotes` có mã, số lượng và câu dựng sẵn. "Cùng danh mục" chỉ tính đơn mua đúng loài.

**Architecture:**
- `customer`: enum `Allergen` ở `customer/api` là từ vựng duy nhất. Bảng `pet_allergies` (PART của Pet, xóa mềm). customer-v1 #22 / #23. `PetQueryApi.findAllergens`.
- `ai`: `ai_item_profiles` thêm 3 cột thành phần. `RecoSafetyFilter` là lớp thuần, chạy trên ứng viên PRODUCT trước `RecoAttributes`. `RecommendationService` đưa dị nguyên vào `trace()`, cất `safetyNotes` trong `Ranked` và nạp hồ sơ cho cả hàng đã mua.
- FE: thêm loại dữ liệu, mock và 3 điểm UI.

**Tech Stack:** Java 21, Spring Boot 3.5, PostgreSQL 17 + Flyway, JUnit 5 + Mockito + Testcontainers; React 18 + TS, React Query, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-02-ai-personalized-recommendation-design.md`. §0 là ràng buộc: phạm vi, ma trận §0.1 hàng 1 và 3, ranh giới §0.2, thứ tự §0.3. §5 S3 và §11.1 bị §0.3 thay. Lộ trình: `docs/superpowers/plans/2026-12-03-ai-reco-v2-roadmap.md` mục S3. Task 4 của `…-s1-tin-hieu-san-co.md` được gộp vào Task 6, bỏ phần giới tính / triệt sản.

**Nơi làm:** mọi đường dẫn tương đối tính từ `D:/Do-an/wt-ai-reco` (nhánh `feat/ai-reco-v2`). Lệnh Maven chạy từ `BE/`, npm từ `FE/`, bộ sinh hợp đồng từ gốc worktree.

## Đính chính so với lộ trình và bản giao việc (đã kiểm trên code)

1. **`pet_allergies` có thêm `updated_at`.** Lý do: `SchemaMigrationIT.commonTimestampColumnsMatchTableKind` đòi `created_at` + `updated_at` ở mọi bảng không phải LOG. Bảng không vào được `LOG_TABLES` (12), vì xóa mềm là UPDATE. Bảng là PART, entity kế thừa `TimestampedEntity`.
2. **Ghim "FK → accounts" đổi 69 → 71** (`SchemaMigrationIT.everyForeignKeyToAccountsHasUsableIndex`, khoảng :805–810). Cần index `(recorded_by)` và `(removed_by) WHERE removed_by IS NOT NULL`. Thêm index thường `(pet_id)`: index unique một phần không dùng được cho kiểm FK khi xóa cứng thú.
3. **Stub `findByProductIdIn` của `RecommendationServiceTest` đã chặt sẵn** (:169–170, chỉ trả id được hỏi). Bước "siết stub" của plan S1 không còn việc; Task 6 chỉ dựa vào stub đó.
4. **`PetLifecycleService.deletePet` (:114–125, BR-KH-06) xóa cứng thú sau `weights.deleteByPet`.** Thú có dị ứng sẽ ăn 409 do FK RESTRICT, nên phải thêm `allergies.deleteByPet(petId)`. `PetFixtures.cleanup` (:166) và `AiReadFixtures` xóa ở chế độ `replica` (FK tắt), nên phải tự xóa `pet_allergies` trước `pets`; nếu không, dòng mồ côi nằm lại mà không ai biết.
5. **`JdbcPetCustomerModule implements PetQueryApi`** (`BE/src/test/java/com/petcare/module/appointment/JdbcPetCustomerModule.java:67–74`) gãy khi thêm method trừu tượng. Thêm `findAllergens` ném `UnsupportedOperationException("findAllergens")`. `mock(PetQueryApi.class)` tự trả `Set` rỗng.
6. **`RecommendationCache.Ranked` phải mang `safetyNotes`.** Nếu không, lượt trúng cache mất ghi chú.
7. **Parity so `description` và mô tả lỗi** (`operationMetadataMatchesContract` :150, `responseCodesAndErrorDescriptionsMatchContract` :184). Vì vậy **không sửa** chuỗi rules của op #4 / #13 trong `m_ai.py`: BR-AI-36 chỉ ghi ở mô tả schema. `@Operation` và `@ApiErrorDoc` của #22 / #23 chép nguyên văn từ yaml vừa sinh.
8. **Không audit khai dị ứng.** Module customer chỉ audit chuyển chủ (`PetLifecycleService:161`); cân nặng cũng không audit. Dấu vết đã có ở `recorded_by`, `removed_by`, `created_at`, `removed_at`.
9. Trùng dị nguyên ở #23 trả `VALIDATION_FAILED` qua `@AssertTrue` (Global Constraints). `ItemProfile` mới có 3 trường tùy chọn (Global Constraints). `SafetyNote.params` (Map) khớp parity vì `shape()` coi cả `object` của bộ sinh lẫn Map của springdoc là `leaf`; leaf cần `example` (:255). `ConfigKey` vẫn 85, `LOG_TABLES` vẫn 12.

## Global Constraints

- Mọi dòng "Global Constraints" và "Bước 0" của lộ trình áp dụng, **trừ dòng script commit**: lát này không commit, không `git add`.
- **Số của lát:** T95 · Flyway `V69__pet_allergies_and_item_ingredients.sql` · ADR-0165 · BR-KH-15 · BR-AI-36 · I-13 (07 §11) · 06 §6b #27.
- **Số ghim:** parity 248 → **250**; `ERD_TABLES` 81 → **82**; FK → accounts 69 → **71**. Sau lát: Flyway kế tiếp **V70**, ADR kế tiếp **0166**.
- **`Allergen`** (thứ tự = thứ tự hiển thị và thứ tự sắp xếp), nhãn nguyên văn: `CHICKEN` "Gà", `BEEF` "Bò", `PORK` "Heo", `FISH` "Cá", `LAMB` "Cừu", `DAIRY` "Sữa", `EGG` "Trứng", `WHEAT` "Lúa mì", `CORN` "Ngô", `SOY` "Đậu nành". BE: `enum Allergen { CHICKEN("Gà"), …; public String label() }`. FE: `ALLERGENS` + `ALLERGEN_LABEL` cùng thứ tự.
- **Bộ lọc (spec §0.3, nguyên văn thứ tự):** áp khi thú có ≥ 1 dị nguyên đang hiệu lực. Với mỗi ứng viên PRODUCT:
  1. Nhãn thành phần giao dị nguyên của thú thì `HIDE_ALLERGEN`, **kể cả khi `edible = false`**.
  2. Ngược lại, nếu không phải `edible = false` và không phải `ingredientsVerified = true` thì `HIDE_UNKNOWN`.
  3. Ngược lại thì `SHOW`.
  - Không có hồ sơ = `edible` null, chưa xác minh, không nhãn, nên bị `HIDE_UNKNOWN`.
- **Phạm vi (quyết định của lát, spec im lặng):**
  - Đầu vào của bộ lọc là `productCandidates`: GOODS không kê đơn, đang kinh doanh, còn tồn (BR-AI-19). Bộ lọc chạy **trước** `RecoAttributes.evaluate`, đúng chữ "lọc trước khi chấm điểm" (§0.1). Vì vậy số đếm gồm cả mục mà hồ sơ cũng sẽ loại.
  - `c_max` lấy trên toàn bộ `productCandidates` trước khi lọc (giả định 1 của ADR-0133 giữ nguyên).
  - Mỗi mục ẩn đếm đúng một lần, theo luật đầu tiên ẩn nó, nên Σ`count` = số ứng viên − số còn lại. Số đếm không phụ thuộc `limit`.
  - Dịch vụ GROOMING / BOARDING không bao giờ bị lọc.
  - `safetyNotes` chỉ có khi phản hồi gồm nhóm PRODUCT (`group` null hoặc `PRODUCT`); nhóm khác trả `[]`.
- **`SafetyNote(SafetyNoteCode code, int count, Map<String,String> params, String text)`.** Thứ tự ghi chú: `ALLERGEN_MATCH` rồi `INGREDIENTS_UNKNOWN`, mỗi mã chỉ có khi `count > 0`. Thú không khai dị ứng thì chỉ có `NO_ALLERGY_DECLARED`. Thú có dị ứng mà không ẩn gì thì `[]`. Câu nguyên văn (BE và mock dựng giống hệt):
  - `ALLERGEN_MATCH`: `params = {"allergens": <nhãn các dị nguyên đã khai có khớp ≥ 1 mục ẩn, theo thứ tự enum, nối ", ">}`; `text = "Đã ẩn " + count + " sản phẩm có thành phần trùng dị ứng đã khai báo: " + params.allergens` (ví dụ: "Đã ẩn 2 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà, Cá").
  - `INGREDIENTS_UNKNOWN`: `params = {}`; `text = "Đã ẩn " + count + " sản phẩm chưa có thông tin thành phần"`.
  - `NO_ALLERGY_DECLARED`: `count = 0`, `params = {}`; `text = "Chưa có dị ứng nào được khai báo cho thú cưng này"`.
  - **Không câu nào, không màn hình nào có chữ "an toàn"** (spec §0.2).
- **Hồ sơ item "rỗng"** = mọi trường cũ rỗng **và** `edible == null` **và** `!ingredientsVerified` **và** `ingredientTags` rỗng. `false` là một giá trị: `isEmpty`, `sameAs`, audit `snapshot`, mock `empty` kiểm `null` / `false` tường minh, không kiểm truthy. 3 trường mới **tùy chọn** trong thân PUT (null → `null` / `false` / `[]`), nên body cũ và form FE cũ vẫn chạy (spec §4 nguyên tắc 4). `ingredientTags` chuẩn hóa: bỏ trùng, sắp theo thứ tự enum. Dịch vụ có thông tin thành phần trả 400 `VALIDATION_FAILED` ("Thông tin thành phần chỉ dành cho sản phẩm"), kiểm sau BR-AI-18.
- **#23 `PUT /pets/{petId}/allergies`:** thay cả tập. Dòng bỏ đi bị xóa mềm (`removed_at`, `removed_by`). Đổi ghi chú = xóa mềm dòng cũ rồi thêm dòng mới. Xóa mềm phải **flush trước** khi chèn: chèn IDENTITY chạy ngay, unique một phần sẽ nổ. Ghi chú `strip()`, rỗng thành null.
  - Trùng dị nguyên = 400 `VALIDATION_FAILED`, bằng `@Schema(hidden = true) @AssertTrue` theo mẫu `inventory/dto/AdjustmentLineRequest.isNonZero`, nên chạy trước 403. BR-KH-15 ghi luật, nhưng lỗi này không mang mã `BR-…`. Method **an toàn với null**: danh sách null, phần tử null hay `allergen` null đều trả `true`, để `@NotNull` báo lỗi thay vì NPE → 500.
  - Thứ tự lỗi: 401 → 400 Bean Validation (trùng, > 10 mục, ghi chú > 200; mã lạ là `MALFORMED_REQUEST`) → 403 vai trò → 400 BR-TK-19 → 404 (không có / của người khác) → 400 BR-KH-05 → ghi.
  - Thứ tự khóa: `pets FOR NO KEY UPDATE → pet_allergies`, theo mẫu `PetWeightService.addOwnerWeight`.
- **FE không được gửi PUT trước khi đọc xong danh sách hiện có.** Picker và nút lưu bị khóa tới khi `usePetAllergies` có `data`; "đã đổi" so với danh sách đã đọc. Nếu không, lưu sớm sẽ xóa mềm mọi dị ứng cũ.
- **Vai trò:** #22 = `OWNER_OR_CLINIC_STAFF` (như GET `/pets/{petId}`). #23 = `hasAnyRole('CUSTOMER','VET')`.
- Máy ít RAM: IT chạy theo nhóm, không `mvn clean verify`; Vitest `--maxWorkers=2`. UI: lucide-react, không emoji, chỉ 1280 px. Không ghi DB 5433.

## Review Focus

1. **Ứng viên không có dòng hồ sơ lọt qua với thú dị ứng.** Test: Task 5 `aProductWithoutAProfileIsHiddenAsUnknownIngredients` + ca "không hồ sơ" trong vét cạn (BE và Vitest, Task 8).
2. **Cache ấm:** khai dị ứng thì mục ẩn; bỏ dị ứng thì mục quay lại; ghi chú còn sau lượt trúng cache. Test: Task 6 `declaringAnAllergyChangesTheCacheKey`, `safetyNotesSurviveACacheHit`, IT `removingTheAllergyBringsTheProductBackEvenWhileTheCacheIsWarm`.
3. **Ẩn mục giữ `c_max` làm đổi P / điểm của mục khác.** Test: Task 6 `hidingAProductDoesNotRescaleThePopularityOfTheOthers`.
4. **Xóa thú mới (BR-KH-06) có dị ứng thì 409, hoặc để lại dòng.** Test: Task 2 `PetLifecycleIT.ownerAndReceptionistDeleteAFreshPetAndItsOwnWeights` mở rộng.
5. **PUT chỉ có `edible=false` bị coi là thân rỗng và xóa hồ sơ; body cũ thiếu trường mới bị từ chối.** Test: Task 4 `aBodyWithOnlyEdibleFalseIsAProfileNotAnEmptyBody`, IT `anOldClientBodyWithoutTheIngredientFieldsStillSaves`.

---

### Task 0: Bước 0

- [ ] **Step 1: Số và index.**
  - `git status --short` không có file sắp sửa; `git diff --cached --name-only` rỗng.
  - `git fetch origin && git log --oneline -3 origin/dev`.
  - Với mỗi `B` trong `origin/dev origin/dung origin/manh`, các lệnh sau phải **rỗng**:
    - `git ls-tree -r --name-only $B BE/src/main/resources/db/migration | grep V69__`
    - `git ls-tree -r --name-only $B docs/adr | grep 0165`
    - `git grep -n -e "BR-KH-15" -e "BR-AI-36" -e "| T95 |" $B -- docs ':!docs/superpowers'` (spec và lộ trình đã nhắc các số này)
  - Bị chiếm thì lấy số trống kế tiếp và sửa plan trước khi làm.
- [ ] **Step 2: Số ghim khớp cột "trước".**
  - `grep -n "hasSize(248)" BE/src/test/java/com/petcare/OpenApiContractParityIT.java` → 1 dòng (:146).
  - `grep -n -e "hasSize(81)" -e "hasSize(69)" BE/src/test/java/com/petcare/SchemaMigrationIT.java` → 2 dòng.
- [ ] **Step 3: Bộ ca vàng.** `docs/testcases/reco-golden-set.md` phải có nháp (spec §0.1 hàng 5: soạn trước khi cài S3). Chưa có thì báo controller; plan này không soạn.
- [ ] **Step 4: Docker.** `docker info` lỗi thì chạy `"/c/Program Files/Docker/Docker/Docker Desktop.exe"`, rồi chờ tới khi `docker info` chạy được. RAM chật thì `docker compose stop prometheus grafana`.
- [ ] **Step 5: Nền xanh**, từ `BE/`: `mvn test -Dtest='RecoAttributesTest,ItemProfileServiceTest,RecommendationServiceTest,PetWeightServiceTest'` → `BUILD SUCCESS`.
- [ ] **Step 6: FE**, một lần, từ `FE/`: `npm ci` → thoát 0.

### Task 1: V69, `Allergen`, ghim schema

**Files:**
- Create: `BE/src/main/resources/db/migration/V69__pet_allergies_and_item_ingredients.sql`. Header theo mẫu V68: khối `-- ====` và dòng `-- V69 — … (docs/adr/0165-ai-reco-allergy-safety-filter.md)`.
- Create: `BE/src/main/java/com/petcare/module/customer/api/Allergen.java`
- Modify: `BE/src/test/java/com/petcare/SchemaMigrationIT.java`:
  - javadoc `ERD_TABLES` :38–45 (thêm "+ 1 bảng dị ứng V69 = 82"); `ERD_TABLES` :46–58 thêm `"pet_allergies"`; `hasSize(82)` :331.
  - danh sách version :228 thêm `"69"` trước `"9000"`.
  - `hasSize(71)` + câu chú thích "V69: + pet_allergies.recorded_by, removed_by" :805–810.
- Modify: `BE/src/test/java/com/petcare/AiSchemaIT.java` (sau ca P5 :366–385).

**Interfaces:**
- Produces: bảng `pet_allergies(id, pet_id, allergen, note, recorded_by, removed_at, removed_by, created_at, updated_at)`. Cột `ai_item_profiles.edible BOOLEAN`, `ingredients_verified BOOLEAN NOT NULL DEFAULT false`, `ingredient_tags VARCHAR(30)[] NOT NULL DEFAULT '{}'`. Enum `Allergen`.

- [ ] **Step 1: Test schema (đỏ).**
  - `SchemaMigrationIT`: thêm helper `insertAllergy(long pet, String allergen, long by)` (raw INSERT, như helper `pet(customer)` :941) và ca:
```java
@Test
void petAllergiesKeepOneActiveRowPerAllergenAndCheckTheCode() {
    long staff = staffAccount();
    long pet = pet(counterCustomer());
    insertAllergy(pet, "CHICKEN", staff);
    assertThatThrownBy(() -> insertAllergy(pet, "CHICKEN", staff)).hasMessageContaining("ux_pet_allergies_active");
    jdbc.update("UPDATE pet_allergies SET removed_at = now(), removed_by = ? WHERE pet_id = ?", staff, pet);
    insertAllergy(pet, "CHICKEN", staff); // đã xóa mềm thì khai lại được
    assertThatThrownBy(() -> insertAllergy(pet, "FEATHER", staff)).hasMessageContaining("ck_pet_allergies_allergen");
}
```
  - `AiSchemaIT`, dùng `service()` / `product()` sẵn có:
```java
@Test
void itemIngredientTagsAreASubsetOfTheAllergensAndDefaultToEmpty() {
    long product = product();
    jdbc.update("INSERT INTO ai_item_profiles (product_id) VALUES (?)", product);
    assertThat(jdbc.queryForMap("SELECT edible, ingredients_verified, cardinality(ingredient_tags) AS n "
            + "FROM ai_item_profiles WHERE product_id = ?", product))
            .containsEntry("edible", null).containsEntry("ingredients_verified", false).containsEntry("n", 0);
    assertThatThrownBy(() -> jdbc.update("INSERT INTO ai_item_profiles (product_id, ingredient_tags) "
            + "VALUES (?, ARRAY['CHICKEN','FEATHER'])", product())).hasMessageContaining("ck_ai_item_profiles_ingredient_tags");
    assertThatThrownBy(() -> jdbc.update("INSERT INTO ai_item_profiles (product_id, ingredient_tags) VALUES (?, NULL)",
            product())).hasMessageContaining("ingredient_tags");
}
```
- [ ] **Step 2: Chạy, thấy đỏ:** `mvn verify -Dit.test='AiSchemaIT,SchemaMigrationIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL (bảng / cột chưa có, version 69 thiếu, 81 ≠ 82).
- [ ] **Step 3: Viết V69.**
  - `pet_allergies`:
    - `id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`
    - `pet_id BIGINT NOT NULL REFERENCES pets (id) ON DELETE RESTRICT`
    - `allergen VARCHAR(30) NOT NULL`, `note VARCHAR(200)`
    - `recorded_by BIGINT NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT`
    - `removed_at TIMESTAMPTZ`, `removed_by BIGINT REFERENCES accounts (id) ON DELETE RESTRICT`
    - `created_at` / `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - Ràng buộc và index của `pet_allergies`:
    - `CONSTRAINT ck_pet_allergies_allergen CHECK (allergen IN ('CHICKEN','BEEF','PORK','FISH','LAMB','DAIRY','EGG','WHEAT','CORN','SOY'))`
    - `CONSTRAINT ck_pet_allergies_removed CHECK ((removed_at IS NULL) = (removed_by IS NULL))`
    - `CREATE UNIQUE INDEX ux_pet_allergies_active ON pet_allergies (pet_id, allergen) WHERE removed_at IS NULL`
    - `ix_pet_allergies_pet_id (pet_id)`, `ix_pet_allergies_recorded_by (recorded_by)`, `ix_pet_allergies_removed_by (removed_by) WHERE removed_by IS NOT NULL`
  - `ai_item_profiles`: ba `ADD COLUMN` như ở Interfaces, kèm `CONSTRAINT ck_ai_item_profiles_ingredient_tags CHECK (ingredient_tags <@ ARRAY['CHICKEN','BEEF','PORK','FISH','LAMB','DAIRY','EGG','WHEAT','CORN','SOY']::varchar(30)[])`. Hiển thị là `<@`, không phải `= ANY (ARRAY[`, nên `enumCheckColumnsAreVarchar30` bỏ qua; CHECK chỉ dùng ASCII. Cột mặc định "chưa biết", không backfill (spec §11.1).
  - `Allergen.java`: 10 hằng + nhãn như Global Constraints.
- [ ] **Step 4: Chạy lại** lệnh Step 2 → PASS (cả `createsExactlyTheErdTables`, `commonTimestampColumnsMatchTableKind`, `everyForeignKeyToAccountsHasUsableIndex`, `enumCheckColumnsAreVarchar30`).

### Task 2: Dị ứng ở module customer (dữ liệu, `findAllergens`, xóa thú)

**Files:**
- Create: `BE/src/main/java/com/petcare/module/customer/entity/PetAllergy.java`, `…/customer/repository/PetAllergyRepository.java`, `…/customer/service/PetAllergyService.java`, `…/customer/dto/PetAllergyResponse.java`, `…/customer/dto/PetAllergyInput.java`, `…/customer/dto/UpdatePetAllergiesRequest.java`
- Modify: `…/customer/api/PetQueryApi.java` (sau :68), `…/customer/service/PetQueryService.java`, `…/customer/service/PetLifecycleService.java:122`, `…/customer/mapper/PetMapper.java` (`toAllergyResponse`, `toAllergyResponses`)
- Modify (test): `BE/src/test/java/com/petcare/module/appointment/JdbcPetCustomerModule.java:67–74`, `…/module/customer/PetFixtures.java:166`, `…/module/AiReadFixtures.java` (helper `allergy`), `BE/src/test/java/com/petcare/module/customer/service/PetLifecycleServiceTest.java` (:62, :70, :171–176, :185; xem Step 4)
- Test: create `BE/src/test/java/com/petcare/module/customer/service/PetAllergyServiceTest.java`; modify `…/module/customer/PetLifecycleIT.java:285`, `…/module/customer/PetAiReadIT.java`

**Interfaces:**
- Produces:
  - `Set<Allergen> PetQueryApi.findAllergens(Long petId)`: dòng `removed_at IS NULL`; thú không có thì tập rỗng; đọc không khóa; `@Transactional(readOnly = true)`.
  - `PetAllergy`:
    - `static PetAllergy declare(Long petId, Allergen allergen, String note, Long actor)`
    - `void remove(Long actor, Instant at)`
    - `@Getter` ở cấp lớp (như `AiItemProfile`) thay cho 3 getter lẻ; gồm `getRemovedAt()` và `getRemovedBy()` mà `PetAllergyServiceTest` đọc trên dòng bị bắt
  - `PetAllergyRepository`:
    - `List<PetAllergy> findByPetIdAndRemovedAtIsNull(Long petId)`
    - `@Modifying(flushAutomatically = true) @Query(native "DELETE FROM pet_allergies WHERE pet_id = :petId") int deleteByPet(Long petId)`
  - `PetAllergyService`:
    - `@Transactional(readOnly = true) List<PetAllergyResponse> list(Long petId)`
    - `@Transactional List<PetAllergyResponse> replace(Long petId, UpdatePetAllergiesRequest request)`
    - Cả hai sắp theo `Allergen.ordinal()`, sắp trong Java vì cột là chuỗi.
  - DTO:
    - `record PetAllergyResponse(Allergen allergen, String note, Instant recordedAt)`: không có `removedAt` / `removedBy`; hai trường đó chỉ ở entity (test kiểm trên entity qua `@Getter`, không qua response), khớp schema `PetAllergy` của hợp đồng (Task 3)
    - `record PetAllergyInput(@NotNull Allergen allergen, @Size(max = 200) String note)`
    - `record UpdatePetAllergiesRequest(@NotNull @Size(max = 10) List<@NotNull @Valid PetAllergyInput> allergies)` + `@Schema(hidden = true) @AssertTrue(message = "Mỗi dị nguyên chỉ khai một lần") public boolean isEachAllergenOnce()`
    - Mọi constraint có `message` tiếng Việt; mọi trường có `@Schema(description, example)`.
  - `PetMapper` (`unmappedTargetPolicy = ERROR`, mẫu `toWeightResponse` / `toWeightResponses`):
    - `@Mapping(target = "recordedAt", source = "createdAt") PetAllergyResponse toAllergyResponse(PetAllergy allergy)`; `allergen` và `note` ánh xạ theo tên
    - `List<PetAllergyResponse> toAllergyResponses(List<PetAllergy> allergies)` (MapStruct dùng phương thức phần tử ở trên)
  - `AiReadFixtures`:
    - `pet(...)` (:52, :65) đăng ký thêm cleanup `DELETE FROM pet_allergies WHERE pet_id = ?` ngay sau khi chèn. Thứ tự đảo nên nó chạy trước khi xóa thú, kể cả với dòng tạo qua HTTP (Task 6).
    - `allergy(long petId, String allergen, long recordedBy, boolean removed)` dựa trên `insert("pet_allergies", …)` (replica, dọn theo id). `removed` thì đặt **cả** `removed_at` lẫn `removed_by` (CHECK `ck_pet_allergies_removed`). `recordedBy` dùng `AiReadFixtures.next()` được, vì FK tắt.

- [ ] **Step 1: Test unit (đỏ)** `PetAllergyServiceTest`. Mock `PetRepository`, `PetAllergyRepository`, `PetAccess` (cùng package), `PetMapper`; `MutableClock`.
  - `replaceSoftDeletesRemovedRowsFlushesThemThenInsertsAddedOnes`
    - Đang có: CHICKEN, FISH. PUT: FISH, BEEF.
    - `InOrder`: `access.viewer()` → `pets.findByIdForUpdate(PET)` → `allergies.saveAllAndFlush([CHICKEN đã remove])` → `allergies.saveAllAndFlush([BEEF])`.
    - Dòng CHICKEN (entity bắt được) có `getRemovedAt() == clock.instant()` và `getRemovedBy() == ACTOR`; FISH không bị đụng.
  - `changingOnlyTheNoteIsARemoveThenAnInsert`: FISH("cũ") → FISH("mới"). Hai lần `saveAllAndFlush` theo thứ tự trên.
  - `anIdenticalSetWritesNothing`: không gọi `saveAllAndFlush`.
  - `blankNoteIsStoredAsNull`: ghi chú `"  "` → `declare(…, null, …)`.
  - `deceasedPetIsRejectedWithBrKh05AndNothingIsWritten`: thú mất → `BusinessRuleViolationException` chứa `BR-KH-05`; không gọi `saveAllAndFlush`.
  - `aForeignPetIsNotFoundForACustomerAndNothingIsWritten`: `requireVisible` ném → không ghi.
- [ ] **Step 2: Test IT (đỏ).**
  - `PetAiReadIT`, ca `allergensAreTheActiveRowsOnly`: CHICKEN đang hiệu lực, FISH đã xóa mềm → `pets.findAllergens(pet)` = `Set.of(Allergen.CHICKEN)`. `findAllergens(AiReadFixtures.next())` rỗng.
  - `PetLifecycleIT.ownerAndReceptionistDeleteAFreshPetAndItsOwnWeights` (:285):
    - Thêm `fx.allergy(first, "CHICKEN", account, false)` và `fx.allergy(first, "EGG", account, true)`; helper `PetFixtures.allergy` theo mẫu `fx.weight`.
    - Vẫn 204.
    - `SELECT count(*) FROM pet_allergies WHERE pet_id = ?` → 0.
- [ ] **Step 3: Chạy, thấy đỏ:**
  - `mvn test -Dtest=PetAllergyServiceTest` → FAIL biên dịch.
  - `mvn verify -Dit.test='PetAiReadIT,PetLifecycleIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL.
- [ ] **Step 4: Cài.**
  - `replace` theo thứ tự ở Global Constraints. Khóa bằng `pets.findByIdForUpdate`, rồi `access.requireVisible`, rồi `pet.requireAlive()`, rồi `clock.instant()`.
  - Diff theo cặp (allergen, note đã chuẩn hóa). Thứ tự ghi: `saveAllAndFlush(removed)` trước, `saveAllAndFlush(added)` sau.
  - `list`: `viewer()` → `findById` → `requireVisible`, như `PetWeightService.listWeights`.
  - `deletePet`: `allergies.deleteByPet(petId)` ngay sau `weights.deleteByPet`.
  - `PetFixtures.cleanup`: `DELETE FROM pet_allergies WHERE pet_id IN (petsOf)` trước dòng :167.
  - `JdbcPetCustomerModule`: thêm `findAllergens` ném `UnsupportedOperationException`.
  - `PetLifecycleServiceTest` gãy biên dịch khi `PetLifecycleService` (constructor tường minh :63) có thêm tham số `PetAllergyRepository allergies`, đặt ngay sau `weights`. Sửa: khai `private final PetAllergyRepository allergies = mock(PetAllergyRepository.class);` cạnh `weights` (:62) và import; truyền `allergies` ngay sau `weights` trong `new PetLifecycleService(...)` (:70). Ở `deleteRemovesWeightsThenThePet` (:167–177) đổi `inOrder(pets, views, weights)` (:171) thành `inOrder(pets, views, weights, allergies)` và chèn `order.verify(allergies).deleteByPet(1L);` ngay sau dòng `weights` (:174). Ở `deleteIsRefusedWhenThereIsAnyTransaction` (:179–187) chèn `verify(allergies, never()).deleteByPet(any());` ngay sau dòng `weights` (:185), cho nhánh xóa bị từ chối. Chạy `mvn test -Dtest=PetLifecycleServiceTest` → PASS.
- [ ] **Step 5: Chạy lại** Step 3 → PASS; thêm `mvn test-compile` → PASS (bắt chỗ cài thay `PetQueryApi`).

### Task 3: customer-v1 #22 / #23 (HTTP, hợp đồng, parity)

**Files:**
- Modify: `BE/src/main/java/com/petcare/module/customer/controller/PetController.java`. Thêm hằng `OWNER_OR_VET = "hasAnyRole('CUSTOMER','VET')"`, inject `PetAllergyService`, thêm 2 handler sau #21 (:210). `grep -rn "new PetController(" BE/src` rỗng, nên đổi constructor không gãy test nào.
- Modify: `docs/api/generator/m_customer.py`:
  - `sources` (:5) thêm `BR-KH-15` và `pet_allergies`.
  - schema `Allergen`, `PetAllergy`, `PetAllergyInput`, `UpdatePetAllergiesRequest` sau `AddWeightRequest` (:118).
  - 2 `m.op` cuối file.
- Modify: `BE/src/test/java/com/petcare/OpenApiContractParityIT.java:144–146`: dòng chú thích "+ 2 customer #22–23 (GET / PUT /pets/{petId}/allergies, T95, docs/adr/0165)" và `hasSize(250)`.
- Test: create `BE/src/test/java/com/petcare/module/customer/PetAllergyIT.java` (`extends CustomerMeItSupport`, `PetFixtures`, như `PetIT` :30–64).

**Interfaces:**
- Produces:
  - `GET /api/pets/{petId}/allergies` → `ApiResponse<List<PetAllergyResponse>>` (`listPetAllergies`).
  - `PUT /api/pets/{petId}/allergies` body `UpdatePetAllergiesRequest` → 200 `ApiResponse<List<PetAllergyResponse>>`, message "Đã cập nhật dị ứng" (`replacePetAllergies`).
  - JSON: `{allergen, note, recordedAt}` / `{allergies: [{allergen, note?}]}`. FE (Task 7) dùng đúng các tên này.
- Contract (`m_customer.py`):
  - `m.schema("Allergen", None, enum=[10 mã], desc="Gà, Bò, Heo, Cá, Cừu, Sữa, Trứng, Lúa mì, Ngô, Đậu nành (BR-KH-15)")`
  - `"PetAllergy": {"allergen": "ref:Allergen", "note": "string:200?", "recordedAt": "datetime"}`
  - `"PetAllergyInput": {"allergen": "ref:Allergen", "note": "string:200?|Ghi chú ngắn"}`
  - `"UpdatePetAllergiesRequest": {"allergies": "array<=10:ref:PetAllergyInput|Thay cả danh sách; mỗi dị nguyên một lần"}`
  - 2 `m.op` cuối `m_customer.py`, theo chữ ký `lib.py:171` (`method, path, op_id, name, tag, uc, rules, actor, authz, …` rồi tham số tên) và đúng dạng các op sẵn có (#20 / #21 `listPetWeights` / `addOwnerWeight`). `errors` mặc định ở `lib.py:172` là `(400, 401, 403, 404, 409)`, nên **luôn truyền `errors=`**: nếu không, hợp đồng có thêm 409 mà controller không khai, và `responseCodesAndErrorDescriptionsMatchContract` đỏ. `path_params=["PetId"]` bắt buộc cho `parameterNamesMatchContract`. GET có `err_desc` 400 (BR-TK-19) vì handler có 400:
```python
m.op("get", "/pets/{petId}/allergies", "listPetAllergies", "Dị ứng của thú cưng", "Pets", "UC24", "BR-KH-15",
     "A02, A06, A07, A08", "Chủ hiện tại; nhân viên mọi chi nhánh", resp="array:PetAllergy",
     path_params=["PetId"], errors=(400, 401, 403, 404),
     err_desc={400: "`BR-TK-19` hồ sơ còn chờ quyết định liên kết"})
m.op("put", "/pets/{petId}/allergies", "replacePetAllergies", "Khai báo dị ứng của thú cưng", "Pets", "UC24",
     "BR-KH-15, 05", "A02, A07", "Khách là chủ hiện tại · A07", body="UpdatePetAllergiesRequest",
     resp="array:PetAllergy", path_params=["PetId"], errors=(400, 401, 403, 404), idem="Có",
     err_desc={400: "`VALIDATION_FAILED` trùng dị nguyên, quá 10 mục, ghi chú quá 200 ký tự · `MALFORMED_REQUEST` mã dị nguyên lạ · `BR-KH-05` thú đã mất · `BR-TK-19` hồ sơ còn chờ quyết định liên kết"},
     notes="Thay cả danh sách: dị ứng bỏ đi bị xóa mềm; đổi ghi chú = xóa mềm dòng cũ rồi thêm dòng mới. Không audit.")
```

- [ ] **Step 1: Test IT (đỏ)** `PetAllergyIT`:
  - `roleMatrix`:
    - GET → 200 cho chủ, RECEPTIONIST, VET, CARETAKER; 403 `ACCESS_DENIED` cho ADMIN, SUPER_MANAGER, BRANCH_MANAGER.
    - PUT `{allergies: []}` → 200 cho chủ, VET; 403 cho RECEPTIONIST, CARETAKER, ADMIN, SUPER_MANAGER, BRANCH_MANAGER.
    - Không token → 401 `UNAUTHENTICATED`.
  - `putReplacesTheSetBySoftDeletingRemovedRowsAndInsertingAddedOnes`:
    - PUT `[CHICKEN, FISH]`, rồi PUT `[FISH, BEEF]`.
    - GET → `allergen` theo thứ tự `["BEEF", "FISH"]`.
    - DB `SELECT count(*), count(removed_at) FROM pet_allergies WHERE pet_id = ?` → `(3, 1)`; dòng CHICKEN có `removed_by` = account của chủ.
  - `changingOnlyTheNoteSoftDeletesTheOldRowAndInsertsANewOne`: PUT FISH "ngứa", rồi FISH "nôn" → 200; GET note `"nôn"`; DB 2 dòng FISH, 1 dòng có `removed_at`.
  - `anIdenticalPutWritesNothing`: PUT y hệt hai lần → `max(updated_at)` và `count(*)` không đổi.
  - `vetDeclaresForAnyPetAndIsTheRecorder`: VET PUT `[EGG]` → `recorded_by` = account VET.
  - `invalidBodiesAre400AndWriteNothing`:
    - `[CHICKEN, CHICKEN]` → `VALIDATION_FAILED`, kể cả gửi bằng token RECEPTIONIST (400 đứng trước 403).
    - 11 mục, ghi chú 201 ký tự, `allergies` vắng, `{"allergies": [null]}`, `[{"note": "x"}]` → `VALIDATION_FAILED`, không phải 500. Ghi lại message có tiền tố trường để mock chép.
    - `"FEATHER"` → `MALFORMED_REQUEST`.
    - Sau tất cả: `count(*)` = 0.
  - `deceasedPetIsReadOnlyButReadable`: PUT → 400 chứa `BR-KH-05`; GET 200.
  - `foreignPetIs404AndLinkPendingIs400BrTk19`: thú người khác với khách → 404 `RESOURCE_NOT_FOUND`; hồ sơ `link_decision_pending = true` → 400 chứa `BR-TK-19`.
- [ ] **Step 2: Chạy, thấy đỏ:** `mvn verify -Dit.test='PetAllergyIT,OpenApiContractParityIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL (404 route; parity 248).
- [ ] **Step 3: Hợp đồng**, từ gốc worktree: sửa `m_customer.py`, rồi `python docs/api/generator/generate.py customer && node docs/api/check-contracts.mjs` → không lỗi; `git diff --stat docs/api` chỉ đổi `customer-v1.*`.
- [ ] **Step 4: Cài controller.** Hai handler, không logic.
  - Chữ của `@Operation` (operationId, summary, description, tags) và của `@ApiErrorDoc` ở từng handler chép nguyên văn từ `docs/api/openapi/customer-v1.yaml` vừa sinh, đúng mục của **chính op đó**, không chép chuỗi của handler kia: GET #22 có 400 chỉ `BR-TK-19`; PUT #23 có chuỗi 400 dài.
  - Mỗi handler khai `@ApiErrorDoc` cho 400, 403, 404.
  - `@Parameter(name = "petId", in = PATH, example = "88")`.
- [ ] **Step 5: Chạy lại** Step 2 → PASS (`everyLeafPropertyHasARealisticExample` xanh, 250 op).

### Task 4: `ai_item_profiles` có thông tin thành phần (UC94)

**Files:**
- Modify: `BE/src/main/java/com/petcare/module/ai/entity/ProfileCriteria.java`, `…/ai/entity/AiItemProfile.java` (trường, `apply`, `criteria`), `…/ai/dto/ItemProfile.java`, `…/ai/service/ItemProfileService.java` (`save` :108–139, `normalized` :170–182, `snapshot` :194–206)
- Modify: mọi `new ProfileCriteria(` / `new ItemProfile(` (3 file main, `ItemProfileServiceTest` 7, `RecommendationServiceTest` 4, `RecoAttributesTest` 1); truyền `null, false, List.of()`
- Modify: `docs/api/generator/m_ai.py`: `sources` (:5) `BR-AI-01…36`; `m.schema("Allergen", …)` cạnh `ProfileSpecies` (:158); `ItemProfile` (:159–164) thêm 3 trường. **Không** đụng rules của op (Đính chính 7).
- Test: `BE/src/test/java/com/petcare/module/ai/service/ItemProfileServiceTest.java`, `BE/src/test/java/com/petcare/module/ai/ItemProfileIT.java` (era 2045 giữ)

**Interfaces:**
- Produces:
  - `record ProfileCriteria(…7 thành phần cũ…, Boolean edible, boolean ingredientsVerified, List<Allergen> ingredientTags)`. Compact constructor: tags null → `List.of()`, rồi bỏ trùng và sắp theo enum.
  - `boolean hasIngredientInfo()` = `edible != null || ingredientsVerified || !ingredientTags.isEmpty()`.
  - `isEmpty()` thêm `&& !hasIngredientInfo()`.
  - `sameAs()` so thêm `Objects.equals(edible, …)`, `==` trên `ingredientsVerified`, `equals` trên tags.
  - Entity:
    - `@Column(name = "edible") Boolean edible`
    - `@Column(name = "ingredients_verified", nullable = false) boolean ingredientsVerified`
    - `@JdbcTypeCode(SqlTypes.ARRAY) @Column(name = "ingredient_tags", columnDefinition = "varchar(30)[]", nullable = false) String[] ingredientTags`
    - `apply` luôn ghi mảng, không bao giờ null. `criteria()` đổi qua `Allergen::valueOf`.
  - `ItemProfile` thêm cuối:
    - `@Schema(example = "true", nullable = true, description = "Vắng = chưa biết; false = không phải đồ ăn (dầu gội, đồ chơi)") Boolean edible`
    - `@Schema(example = "false", nullable = true, description = "Đã xác minh thành phần; vắng = false") Boolean ingredientsVerified`
    - `@Size(max = 10) @Schema(nullable = true, description = "Dị nguyên có trong sản phẩm (BR-AI-36); vắng = rỗng") List<@NotNull Allergen> ingredientTags`
  - `snapshot` thêm khóa `"edible"`, `"ingredientsVerified"`, `"ingredientTags"` (danh sách tên enum).
- Contract `m_ai.py`:
  - `"edible": "bool?|Vắng = chưa biết; false = không phải đồ ăn (dầu gội, đồ chơi)"`
  - `"ingredientsVerified": "bool?|Đã xác minh thành phần; vắng = false"`
  - `"ingredientTags": "array<=10:ref:Allergen?|Dị nguyên có trong sản phẩm; vắng = rỗng"`

- [ ] **Step 1: Test service (đỏ).** Helper `body(...)` (:103) thêm 3 tham số cuối.
  - `aBodyWithOnlyEdibleFalseIsAProfileNotAnEmptyBody`: chỉ `edible=false` → `saveAndFlush` 1 lần; `row.hasProfile()`; `row.profile().edible()` là `false`; audit `AI_ITEM_PROFILE_SAVED` có `after.edible == false`.
  - `aBodyWithOnlyIngredientsVerifiedTrueIsAProfile` → giống trên, với `after.ingredientsVerified == true` và `after.ingredientTags == []`.
  - `changingOnlyIngredientTagsIsARealWriteWithAudit`: dòng có `[CHICKEN]`, PUT `[CHICKEN, FISH]` → `saveAndFlush` 1 lần; `before.ingredientTags == ["CHICKEN"]`, `after.ingredientTags == ["CHICKEN","FISH"]`; xóa cache sau commit.
  - `ingredientTagsAreDeduplicatedAndSortedInEnumOrder`: `[FISH, CHICKEN, FISH]` → `[CHICKEN, FISH]`.
  - `ingredientInfoOnAServiceIsRejectedAndNothingIsWritten`: SERVICE với `ingredientTags [EGG]` → `ProfileValidationException`, message "Thông tin thành phần chỉ dành cho sản phẩm"; không `saveAndFlush`, không audit.
  - Mở rộng `putReplacesTheWholeProfileSoAnOmittedFieldIsCleared` (:160): dòng cũ `(true, true, [EGG])`, PUT vắng ba trường → `criteria()` có `edible == null`, `!ingredientsVerified`, tags rỗng.
- [ ] **Step 2: Test IT (đỏ)** `ItemProfileIT`:
  - `ingredientFieldsRoundTripThroughPutAndList`:
    - PUT PRODUCT `{edible: false, ingredientsVerified: true, ingredientTags: ["CHICKEN"], breedKeywords: []}` → 200, `profile` mang đúng 3 giá trị.
    - GET #12 hàng đó giống hệt.
    - DB `SELECT edible, ingredients_verified, ingredient_tags::text` → `(false, true, "{CHICKEN}")`.
  - `anOldClientBodyWithoutTheIngredientFieldsStillSaves`: body chỉ `{species: "DOG", breedKeywords: []}` → 200; DB `ingredient_tags::text = "{}"`, `ingredients_verified = false`.
  - `invalidBodiesAreRejectedWith400AndNothingIsWritten` (:259) thêm:
    - `ingredientTags: ["FEATHER"]` → 400 (mã do Jackson trả, ghi lại để mock khớp).
    - `ingredientTags` 11 mục → 400 `VALIDATION_FAILED`.
- [ ] **Step 3: Chạy, thấy đỏ:** `mvn test -Dtest=ItemProfileServiceTest` → FAIL; `mvn verify -Dit.test=ItemProfileIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL.
- [ ] **Step 4: Cài** theo Interfaces. Kiểm `hasIngredientInfo` với SERVICE ngay sau `normalized(body)`, nên thứ tự là 404 → BR-AI-18 → 400. Sửa mọi chỗ gọi constructor.
- [ ] **Step 5: Hợp đồng:** `python docs/api/generator/generate.py ai && node docs/api/check-contracts.mjs` → không lỗi.
- [ ] **Step 6: Chạy lại:**
  - Step 3 → PASS.
  - `mvn test -Dtest='RecoAttributesTest,RecommendationServiceTest'` → PASS (chỉ đổi chữ ký).
  - `mvn verify -Dit.test='OpenApiContractParityIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → PASS (250 op).

### Task 5: `RecoSafetyFilter` + bất biến vét cạn (tiêu chí 1, 3)

**Files:**
- Create: `BE/src/main/java/com/petcare/module/ai/service/RecoSafetyFilter.java` (lớp `final`, package-private, hàm tĩnh)
- Create: `BE/src/main/java/com/petcare/module/ai/dto/SafetyNote.java`, `…/ai/dto/SafetyNoteCode.java`
- Test: create `BE/src/test/java/com/petcare/module/ai/service/RecoSafetyFilterTest.java`

**Interfaces:**
- Produces:
  - `enum SafetyNoteCode { ALLERGEN_MATCH, INGREDIENTS_UNKNOWN, NO_ALLERGY_DECLARED }`
  - `record SafetyNote(@Schema(requiredMode = REQUIRED) SafetyNoteCode code, @Schema(example = "2", …) int count, @Schema(example = "{\"allergens\":\"Gà, Cá\"}", description = "ALLERGEN_MATCH: allergens = nhãn dị nguyên khớp; mã khác: rỗng", …) Map<String,String> params, @Schema(example = "Đã ẩn 2 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà, Cá", …) String text)`
  - `enum RecoSafetyFilter.Verdict { SHOW, HIDE_ALLERGEN, HIDE_UNKNOWN }`
  - `static Verdict verdict(Set<Allergen> allergens, ProfileCriteria profile)`: `profile` null = chưa có hồ sơ; tập rỗng thì `SHOW`.
  - `record Result(List<Long> kept, List<SafetyNote> notes)`
  - `static Result apply(Set<Allergen> allergens, List<Long> productIds, Map<Long, ProfileCriteria> profiles)`: giữ thứ tự đầu vào; ghi chú và câu theo Global Constraints.

- [ ] **Step 1: Test (đỏ).**
```java
private static final List<Allergen> UNIVERSE = List.of(Allergen.CHICKEN, Allergen.BEEF, Allergen.FISH);

/** Oracle chép từ spec §0.3, không gọi lớp đang kiểm. */
private static boolean byAllergen(Set<Allergen> d, ProfileCriteria p) {
    return !d.isEmpty() && p != null && !Collections.disjoint(p.ingredientTags(), d);
}
private static boolean asUnknown(Set<Allergen> d, ProfileCriteria p) {
    return !d.isEmpty() && !byAllergen(d, p) && (p == null || !Boolean.FALSE.equals(p.edible()) && !p.ingredientsVerified());
}

@Test
void everyAllergenSubsetTimesEveryProfileHasZeroViolationsAgainstTheOracle() {
    // hồ sơ: null + edible{null,true,false} × verified{true,false} × tags = mọi tập con của UNIVERSE (8) = 49
    // dị nguyên khai: mọi tập con của UNIVERSE (8) → 392 cặp
    // mỗi cặp: kept.contains(id) == !(byAllergen || asUnknown); verdict(...) khớp từng nhánh
    // mỗi tập khai: count(ALLERGEN_MATCH) == #byAllergen; count(INGREDIENTS_UNKNOWN) == #asUnknown;
    //               kept.size() + Σcount == 49; NO_ALLERGY_DECLARED có ⇔ tập khai rỗng
    assertThat(checked).isEqualTo(392);
    assertThat(violations).isZero();
}

@Test
void aNonFoodTaggedWithADeclaredAllergenIsStillHidden() { // dầu gội gắn nhãn gà
    var shampoo = profile(false, false, Set.of(Allergen.CHICKEN));
    assertThat(RecoSafetyFilter.verdict(Set.of(Allergen.CHICKEN), shampoo)).isEqualTo(Verdict.HIDE_ALLERGEN);
}

@Test
void aToyMarkedNotEdibleIsShownWithoutVerifiedIngredients() {
    assertThat(RecoSafetyFilter.verdict(Set.of(Allergen.CHICKEN), profile(false, false, Set.of()))).isEqualTo(Verdict.SHOW);
}

@Test
void aProductWithoutAProfileIsHiddenAsUnknownIngredients() {
    assertThat(RecoSafetyFilter.verdict(Set.of(Allergen.EGG), null)).isEqualTo(Verdict.HIDE_UNKNOWN);
}

@Test
void notesListOnlyMatchedAllergensInEnumOrderAndCountEveryHiddenItem() {
    // khai {FISH, CHICKEN, EGG}; 1: tags{FISH}, 2: tags{CHICKEN,FISH}, 3: null, 4: edible=true chưa xác minh, 5: verified tags{}
    var r = RecoSafetyFilter.apply(Set.of(Allergen.FISH, Allergen.CHICKEN, Allergen.EGG), List.of(1L, 2L, 3L, 4L, 5L), profiles);
    assertThat(r.kept()).containsExactly(5L);
    assertThat(r.notes()).containsExactly(
            new SafetyNote(SafetyNoteCode.ALLERGEN_MATCH, 2, Map.of("allergens", "Gà, Cá"),
                    "Đã ẩn 2 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà, Cá"),
            new SafetyNote(SafetyNoteCode.INGREDIENTS_UNKNOWN, 2, Map.of(), "Đã ẩn 2 sản phẩm chưa có thông tin thành phần"));
}

@Test
void noDeclaredAllergyKeepsEverythingAndNeverClaimsSafety() {
    var r = RecoSafetyFilter.apply(Set.of(), List.of(1L, 2L), new HashMap<>());
    assertThat(r.kept()).containsExactly(1L, 2L);
    assertThat(r.notes()).containsExactly(new SafetyNote(SafetyNoteCode.NO_ALLERGY_DECLARED, 0, Map.of(),
            "Chưa có dị ứng nào được khai báo cho thú cưng này"));
    assertThat(r.notes()).allSatisfy(n -> assertThat(n.text().toLowerCase()).doesNotContain("an toàn"));
}
```
  (`profile(Boolean edible, boolean verified, Set<Allergen> tags)` = `ProfileCriteria` chỉ có 3 trường thành phần.) Thêm ca `withAllergiesAndNothingHiddenThereIsNoNote`: khai `{CHICKEN}`, một mục đã xác minh không nhãn → `notes` rỗng.
- [ ] **Step 2: Chạy, thấy đỏ:** `mvn test -Dtest=RecoSafetyFilterTest` → FAIL biên dịch.
- [ ] **Step 3: Cài** đúng thứ tự §0.3 trong `verdict`. `apply` đếm theo `verdict`; `ALLERGEN_MATCH` gom giao của tập khai với nhãn của các mục `HIDE_ALLERGEN`, sắp theo enum, nối `label()` bằng `", "`.
- [ ] **Step 4: Chạy lại** Step 2 → PASS.

### Task 6: `RecommendationService` dùng bộ lọc; "cùng danh mục" theo loài

**Files:**
- Modify: `BE/src/main/java/com/petcare/module/ai/service/RecommendationService.java`:
  - `recommend` :133–146: đọc `pets.findAllergens(petId)` cạnh lịch sử, trước khóa cache.
  - `trace` :168–175: thêm `new TreeSet<>(allergens).toString()`.
  - `rank` :199–225: nạp hồ sơ PRODUCT **một lần** cho hợp id ứng viên và `purchases.keySet()`; gọi `RecoSafetyFilter.apply` trên id `productCandidates`; `new Ranked(now, byGroup, safety.notes())`.
  - `rankProducts` :302–340: `max` vẫn lấy trên mọi `candidates`; vòng lặp chỉ qua id trong `kept`; `boughtCategories` chỉ lấy hàng đã mua có hồ sơ vắng, hoặc `species == null`, hoặc `species.name().equals(pet.species().name())`.
  - `respond` :388–396: `safetyNotes` theo luật nhóm.
- Modify: `…/ai/service/RecommendationCache.java:26`: `record Ranked(Instant generatedAt, Map<RecoGroup, List<RecommendedItem>> byGroup, List<SafetyNote> safetyNotes)`
- Modify: `…/ai/dto/RecommendationResponse.java`: thêm `@Schema(description = "Chỉ khi có nhóm PRODUCT (BR-AI-36)", requiredMode = REQUIRED) List<SafetyNote> safetyNotes` ở cuối
- Modify: `docs/api/generator/m_ai.py`: schema `SafetyNoteCode`, `SafetyNote` (`"params": "object|…"`) trước `RecommendationResponse` (:112); `RecommendationResponse` thêm `"safetyNotes": "array:ref:SafetyNote|Chỉ khi có nhóm PRODUCT (BR-AI-36)"`. Op #4 giữ nguyên.
- Test: `BE/src/test/java/com/petcare/module/ai/service/RecommendationServiceTest.java`, `BE/src/test/java/com/petcare/module/ai/RecommendationIT.java` (era 2044 giữ; helper mới `profileOfProduct(long productId, String species, Boolean edible, boolean verified, String... tags)` raw INSERT như `profileOfService` :324, ghi vào `profiledProducts`)

**Interfaces:**
- Consumes: `PetQueryApi.findAllergens` (Task 2), `ProfileCriteria` 10 thành phần (Task 4), `RecoSafetyFilter.apply` (Task 5).
- Produces: JSON `RecommendationResponse.safetyNotes[]` gồm `{code, count, params, text}`; FE (Task 8) dùng đúng tên này.

- [ ] **Step 1: Test unit (đỏ).** Field mới `Set<Allergen> allergens = EnumSet.noneOf(Allergen.class)` + stub `when(pets.findAllergens(PET)).thenAnswer(i -> allergens)` trong `setUp` (:149). Helper `ingredients(Boolean edible, boolean verified, Allergen... tags)` dựng `ProfileCriteria` chỉ có phần thành phần.
  - `allergiesHideMatchingAndUnknownProductsButNeverServices`:
    - Dữ liệu: `groom(101)` không hồ sơ; `goods(301)` `ingredients(true, true, CHICKEN)`; `goods(302)` không hồ sơ; `goods(303)` `ingredients(true, true)`; `allergens = {CHICKEN}`.
    - `ids(recommend())` chứa 101, 303 và không chứa 301, 302.
    - `safetyNotes` có mã `[ALLERGEN_MATCH, INGREDIENTS_UNKNOWN]`, số đếm `[1, 1]`.
  - `hidingAProductDoesNotRescaleThePopularityOfTheOthers`: `soldUnits = {301: 10, 303: 5}`. Không dị ứng thì điểm 303 là `"25.0"` (A 0,3 · P 0,5); `allergens = {CHICKEN}` thì 301 vắng và 303 **vẫn** `"25.0"`.
  - `declaringAnAllergyChangesTheCacheKey`: `AI_RECO_CACHE_MINUTES = TEN`; lần 1 có 301; đặt `allergens = {CHICKEN}` → lần 2 không có 301; đặt lại rỗng → lần 3 có 301.
  - `safetyNotesSurviveACacheHit`: cache TEN, `allergens = {CHICKEN}`. Hai lần gọi trả `safetyNotes` bằng nhau và khác rỗng; `verify(stock, times(1)).findProductIdsInStockAnywhere(any())` (lần 2 trúng cache).
  - `safetyNotesFollowTheGroupFilter`:
    - Không dị ứng, `group = null` → `[NO_ALLERGY_DECLARED]`.
    - `group = GROOMING` → `[]`.
    - `group = PRODUCT` → `[NO_ALLERGY_DECLARED]`.
  - `aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus`:
    - `goods(301)` là ứng viên, danh mục 9.
    - 401: thêm vào `products` + `productDisplay(401, ProductDisplay(9L, null))` nhưng **không** vào `inStock`; `productProfiles.put(401L, speciesOnly(CAT))` (helper mới, cạnh `dogOnly` :207); `purchases.put(401L, TODAY.minusDays(10))`.
    - Kỳ vọng: `item(recommend(), 301).reasons()` không chứa "Bạn từng mua sản phẩm cùng danh mục".
  - `aPurchasedProductWithoutAProfileOrWithoutASpeciesStillCountsForTheSameCategoryRule`: 401 không hồ sơ → có lý do đó; rồi `speciesOnly(null)` → vẫn có.
- [ ] **Step 2: Test IT (đỏ)** `RecommendationIT`. Khai dị ứng qua **PUT #23 thật** bằng token chủ.
  - `aDeclaredAllergyHidesTheTaggedAndTheUnverifiedFoodButKeepsTheToyAndTheVerifiedFood`:
    - Dữ liệu: `chicken = stockedProduct("GOODS", false)` + `profileOfProduct(chicken, null, true, true, "CHICKEN")`; `unknown` không hồ sơ; `toy` + `profileOfProduct(toy, null, false, false)`; `safe` + `profileOfProduct(safe, null, true, true)`.
    - PUT `[CHICKEN]`, rồi GET `?group=PRODUCT&limit=12`.
    - `idsOf(items, "PRODUCT")` chứa `toy, safe`, không chứa `chicken, unknown`.
    - `safetyNotes` có `{code: "ALLERGEN_MATCH", params: {allergens: "Gà"}}` và một `INGREDIENTS_UNKNOWN`.
    - Không so số đếm tuyệt đối: DB dùng chung có thể còn GOODS của IT khác. Số đếm chính xác đã ghim ở Task 5 và Step 1.
  - `removingTheAllergyBringsTheProductBackEvenWhileTheCacheIsWarm`: GET (có `chicken`) → PUT `[CHICKEN]` → GET (không có) → PUT `[]` → GET (có lại). Cả ba GET trong 10 phút cache.
  - `aCatFoodPurchaseDoesNotBoostDogFoodOfTheSameCategory`:
    - `dogFood` và `catFood` cùng danh mục 999999 (fixture `product()`); `catFood` hết hàng + `profileOfProduct(catFood, "CAT", null, false)`.
    - Đơn PAID của chủ chó có `fx.goodsLine(order, catFood, 1)`.
    - Mục `dogFood` không có lý do "Bạn từng mua sản phẩm cùng danh mục".
    - Thú này không khai dị ứng, nên bộ lọc không đụng.
- [ ] **Step 3: Chạy, thấy đỏ:** `mvn test -Dtest=RecommendationServiceTest` và `mvn verify -Dit.test=RecommendationIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL ở ca mới.
- [ ] **Step 4: Cài** theo Files. Sinh hợp đồng: `python docs/api/generator/generate.py ai && node docs/api/check-contracts.mjs`.
  - Chín IT sẵn có dùng `AiReadFixtures` (`BE/src/test/java/com/petcare/module/AiReadFixtures.java`; liệt kê bằng `grep -rl AiReadFixtures BE/src/test`): cleanup của nó phải xóa cả dòng `pet_allergies` trước `pets` (chế độ `replica` tắt FK, nên dòng mồ côi không tự báo lỗi).
- [ ] **Step 5: Chạy lại:**
  - Step 3 → PASS, cả `workedExampleGivesExactly92…` và `workedExampleThroughTheRealQueryApisGives92…` (ví dụ 07 §7.3 không đổi).
  - `mvn test -Dtest='RecoSafetyFilterTest,RecoAttributesTest,ItemProfileServiceTest'` → PASS.
  - `mvn verify -Dit.test='OpenApiContractParityIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → PASS.

### Task 7: FE dị ứng của thú (loại dữ liệu, mock #22 / #23, 3 điểm UI)

**Files:**
- Modify: `FE/src/domains/pets/types.ts` (`Allergen`, `ALLERGENS`, `ALLERGEN_LABEL`, `PetAllergy { allergen; note: string | null; recordedAt: string }`, `PetAllergyInput { allergen; note?: string | null }`, `UpdatePetAllergiesRequest { allergies: PetAllergyInput[] }`); `FE/src/domains/pets/labels.ts` (re-export `ALLERGEN_LABEL`).
- Modify: `FE/src/domains/pets/customer-pet.api.ts` (helper `put` cạnh `patch` :28; `listAllergies`, `replaceAllergies`); `FE/src/shared/constants/queryKeys.ts` (`pets.allergies(petId)`, `INVALIDATE.replaceAllergies = [pets.all, ['ai', 'recommendations']]`); `FE/src/domains/pets/hooks/useCustomerPet.ts` (`usePetAllergies(petId)`, `useReplaceAllergies(petId)`).
- Create: `FE/src/components/customer/pets/PetAllergies.tsx`: `AllergyList({ allergies })` chỉ đọc, rỗng thì "Chưa khai báo dị ứng"; `AllergyPicker({ value, onChange, disabled })` gồm 10 nút `aria-pressed`, mỗi dị nguyên đã chọn có ô ghi chú `maxLength={200}`.
- Modify: `FE/src/components/customer/pets/PetFormDialog.tsx`: picker chỉ ở chế độ `edit` và vai trò `CUSTOMER`. `submit` (:132–148) gửi PATCH nếu hồ sơ đổi, PUT nếu tập dị ứng đổi, đóng khi cả hai xong.
- Modify: `PetDetailDrawer.tsx` `ProfileSection` (:123–150): `AllergyList` cho mọi người xem. `FE/src/components/staff/doctor/MedicalRecordEditor.tsx`: `AllergyBox({ visit, editable })` ngay sau `WeightBox` (:158), hiện luôn, chỉ sửa khi `editable && perms.writeRecord`.
- Modify: `FE/src/shared/api/mock/customer-pet.mock.ts`: `State.allergies: AllergyRow[]` (`petId, allergen, note, recordedAt, removedAt`, seed `[]`); `GET` / `PUT /api/pets/:petId/allergies` trong `customerPetRoutes` (:739); `export function petAllergens(petId: number): Allergen[]` (dòng còn hiệu lực); `deletePet` (:597) bỏ dòng của thú.
- Test: `FE/src/shared/api/mock/customer-pet.mock.test.ts`, `FE/src/pages/customer/PetsPage.test.tsx`, `FE/src/pages/admin/AdminCustomersPage.test.tsx`, `FE/src/pages/staff/DoctorWorkspacePage.test.tsx`, `FE/src/components/staff/reception/customers/CustomerLookup.test.tsx`

**Interfaces:**
- Consumes: JSON của Task 3.
- Produces: `petAllergens(petId)` cho `ai.mock.ts` (Task 8).

- [ ] **Step 1: Test (đỏ).**
  - `customer-pet.mock.test.ts`, khối mới `"#22/#23 dị ứng (BR-KH-15)"`:
    - `"thứ tự lỗi như BE: trùng (VALIDATION_FAILED) đứng trước 403 lễ tân; 403 trước BR-TK-19; BR-TK-19 trước 404; 404 trước BR-KH-05"`
    - `"mã lạ FEATHER → MALFORMED_REQUEST; 11 mục / ghi chú 201 ký tự → VALIDATION_FAILED"`
    - `"VET và chủ ghi được; lễ tân, chăm sóc 403; GET mở cho cả bốn vai trò"`
    - `"thay cả tập: dòng bỏ đi không còn trong GET và petAllergens; xóa thú bỏ luôn dị ứng"`
  - `PetsPage.test.tsx`:
    - `"chủ chỉ đổi dị ứng: gửi PUT /allergies, không gửi PATCH; ngăn kéo hiện 'Gà'"` (spy `apiClient.patch` không được gọi).
    - `"GET dị ứng chưa về: picker và nút lưu bị khóa, không gửi PUT"` (giữ promise của GET treo).
  - `CustomerLookup.test.tsx` (đăng nhập `reception@store1.vn` ở `beforeEach` :19): `"lễ tân sửa thú: không có ô dị ứng"`. Mở hồ sơ khách như các ca :106–:144, bấm "Sửa" ở hàng thú (`CustomerDetailDialog.tsx:191`, mở `PetFormDialog`): không có picker dị ứng. `PetsPage` là trang của khách, không có form của lễ tân.
  - `AdminCustomersPage.test.tsx` (khối "chỉ xem" :33): ngăn kéo hiện danh sách dị ứng, không có nút `aria-pressed`.
  - `DoctorWorkspacePage.test.tsx`: `"bác sĩ chọn 'Gà', bấm 'Lưu dị ứng': cạnh ô cân nặng hiện 'Gà'"`.
- [ ] **Step 2: Chạy, thấy đỏ**, từ `FE/`: `npx vitest run src/shared/api/mock/customer-pet.mock.test.ts src/pages/customer/PetsPage.test.tsx src/pages/admin/AdminCustomersPage.test.tsx src/pages/staff/DoctorWorkspacePage.test.tsx src/components/staff/reception/customers/CustomerLookup.test.tsx --maxWorkers=2` → FAIL ở ca mới.
- [ ] **Step 3: Cài.**
  - Mock theo đúng thứ tự lỗi ở Global Constraints, nguồn là `PetAllergyIT`. Vai trò PUT là `CUSTOMER | VET`, khác `petFor(…, 'write')` vốn chỉ cho lễ tân.
  - PUT giữ ghi chú cũ khi người dùng không sửa (gửi lại `note` hiện có). Lý do: thiếu `note` bị coi là đổi ghi chú, nên dòng sẽ bị xóa mềm và chèn lại.
  - Icon lucide, không emoji.
- [ ] **Step 4: Chạy lại** Step 2 → PASS; `npx tsc --noEmit` → 0 lỗi.

### Task 8: FE UC94, engine mock, `safetyNotes` ở trang gợi ý (bất biến Vitest)

**Files:**
- Modify: `FE/src/shared/types/ai.ts`: `ItemProfile` (:231–242) thêm `edible?: boolean | null`, `ingredientsVerified?: boolean | null`, `ingredientTags?: Allergen[] | null`; `SafetyNoteCode`, `SafetyNote { code; count: number; params: Record<string, string>; text: string }`; `RecommendationResponse.safetyNotes: SafetyNote[]` (:142–147).
- Modify: `FE/src/pages/admin/ai/ProfileForm.tsx`: chỉ với PRODUCT. Select "Là đồ ăn" (`""` Chưa biết / `"true"` Đồ ăn / `"false"` Không phải đồ ăn), checkbox "Đã xác minh thành phần", nút bật / tắt 10 dị nguyên. `bodyOf` gửi `null` / `false` / `[]` khi trống.
- Modify: `FE/src/pages/admin/ai/ProfilesTab.tsx:21–33` `summaryOf`: thêm "Không phải đồ ăn" / "Đồ ăn", "Đã xác minh thành phần", "Có: Gà, Cá".
- Modify: `FE/src/shared/api/mock/ai.mock.ts`:
  - `saveItemProfile` (:629–695): kiểu 3 trường; mã lạ → `malformed()`; > 10 → `VALIDATION_FAILED`; SERVICE có thông tin thành phần → `VALIDATION_FAILED` sau BR-AI-18; `empty` (:689) thêm `edible === null && !ingredientsVerified && tags.length === 0`.
  - `export function recoSafetyFilter(allergens: Allergen[], products: { id: number; profile?: ItemProfile | null }[]): { kept: number[]; notes: SafetyNote[] }`
  - `recommendationsOf` (:991–1021): lọc ứng viên PRODUCT bằng `petAllergens(pet.petId)` **trước** `attributeFit`; `popularityMax` giữ nguyên, vì nó đã lấy trên toàn bộ seed trước lọc.
  - `getRecommendations` (:1023–1041): `safetyNotes` theo luật nhóm.
  - `historyOf` (:887–913): `productCategories` chỉ lấy hàng đã mua có hồ sơ vắng / `species` null / cùng loài thú.
- Modify: `FE/src/shared/api/mock/ai.seed.ts` `SEED_PROFILES`: hai sản phẩm thức ăn có thành phần đã xác minh, một có `CHICKEN`, để demo thấy `ALLERGEN_MATCH`.
- Modify: `FE/src/pages/recommend/RecommendPage.tsx`: khối ghi chú (`role="note"`, icon lucide `Info`, hiện `text`) **trước** nhánh rỗng (:93) và trước các nhóm.
- Test: `FE/src/shared/api/mock/ai.mock.test.ts` (khối #13 :497, khối #4 :1268), `FE/src/pages/recommend/RecommendPage.test.tsx`, `FE/src/pages/admin/AdminAIPage.test.tsx` (khối hồ sơ :301)

**Interfaces:**
- Consumes: `petAllergens` (Task 7); JSON của Task 4 và Task 6; câu và luật ở Global Constraints.

- [ ] **Step 1: Test (đỏ).**
  - `ai.mock.test.ts`, khối #4:
    - `"bất biến: mọi tập dị nguyên × mọi hồ sơ (392 cặp) — 0 vi phạm so với oracle §0.3"`. Cùng không gian với Task 5: `UNIVERSE = ['CHICKEN','BEEF','FISH']`, hồ sơ = vắng + 3 × 2 × 8. Kiểm `kept`, hai số đếm, Σ, và `NO_ALLERGY_DECLARED` ⇔ tập rỗng.
    - `"dầu gội edible=false gắn nhãn CHICKEN bị ẩn; đồ chơi edible=false không nhãn vẫn hiện"`.
    - `"qua route: khai CHICKEN bằng PUT #23 rồi GET #4 — câu nguyên văn 'Đã ẩn 1 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà'; group=GROOMING thì safetyNotes rỗng; không câu nào chứa 'an toàn'"`.
    - `"historyOf: mua sản phẩm hồ sơ CAT không cộng 'cùng danh mục' cho chó"`.
  - `ai.mock.test.ts`, khối #13:
    - `"chỉ edible=false vẫn là hồ sơ, không bị xóa"`.
    - `"ingredientTags lạ → MALFORMED_REQUEST như BE; SERVICE có thành phần → VALIDATION_FAILED"`.
    - `"state cũ thiếu 3 trường vẫn chạy engine"`, đặt ở khối :550.
  - `RecommendPage.test.tsx`:
    - `"thú chưa khai dị ứng: hiện 'Chưa có dị ứng nào được khai báo cho thú cưng này', không có chữ 'an toàn'"`.
    - `"không còn mục nào vẫn hiện safetyNotes"`: mock trả `items: []` + một ghi chú.
  - `AdminAIPage.test.tsx`: `"lưu thành phần: tóm tắt hiện 'Không phải đồ ăn · Có: Gà'"`.
- [ ] **Step 2: Chạy, thấy đỏ:** `npx vitest run src/shared/api/mock/ai.mock.test.ts src/pages/recommend/RecommendPage.test.tsx src/pages/admin/AdminAIPage.test.tsx --maxWorkers=2` → FAIL ở ca mới.
- [ ] **Step 3: Cài** theo Files. Mock lặp đúng luật BE (Task 4–6); `empty` và bộ lọc kiểm `=== null` / `=== false`, không kiểm truthy.
  - Các `toEqual` sẵn có trên `ItemProfile` ở `FE/src/shared/api/mock/ai.mock.test.ts` (~:503–510) sẽ vỡ khi `ItemProfile` thêm 3 trường mới: sửa chúng có chủ ý theo hình dạng mock mới, không bỏ assertion.
- [ ] **Step 4: Chạy lại:**
  - Step 2 → PASS; ca `"ví dụ tính tay 07 §7.3"` (:1272) giữ nguyên.
  - `npx tsc --noEmit` → 0; `npm run lint` → 0 cảnh báo.
  - Quét emoji trên mọi file FE đã sửa: `grep -nP "[\x{1F300}-\x{1FAFF}\x{2600}-\x{27BF}]" <files>` → rỗng.

### Task 9: Docs, ADR-0165, đột biến, kiểm toàn lát

**Files:**
- Create: `docs/adr/0165-ai-reco-allergy-safety-filter.md`. Mẫu ADR-0164: `# ADR-0165: …`, `- **Trạng thái:** Proposed (FE-1, 4/12/2026)`, `- **Liên quan:**`, `- **Triển khai:**`, `## Bối cảnh`, `## Quyết định` dạng bảng `| # | Quyết định | Lý do |`, `## Hệ quả`, `## Đột biến`.
- Modify: `docs/adr/INDEX.md` (hàng 0165 sau :186); `docs/INDEX.md:105` (nhóm "AI (FE-1)" thêm 0165); `docs/adr/0133-ai-recommendations-t78.md` (dòng đầu: "Bị thay một phần bởi ADR-0165: D1 thêm bước lọc dị ứng, D4 + giả định 4 (cùng danh mục theo loài), D7 (khóa thêm dị nguyên), D8 + giả định 8 (định nghĩa hồ sơ rỗng)").
- Modify: `docs/02-business-rules.md`: hàng BR-KH-15 "Dị ứng của thú cưng" sau BR-KH-10 (:96), UC24, UC92. Nội dung: danh mục 10 dị nguyên; chủ hiện tại và bác sĩ khai / sửa, lễ tân và chăm sóc xem; thay cả danh sách; bỏ = xóa mềm; mỗi dị nguyên một lần; thú mất chỉ đọc; dùng cho BR-AI-36, không thay bệnh án. Chỉ mục :291 `BR-AI-01…28` → `BR-AI-01…36`.
- Modify: `docs/04-domain-model.md`: một dòng `PetAllergy` (PART của Pet). `docs/05-erd.md`: bảng `pet_allergies` (PART) sau `weight_records` (:374–392), kèm ràng buộc và index của V69; thêm hàng `PetAllergy` → `pet_allergies` ở §12 (:1117).
- Modify: `docs/07-ai-subsystem.md`:
  - §4.4: hàng BR-AI-36 sau BR-AI-23 (:142) — thứ tự §0.3, phạm vi, `safetyNotes`, không viết "an toàn".
  - §7.1 (:336): đầu vào dị ứng. §7.3 (:364–376): hàng "cùng danh mục" thêm "đơn mua đúng loài". §7.4: khai / bỏ dị ứng đổi khóa cache.
  - §8 `ai_item_profiles` (:470–488): 3 hàng + CHECK. §11: hàng I-13 `PetQueryApi.findAllergens(petId)` sau I-10 (:584).
- Modify: `docs/06-module-contracts.md` §6b hàng 27 sau hàng 26 (:271): `PetQueryApi.findAllergens` + customer-v1 #22 / #23 + `pet_allergies`. Ghi "FE-1 cài thay BE-2, Hiến duyệt 3/12/2026, chờ BE-2 xác nhận".
- Modify: `docs/architecture/system-overview.md`: một dòng log đầu file (giữ 5); §3.2 hàng customer "#1–23" + `PetAllergyService`, hàng ai thêm `RecoSafetyFilter`; §4b hàng 69; dòng "Thứ tự xóa cứng" (BR-KH-06: `weight_records`, `pet_allergies` → `pets`).
- Modify: `docs/architecture/concurrency-locking.md:19` (Customer: `… → pets → weight_records | pet_allergies`); `docs/be-fe-integration.md` (customer #22 / #23 đã có ở BE).
- Modify: `docs/api/INDEX.md`: cập nhật số op nếu bảng có ghi (dòng customer :10 `21` → `23`, dòng **Tổng** :32); đếm lại số op thật trước khi sửa.
- Modify: `CLAUDE.md`: :46 Flyway **V70**, ADR **0166**, parity **250**; :116 `81` → `82` (+ `pet_allergies` V69); :133 "Next free: 0166", thêm 0165 vào danh sách gần nhất; :179 **250**.
- Modify: `docs/time.md`: hàng T95 sau T94 (:215) — "AI v2 S3: dị ứng + bộ lọc an toàn (V69, ADR-0165, BR-KH-15, BR-AI-36)", Hiến (FE-1), IN_PROGRESS chờ commit; số đếm GĐ2 ở :145 nếu có ghim.

- [ ] **Step 1: Kiểm toàn bộ.**
  - Từ `BE/`:
    - `mvn test` → `BUILD SUCCESS`, 0 đỏ.
    - `mvn verify -Dit.test='com/petcare/module/ai/**/*IT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → 0 đỏ.
    - `mvn verify -Dit.test='com/petcare/module/customer/**/*IT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → 0 đỏ.
    - `mvn verify -Dit.test='AiSchemaIT,SchemaMigrationIT,OpenApiContractParityIT,Tier3Be2ContractWiringIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → 0 đỏ.
  - Từ `FE/`:
    - các file Vitest của Task 7 (gồm `CustomerLookup.test.tsx`) + Task 8 chạy **hai lần** → cả hai xanh.
    - cả bộ một lần: `npx vitest run --maxWorkers=2`. Thoát 1 mà mọi ca xanh thì chạy lại (GSAP, `frontend-notes.md`).
    - `npx tsc --noEmit`, `npm run lint` → 0.
  - Gốc worktree: `git grep -nE -e '^<{7,} ' -e '^<{7,}$' -e '^>{7,} ' -e '^>{7,}$'` → rỗng.
- [ ] **Step 2: Đột biến**, quy trình của lộ trình.
  - Unit: bản sao cô lập `D:/Do-an/.c2-tmp/mut-s3/`; `javac` riêng lớp bị đột biến với classpath từ `target/surefire-reports/TEST-*.xml` (`surefire.test.class.path`), rồi chạy JUnit Launcher.
  - IT: `mvn verify -Dit.test=<IT>` trong bản sao.
  - FE: sửa tạm mock, chạy file Vitest tương ứng, hoàn tác.
  - Mọi đột biến phải đỏ đúng test dự kiến. Đột biến nào sống thì thêm / sửa test, chạy lại.

| # | Đột biến | Test phải đỏ |
|---|---|---|
| M1 | `verdict` đổi thứ tự: luật 2 trước luật 1 | `everyAllergenSubsetTimesEveryProfileHasZeroViolationsAgainstTheOracle` (số đếm) |
| M2 | `edible = false` thì `SHOW` trước khi xét nhãn | `aNonFoodTaggedWithADeclaredAllergenIsStillHidden` |
| M3 | Bỏ luật 2 (chưa biết = hiện) | `aProductWithoutAProfileIsHiddenAsUnknownIngredients` + vét cạn |
| M4 | Lọc cả GROOMING | `allergiesHideMatchingAndUnknownProductsButNeverServices` |
| M5 | `max` tính trên `kept` | `hidingAProductDoesNotRescaleThePopularityOfTheOthers` |
| M6 | `trace()` thiếu dị nguyên | `declaringAnAllergyChangesTheCacheKey` + IT `removingTheAllergyBringsTheProductBackEvenWhileTheCacheIsWarm` |
| M7 | `Ranked` không cất `safetyNotes` (trả `List.of()` khi trúng cache) | `safetyNotesSurviveACacheHit` |
| M8 | `respond` trả ghi chú cho `group = GROOMING` | `safetyNotesFollowTheGroupFilter` |
| M9 | `replace` xóa cứng dòng bỏ đi | IT `putReplacesTheSetBySoftDeletingRemovedRowsAndInsertingAddedOnes` |
| M10 | `findAllergens` / `findByPetIdAndRemovedAtIsNull` bỏ điều kiện `removed_at` | `PetAiReadIT.allergensAreTheActiveRowsOnly` |
| M11 | Chèn trước, xóa mềm sau (hoặc `saveAll` không flush) | IT `changingOnlyTheNoteSoftDeletesTheOldRowAndInsertsANewOne` |
| M12 | PUT `hasAnyRole('CUSTOMER','RECEPTIONIST')` | `PetAllergyIT.roleMatrix` |
| M13 | PUT thêm `CARETAKER` | `PetAllergyIT.roleMatrix` |
| M14 | `deletePet` bỏ `allergies.deleteByPet` | `PetLifecycleIT.ownerAndReceptionistDeleteAFreshPetAndItsOwnWeights` |
| M15 | `ProfileCriteria.isEmpty()` bỏ `edible` | `aBodyWithOnlyEdibleFalseIsAProfileNotAnEmptyBody` |
| M16 | `sameAs()` bỏ `ingredientTags` | `changingOnlyIngredientTagsIsARealWriteWithAudit` |
| M17 | `boughtCategories` không lọc loài | `aCatProductBoughtByTheOwnerDoesNotGiveTheDogTheSameCategoryBonus` + IT `aCatFoodPurchaseDoesNotBoostDogFoodOfTheSameCategory` |
| M18 | Chỉ nạp hồ sơ cho id ứng viên (quên `purchases.keySet()`) | như M17 (stub chặt) + IT |
| M19 | Mock `recoSafetyFilter`: `edible === false` hiện trước khi xét nhãn | Vitest bất biến 392 cặp + ca dầu gội |
| M20 | Mock `empty` kiểm truthy `edible` | `"chỉ edible=false vẫn là hồ sơ, không bị xóa"` |
| M21 | `RecommendPage` trả trạng thái rỗng trước khối ghi chú | `"không còn mục nào vẫn hiện safetyNotes"` |

- [ ] **Step 3: Docs + ADR** theo Files. ADR-0165 ghi:
  - thứ tự §0.3;
  - phạm vi (bộ lọc trước `RecoAttributes`, `c_max` trước lọc, luật đếm, luật nhóm của ghi chú);
  - Đính chính 1–9;
  - các phương án bị loại: lọc sau khi khớp hồ sơ, `params` có kiểu;
  - bảng đột biến với cột "Test đỏ đầu tiên" theo kết quả thật.
- [ ] **Step 4: Báo controller.** Gửi danh sách file của lát (code, test, migration, docs, hợp đồng sinh ra, ADR, plan) và kết quả Step 1–2. Không viết script commit, không `git add`.
