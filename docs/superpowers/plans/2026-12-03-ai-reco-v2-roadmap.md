# Gợi ý cá nhân hoá v2 (UC92) — Lộ trình cài đặt (phạm vi chốt 3/12/2026)

> **For agentic workers:** đây là lộ trình, không phải plan từng bước. Mỗi lát có plan chi tiết riêng (`2026-12-03-ai-reco-v2-s<N>-*.md`), viết khi bắt đầu lát đó, dựa trên code thật sau lát trước. Plan đầu tiên cần viết: **S3**. Plan S1 cũ đã bị thay thế (chỉ Task 4 của nó được tái dùng trong S3).

**Goal:** UC92 đạt 5 tiêu chí: bộ lọc an toàn chặt chẽ, thuật toán minh bạch, kết quả giải thích được, feedback đo lường được, kiểm thử có tiêu chí rõ ràng. Không LightFM, không LLM trong đợt này.

**Architecture:** mở rộng module `ai` hiện có (`RecommendationService`, `RecoAttributes`, `RecoWeights`, `ItemProfileService`); lớp mới chỉ khi code mới cần: `RecoSafetyFilter`, `RecoReasonGenerator`, `RecoEventService`, `CareReminderService`, `CoPurchaseScorer`. Không tách `RecommendationService` (khoảng 400 dòng, có 74 đột biến bảo vệ) trừ khi nó phình quá sau S2–S6. Dữ liệu thuộc module khác đi qua interface `module/<m>/api` (Hiến duyệt tự sửa module BE-1 / BE-2, 3/12/2026); mỗi method mới ghi `docs/06` §6b và `docs/07` §11.

**Tech Stack:** Java 21, Spring Boot 3.5, PostgreSQL 17 + Flyway, JUnit 5 + Testcontainers; React 18 + Vite + TypeScript, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-02-ai-personalized-recommendation-design.md` — **§0 là phạm vi và ma trận nghiệm thu, thắng khi mâu thuẫn**.

## Global Constraints (mọi lát)

- Docs tiếng Việt, code và định danh tiếng Anh.
- UI: icon lucide-react, **không emoji**; chỉ 1280 px. Giao diện **không bao giờ viết "an toàn"** (spec §0.2).
- Mock FE **không lỏng hơn BE**, theo thứ tự lỗi của hợp đồng (`docs/api/00-method.md` §3.5). Mock nhân bản engine nên mọi quy tắc lọc / chấm phải có test Vitest song song với test BE.
- Hợp đồng HTTP chỉ sửa ở `docs/api/generator/m_<module>.py`, rồi `python docs/api/generator/generate.py <module> && node docs/api/check-contracts.mjs`; không sửa tay yaml / md sinh ra.
- **Không ghi DB demo 5433** khi chưa có duyệt riêng của Hiến; không tự xóa dữ liệu thử có sẵn.
- Không `git add` rồi để đó (index dùng chung). Cuối mỗi lát: **một** commit qua script `D:/Do-an/.c2-tmp/final2/<lát>-commit.sh` do Hiến chạy; **không** `Co-Authored-By` / "Generated with".
- Máy ít RAM: IT chạy theo nhóm; Vitest `--maxWorkers=2`; không chạy hai Maven song song.
- [CFG] mới chạm 5 chỗ: `ConfigKey`, migration `INSERT INTO system_configs`, bảng `docs/07` §4.6, `FE/.../identity-admin.seed.ts` + số cứng trong `identity-admin.mock.test.ts` (:1209, :1221, :1237, :1239), mock FE.
- Mỗi bộ lọc / công thức mới có bảng đột biến trong ADR của lát. Quy trình: bản sao cô lập `D:/Do-an/.c2-tmp/mut-<lát>/`; ca unit thì `javac` riêng lớp bị đột biến (classpath từ `target/surefire-reports/TEST-*.xml`, thuộc tính `surefire.test.class.path`) rồi chạy JUnit Launcher; ca IT thì `mvn verify -Dit.test=<IT>` trong bản sao; mọi đột biến phải bị bắt, ghi bảng `# | Đột biến | Test đỏ đầu tiên`.
- Ma trận nghiệm thu spec §0.1 là điều kiện "xong": mỗi lát nêu rõ hàng nào của ma trận nó phục vụ và test nào chứng minh.

## Bước 0 của mọi lát

1. `git status --short` sạch phần mình định sửa; `git diff --cached --name-only` rỗng.
2. `git fetch origin && git log --oneline -3 origin/dev`; số V / ADR / BR / era / T dự kiến chưa bị chiếm (`git ls-tree -r --name-only origin/dev BE/src/main/resources/db/migration docs/adr`). Bị chiếm thì lấy số trống kế tiếp và sửa plan.
3. Các số ghim (parity, `ConfigKey`, `ERD_TABLES`) khớp cột "trước lát" ở bảng dưới; lệch thì cập nhật bảng trước.

## Thứ tự và số dự kiến (kiểm lại ở Bước 0 từng lát)

Thứ tự: **S3 → S9 → S4 → S2 → S6 → S0b → S8**; S0a chạy song song từ S3. **Bộ ca vàng được soạn nháp ngay khi bắt đầu S3** (trước khi cài), Hiến duyệt.

| Lát | Phục vụ tiêu chí | T | Flyway | ADR | BR | Parity (trước → sau) | ConfigKey | ERD_TABLES |
|---|---|---|---|---|---|---|---|---|
| S3 dị ứng + lọc | 1, 3 (safetyNotes) | T95 | V69 | 0165 | BR-KH (kế tiếp, `docs/02`), BR-AI-36 | 248 → 250 | 85 | 81 → 82 |
| S9 phiên bản + lý do | 2, 3 | T96 | — | 0166 | BR-AI-37 | 250 | 85 | 82 |
| S4 sự kiện + thống kê | 4 | T97 | V70 | 0167 | BR-AI-38, ST25 | 250 → 252 | 85 → 87 | 82 → 83 |
| S2 nhắc chăm sóc | (giá trị) | T98 | — | 0168 | sửa BR-AI-18, BR-AI-39 | 252 | 87 | 83 |
| S6 đồng xuất hiện | (giá trị) | T99 | V71 | 0169 | BR-AI-40 | 252 | 87 → 89 | 83 |
| S0b ghi 5433 | (demo) | T100 | — | — | — | — | — | — |
| S8 bộ ca vàng + đo | 5 | T101 | — | — | — | — | — | — |

Hợp đồng chéo: I-13… ở `docs/07` §11, hàng #27… ở `docs/06` §6b, theo thứ tự lát. Lát S7 (Gemini diễn đạt lại) **không làm**: hướng phát triển (spec §0).

---

## S3. Dị ứng + bộ lọc an toàn (T95) — tiêu chí 1, 3

- **Từ vựng duy nhất:** enum `Allergen` ở `customer/api` (CHICKEN, BEEF, PORK, FISH, LAMB, DAIRY, EGG, WHEAT, CORN, SOY); `ai` import, không tạo enum thứ hai.
- **Bảng `pet_allergies`** (customer, V69): `pet_id`, `allergen VARCHAR(30)` CHECK, `note VARCHAR(200)`, `recorded_by`, `created_at`, `removed_at`, `removed_by`; unique một phần `(pet_id, allergen) WHERE removed_at IS NULL`. Bỏ dị ứng = **xóa mềm** (nguyên tắc 3 cấm xóa cứng). Thêm BR-KH mới về khai báo dị ứng ở `docs/02` (ưu tiên 1).
- **API customer-v1:** #22 `GET /pets/{petId}/allergies`, #23 `PUT /pets/{petId}/allergies` (CUSTOMER chủ thú + VET). `PetQueryApi.findAllergens(Long petId): Set<Allergen>` riêng, không thêm trường vào `PetProfile` (tránh sửa hàng chục `new PetProfile(` trong test).
- **Phía sản phẩm** (`ai_item_profiles`, V69): `edible BOOLEAN` (null = chưa biết), `ingredients_verified BOOLEAN NOT NULL DEFAULT false`, `ingredient_tags VARCHAR(30)[] NOT NULL DEFAULT '{}'`. `ProfileCriteria.isEmpty()` / `sameAs()` / audit `snapshot()` / mock `empty` kiểm `null`, không kiểm truthy. UC94 form thêm 3 trường.
- **`RecoSafetyFilter`** (mới, `ai/service`): đầu vào (thú có dị nguyên, ứng viên sản phẩm kèm hồ sơ); thứ tự kiểm theo **spec §0.3** (nhãn giao dị nguyên thì ẩn, kể cả `edible=false`; không `edible=false` và chưa xác minh thì ẩn; còn lại hiện); trả (còn lại, `List<SafetyNote(code, count, params)>`). Phản hồi thêm `safetyNotes` (mã + số lượng + câu dựng sẵn). `c_max` tính trước lọc. `findAllergens` vào `trace()`.
- **Gộp từ S1:** "cùng danh mục chỉ tính đơn mua đúng loài" (nạp hồ sơ cho cả sản phẩm đã mua, stub `findByProductIdIn` chỉ trả id được hỏi, IT mèo-hết-hàng-cho-chó), xem Task 4 của plan S1 cũ.
- **Bất biến:** test vét cạn dị nguyên × sản phẩm × {edible, verified, tags} ở BE **và** Vitest trên `ai.mock.ts`; ca dầu gội gắn nhãn dị nguyên (`edible=false` + giao) phải ẩn.
- **FE:** chọn dị ứng ở `PetFormDialog` (chủ thú), hiện ở `PetDetailDrawer` (lễ tân xem), bác sĩ sửa ở `MedicalRecordEditor` cạnh `WeightBox` (`usePetDetail`); UC94 form; `RecommendPage` hiện `safetyNotes`.
- `docs/05-erd.md` thêm bảng; `ERD_TABLES` 82; I-13, §6b #27.

## S9. Phiên bản thuật toán + lý do có cấu trúc (T96) — tiêu chí 2, 3

- Hằng `algorithmVersion` (ví dụ `reco-v2.0`, đổi mỗi khi công thức / luật đổi) và ảnh chụp trọng số đang áp (`wA, wH, wP[, wC]`) trong `RecommendationResponse`; sau này nằm trong sự kiện (S4).
- `RecoReasonGenerator` (mới): `ReasonCode` + tham số → câu dựng từ mẫu. `RecommendedItem.reasons` giữ nguyên (chuỗi, FE cũ chạy tiếp), thêm `reasonCodes: List<ReasonRef(code, params)>`. Chuyển các câu hiện có ở `RecoAttributes` và `RecommendationService` sang đây; giữ nguyên từng chữ để test cũ qua.
- Test: mọi mục có ≥ 1 lý do; mọi tham số có trong dữ kiện đầu vào; cùng đầu vào + `MutableClock` cho phản hồi y hệt; đổi trọng số thì ảnh chụp đổi.

## S4. Sự kiện + thống kê (T97) — tiêu chí 4

- **Bảng `ai_reco_events`** (V70): `customer_id`, `pet_id`, `item_type`, `item_id`, `event_type` (SHOWN / CLICKED / DISMISSED / ADDED_TO_CART), `score`, `reason_codes JSONB`, `algorithm_version`, `weights JSONB`, `created_at`; SHOWN khử trùng lặp theo (thú, mục, ngày).
- **API ai-v1 #15** `POST /me/ai/recommendations/events` (lô ≤ 18, chủ thú); **#16** `GET /ai/reco-stats` (SUPER_MANAGER, chỉ đọc): theo nhóm và `algorithm_version`, trong N ngày: SHOWN, CLICKED, DISMISSED, ADDED_TO_CART, CTR, tỉ lệ ẩn, tỉ lệ thêm giỏ. Tab nhỏ ở trang quản trị AI hiện đúng các số này.
- `RecoEventService` (mới): ghi sự kiện, trả mục đang bị ẩn của thú (vào `trace()`). DISMISSED ẩn mục cho riêng thú đó trong `ai.reco.dismiss_days` (90).
- **[CFG]:** `ai.reco.dismiss_days` (90), `ai.reco.event_retention_days` (365; khóa mới vì `ai.log.retention_days` tối đa 180).
- **ST25 xóa hết hạn:** chép mẫu ST23 (`ChatLogCleanupJob`, `ChatLogCleanupProperties`, `ChatLogCleanupService.deleteExpiredBatch`), chạm `application.yml`, `application-test.yml` (`cron: "-"`), `docker-compose.yml`, `AiJobScheduleIT`. IT của job lấy era **1977**, rồi sửa `CLAUDE.md` thành 1976.
- Không công tắc đồng ý (Hiến, 3/12). PURCHASED / BOOKED chỉ là số suy ra (nối CLICKED với đơn / lịch trong N ngày), không phải sự kiện ghi trực tiếp.
- FE: gửi SHOWN khi hiện, CLICKED khi bấm CTA, ADDED_TO_CART từ nút thêm giỏ khi đến từ trang gợi ý (CTA kèm tham số nguồn), nút "Không phù hợp" (icon `EyeOff`).
- Test: IT dựng số sự kiện đã biết, CTR / tỉ lệ ẩn / tỉ lệ thêm giỏ khớp chính xác theo nhóm và phiên bản.

## S2. Nhắc chăm sóc (T98) — tính năng giá trị

- **Phản hồi:** thêm `reminders: List<CareReminder>`; FE thẻ nhắc đầu trang; nhánh rỗng của `RecommendPage.tsx:92` tính cả nhắc.
- **Không cache:** nhắc phụ thuộc ngày hôm nay, tính ngoài `RecommendationCache` (cache chỉ giữ `byGroup`).
- **Tiêm:** tái dùng `VaccinationSummaryService` (thêm overload nội bộ nhận thú đã kiểm chủ để khỏi đọc thú hai lần); lấy mục OVERDUE / DUE_SOON.
- **Tái khám:** method đọc mới `VisitQueryApi.findPendingFollowUpDate(long petId, LocalDate today): Optional<LocalDate>` (visit, BE-1): bệnh án `locked_at IS NOT NULL`, `follow_up_cancelled_at IS NULL`, ngày trong `DueDateWindow.at(today, REMINDER_FOLLOW_UP_DAYS_BEFORE)`, và **không có Visit mới hơn có dịch vụ loại Khám** (tự dò, theo mẫu `VisitServiceUsageService`). Không sửa hành vi check-in của ST04: check-in chỉ hủy dòng `reminded_at IS NULL`, nên đọc ngây thơ sẽ hiện thẻ sau khi đã tái khám. Ghi lý do vào ADR-0168. Lịch BOOKED nhóm Khám / Tiêm: `AppointmentQueryApi.hasBookedMedical(Long petId)`. **Không** dùng `HealthRecordService.upcomingFollowUpDate` (bỏ qua `cancelled_at`).
- Sinh nhật: `PetProfile.birthDate`, trong 14 ngày tới.
- Thứ tự khẩn: tiêm quá hạn → tái khám → tiêm sắp đến → sinh nhật. Không câu nào nêu thuốc / liều (test chuỗi cấm). Sửa BR-AI-18 (nhắc ≠ gợi ý). I-14, §6b #28.

## S6. Đồng xuất hiện (T99) — tính năng giá trị

- `OrderQueryApi.findCoPurchaseCounts(Collection<Long> anchorProductIds, LocalDate since)` (sales, BE-2): tự nối `o.lines` hai bí danh trên Order PAID, trả (anchor, other, số đơn chung, số đơn có anchor).
- C cho nhóm PRODUCT = max theo anchor đã mua của (đơn chung ÷ đơn có anchor), chỉ khi đơn chung ≥ [CFG] `ai.reco.copurchase_min_support` (3). Trọng số theo spec §0.4: có C thì **0,4 / 0,24 / 0,16 / 0,2** ([CFG] `ai.reco.weight_copurchase` = 0,2, ba trọng số kia nhân (1 − wC)); không đủ ngưỡng thì về đúng 0,5 / 0,3 / 0,2. Lý do "Khách mua {tên A} thường mua thêm" (mã lý do, S9). I-15, §6b #29.

## S0a. Lịch sử nền trên bản sao (song song từ S3)

- `FE/scripts/seed-dev/cli-reco.ts` (gitignored, kiểu `cli-phase2.ts`, gọi API qua `SEED_API_URL`): 3–4 khách, thú khác loài, lượt khám COMPLETED có dịch vụ GROOMING, đơn PAID (cặp mua chung lặp ≥ 3 lần cho S6), mũi tiêm quá hạn / sắp tới, một thú sinh nhật trong 14 ngày, thú có dị ứng.
- Bẫy: tạo lượt khám cần giờ mở cửa, không chạy 23:00–24:00; idempotency kiểu "N tiếp theo" (đếm trước khi tạo); `--check` chạy khô.
- Bản sao: database riêng (ví dụ `petcare_reco`) dựng từ `BE/scripts/demo-db/`; BE chạy cổng riêng (8083).

## S0b. Ghi 5433 (T100)

Sau S6: xin duyệt Hiến, chạy `cli-reco.ts` lên 5433 theo SHARED-CHANGES, dữ liệu gắn nhãn "giả định cho demo", nhập hồ sơ UC94 cho 30–50 sản phẩm (gồm thành phần cho S3).

## S8. Bộ ca vàng + đo (T101) — tiêu chí 5

- Bộ ca vàng 20–30 ca `docs/testcases/reco-golden-set.md`: soạn nháp **ngay khi bắt đầu S3** từ luật nghiệp vụ (không từ thuật toán), Hiến duyệt; thực thi bằng một test BE đọc cùng danh sách. Ngưỡng: 0 vi phạm an toàn; ≥ N / M mục kỳ vọng trong top 6 (N, M chốt khi duyệt).
- Đo offline trên dữ liệu S0a: ghi nhãn "kiểm tra hợp lý", không là bằng chứng chất lượng. Không công bố Precision@K / NDCG.
- Cập nhật `docs/bao-cao/06-phan-he-ai.md`, sơ đồ, ma trận G2-AI (UC92 TC-AI-14…17, UC94 TC-AI-30…35 + ca mới cho dị ứng, ẩn, thống kê). Báo cáo ghi bộ ca vàng là "nhóm lập", không phải bác sĩ thú y thẩm định.

## Hướng phát triển (không làm trong đợt này)

S7 Gemini diễn đạt lại (cần ADR thay nguyên tắc 7 / BR-AI-22, HTTP factory riêng, nhóm rate-limit riêng cho `GET .../recommendations`, sửa `FakeLlmClient`) · giới tính / triệt sản làm tiêu chí hồ sơ · chuỗi cân nặng và BCS · quy kết PURCHASED / BOOKED trực tiếp · đa dạng hóa top 6 · LightFM khi đủ dữ liệu tương tác.
