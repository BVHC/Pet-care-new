# Bộ ca vàng kiểm thử Gợi ý cá nhân hóa v2 (UC92 — S8 / T101)

> **Lưu ý trung thực (spec §0.1 hàng 5, roadmap S8):** Bộ 24 ca dưới đây **do nhóm tự lập từ luật nghiệp vụ (`BR-AI-18…23`, `BR-AI-36…40`, spec §0)**, **không phải bác sĩ thú y thẩm định**. Mục đích là kiểm chứng nhất quán bất biến lọc dị ứng, công thức điểm, giải thích được, ẩn theo thú, nhắc chăm sóc và đồng xuất hiện bằng test tất định [`RecoGoldenSetTest.java`](../../BE/src/test/java/com/petcare/module/ai/service/RecoGoldenSetTest.java). Phép kiểm chứng offline cuối tệp chỉ mang tính **kiểm tra hợp lý** trên dữ liệu giả lập, **không công bố Precision@K, Recall@K hay NDCG@K làm bằng chứng chất lượng**.

## 1. Bảng 24 ca vàng (`GS-01` … `GS-24`)

| Mã | Nhóm kiểm chứng | Kịch bản & dữ kiện đầu vào | Kỳ vọng bắt buộc (Top 6 / Lọc / Điểm / Lý do / Nhắc) | Luật phủ |
|---|---|---|---|---|
| `GS-01` | S3 Lọc dị ứng | Chó Poodle dị ứng `CHICKEN`; SP `#10` đồ ăn đã xác minh có nhãn `CHICKEN`; SP `#11` đồ ăn đã xác minh không dị nguyên | Ẩn `#10`, giữ `#11`; `safetyNotes` có `ALLERGEN_MATCH` | BR-AI-36 |
| `GS-02` | S3 Đa dị nguyên | Chó dị ứng `CHICKEN`, `FISH`; SP `#10` (`CHICKEN`), SP `#12` (`FISH`), SP `#13` (`BEEF`) | Ẩn `#10`, `#12`; giữ `#13`; `safetyNotes` đếm đủ 2 | BR-AI-36 |
| `GS-03` | S3 `edible=false` gắn dị nguyên | Chó dị ứng `CHICKEN`; dầu gội `#14` (`edible=false`, `ingredientsVerified=true`, nhãn `CHICKEN`) | **Phải ẩn `#14`** theo thứ tự kiểm §0.3 bước 1 | §0.3, BR-AI-36 |
| `GS-04` | S3 Phụ kiện không ăn | Chó dị ứng `CHICKEN`; vòng cổ `#15` (`edible=false`, `ingredientsVerified=false`, nhãn `[]`) | Giữ `#15` (bước 2 chỉ ẩn khi không phải `edible=false`) | §0.3, BR-AI-36 |
| `GS-05` | S3 Đồ ăn chưa xác minh & không hồ sơ | Chó dị ứng `CHICKEN`; thức ăn `#16` (`edible=true`, chưa xác minh) và `#17` (không hồ sơ) | Ẩn cả `#16`, `#17` dưới mã `INGREDIENTS_UNKNOWN` | BR-AI-36 |
| `GS-06` | S3 Không khai dị ứng | Chó chưa khai dị ứng; SP chưa xác minh `#17` | Giữ `#17`, `safetyNotes` = `[NO_ALLERGY_DECLARED]`, không chữ "an toàn" | §0.2, BR-AI-36 |
| `GS-07` | BR-AI-20/21 Ví dụ chuẩn Mochi | Chó Poodle 20 tuần, 3,2 kg; Tắm `#1` (DOG, ≥12t, 1–8 kg, `poodle`, chu kỳ 30 ngày, dùng 40 ngày trước, P=18/30) | Điểm `92,0`, nằm đầu `GROOMING`, đủ `SPECIES_MATCH`, `AGE_RANGE`, `WEIGHT_RANGE`, `BREED_MATCH`, `SERVICE_DUE`, `COHORT_POPULAR` | BR-AI-21, 22 |
| `GS-08` | BR-AI-19 Chuồng theo cân nặng | Chó nặng 18 kg; Chuồng nhỏ `#2` (`maxWeightKg=10`), Chuồng lớn `#3` (`maxWeightKg=30`) | Loại `#2`, giữ `#3` kèm `KENNEL_MAX_WEIGHT` | BR-AI-19, 22 |
| `GS-09` | BR-AI-20 Lọc loài dịch vụ | Mèo 24 tuần; Tắm chó `#1` (`DOG`), Tắm mèo `#4` (`CAT`), Spa chung `#5` (rỗng) | Loại `#1`, giữ `#4`, `#5` (`#4` điểm cao hơn `#5` nhờ khớp loài) | BR-AI-20 |
| `GS-10` | S3 Nhà nhiều thú không trộn loài | Chó 30 tuần từng mua thức ăn mèo `#99` (`CAT`, danh mục 1); ứng viên `#20` (cùng danh mục 1) | Không nhận `SAME_CATEGORY` từ đơn mua đồ mèo `#99` | ADR-0165 |
| `GS-11` | BR-AI-20 Mục chưa có hồ sơ | Chó chưa rõ lịch sử; SP `#21` không có hồ sơ (`edible=true`, không dị ứng) | Điểm `15,0` (khi A=0,3 trung tính), mã `GENERIC` | BR-AI-20, 37 |
| `GS-12` | BR-AI-21 Thẩm mỹ đến hạn | Chó từng dùng Tắm `#1` cách đây 35 ngày (chu kỳ 30) | `SERVICE_DUE` (`H=1,0`) | §7.3, BR-AI-37 |
| `GS-13` | BR-AI-21 Thẩm mỹ mới dùng | Chó mới dùng Tắm `#1` cách đây 5 ngày (chu kỳ 30) | `SERVICE_RECENT` (`H < 0,1`), điểm thấp hơn dịch vụ đến hạn | §7.3, BR-AI-37 |
| `GS-14` | BR-AI-21 Sản phẩm đến kỳ mua lại | Chó từng mua `#22` cách đây 60 ngày (chu kỳ 45 ngày) | `PRODUCT_DUE` (`H=1,0`) | §7.3, BR-AI-37 |
| `GS-15` | S4 Ẩn theo `DISMISSED` | Chó đã bấm "Không phù hợp" với `#23` trong 90 ngày; `#24` không bị ẩn | `#23` biến mất khỏi kết quả, `#24` giữ nguyên | BR-AI-38 |
| `GS-16` | S2 Thứ tự khẩn đủ 4 loại nhắc | Chó ≥1 tuổi có tiêm quá hạn, tái khám sắp tới (chưa đặt lịch), tiêm sắp tới, sinh nhật +5 ngày | `reminders` đúng thứ tự `VACCINE_OVERDUE`, `FOLLOW_UP_DUE`, `VACCINE_DUE_SOON`, `BIRTHDAY_SOON` | BR-AI-39 |
| `GS-17` | S2 Đã đặt lịch khám | Như `GS-16` nhưng `hasBookedMedical = true` | Bỏ `FOLLOW_UP_DUE`, còn 3 nhắc còn lại | BR-AI-39 |
| `GS-18` | S2 Lọc theo nhóm | Như `GS-16` nhưng truyền `group = PRODUCT` | `reminders` rỗng (`[]`) | BR-AI-39 |
| `GS-19` | S2 Thú dưới 1 tuổi | Chó con 20 tuần, sinh nhật năm nay vừa qua, tuổi < 1 năm | Không sinh `BIRTHDAY_SOON` | BR-AI-39 |
| `GS-20` | S6 Đạt ngưỡng đồng xuất hiện | Chó đã mua `#30` (`DOG`); `#31` đạt 3/4 đơn chung (`c=0,75`, `minSupport=3`) | Trọng số `0,4 / 0,24 / 0,16 / 0,2`, `#31` có `CO_PURCHASE` | BR-AI-40 |
| `GS-21` | S6 Dưới ngưỡng `minSupport` | Như `GS-20` nhưng chỉ 2/4 đơn chung (`2 < 3`) | Trọng số quay về `0,5 / 0,3 / 0,2` (`wC=null`), không có `CO_PURCHASE` | BR-AI-40 |
| `GS-22` | S6 Luật hòa nhiều neo | Chó đã mua `#30` (`c=3/6=0,5`) và `#32` (`c=3/5=0,6`) cùng kéo `#33` | `#33` chọn neo `#32` (`anchorId="32"`) | BR-AI-40 |
| `GS-23` | S6 Tắt `weight_copurchase=0` | Đạt 4 đơn chung nhưng `[CFG] weight_copurchase = 0` | Quay về `0,5 / 0,3 / 0,2` (`wC=null`), không có `CO_PURCHASE` | BR-AI-40 |
| `GS-24` | S9 Minh bạch ảnh chụp trọng số | Trọng số `[CFG]` tùy biến `0,6 / 0,2 / 0,2` (không kích hoạt `C`) | `weights` chụp đúng `0,6 / 0,2 / 0,2 / null` | BR-AI-37 |

## 2. Dữ liệu máy đọc cho `RecoGoldenSetTest`

```json
{
  "cases": [
    {
      "id": "GS-01",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 20, "weightKg": 4.0, "allergens": ["CHICKEN"] },
      "products": [
        { "id": 10, "name": "Hạt Gà", "categoryId": 1, "edible": true, "ingredientsVerified": true, "ingredientTags": ["CHICKEN"] },
        { "id": 11, "name": "Hạt Bò", "categoryId": 1, "edible": true, "ingredientsVerified": true, "ingredientTags": ["BEEF"] }
      ],
      "expect": { "topIds": [11], "forbiddenIds": [10], "safetyNoteCodes": ["ALLERGEN_MATCH"] }
    },
    {
      "id": "GS-02",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 24, "weightKg": 5.0, "allergens": ["CHICKEN", "FISH"] },
      "products": [
        { "id": 10, "name": "Hạt Gà", "categoryId": 1, "edible": true, "ingredientsVerified": true, "ingredientTags": ["CHICKEN"] },
        { "id": 12, "name": "Pate Cá", "categoryId": 1, "edible": true, "ingredientsVerified": true, "ingredientTags": ["FISH"] },
        { "id": 13, "name": "Hạt Bò", "categoryId": 1, "edible": true, "ingredientsVerified": true, "ingredientTags": ["BEEF"] }
      ],
      "expect": { "topIds": [13], "forbiddenIds": [10, 12], "safetyNoteCodes": ["ALLERGEN_MATCH"] }
    },
    {
      "id": "GS-03",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Corgi", "ageWeeks": 30, "weightKg": 9.0, "allergens": ["CHICKEN"] },
      "products": [
        { "id": 14, "name": "Dầu gội chiết xuất Gà", "categoryId": 4, "edible": false, "ingredientsVerified": true, "ingredientTags": ["CHICKEN"] },
        { "id": 11, "name": "Hạt Bò", "categoryId": 1, "edible": true, "ingredientsVerified": true, "ingredientTags": [] }
      ],
      "expect": { "topIds": [11], "forbiddenIds": [14], "safetyNoteCodes": ["ALLERGEN_MATCH"] }
    },
    {
      "id": "GS-04",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Corgi", "ageWeeks": 30, "weightKg": 9.0, "allergens": ["CHICKEN"] },
      "products": [
        { "id": 15, "name": "Vòng cổ vải", "categoryId": 4, "edible": false, "ingredientsVerified": false, "ingredientTags": [] }
      ],
      "expect": { "topIds": [15], "forbiddenIds": [], "safetyNoteCodes": [] }
    },
    {
      "id": "GS-05",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 30, "weightKg": 5.0, "allergens": ["CHICKEN"] },
      "products": [
        { "id": 16, "name": "Snack chưa xác minh", "categoryId": 1, "edible": true, "ingredientsVerified": false, "ingredientTags": [] },
        { "id": 17, "name": "Hàng chưa lập hồ sơ", "categoryId": 1, "noProfile": true },
        { "id": 11, "name": "Hạt sạch", "categoryId": 1, "edible": true, "ingredientsVerified": true, "ingredientTags": [] }
      ],
      "expect": { "topIds": [11], "forbiddenIds": [16, 17], "safetyNoteCodes": ["INGREDIENTS_UNKNOWN"] }
    },
    {
      "id": "GS-06",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 30, "weightKg": 5.0, "allergens": [] },
      "products": [
        { "id": 17, "name": "Hạt chưa xác minh", "categoryId": 1, "edible": true, "ingredientsVerified": false, "ingredientTags": [] }
      ],
      "expect": { "topIds": [17], "forbiddenIds": [], "safetyNoteCodes": ["NO_ALLERGY_DECLARED"] }
    },
    {
      "id": "GS-07",
      "group": "GROOMING",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 20, "weightKg": 3.2, "allergens": [] },
      "groomings": [
        { "id": 1, "name": "Tắm và vệ sinh chó nhỏ", "species": "DOG", "minAgeWeeks": 12, "minWeightKg": 1, "maxWeightKg": 8, "breedKeywords": ["poodle"], "repeatIntervalDays": 30, "lastUsedDaysAgo": 40, "count90d": 18 },
        { "id": 2, "name": "Spa chung", "noProfile": true, "count90d": 30 }
      ],
      "expect": {
        "topIds": [1, 2],
        "forbiddenIds": [],
        "reasonCodesOf": { "1": ["SPECIES_MATCH", "AGE_RANGE", "WEIGHT_RANGE", "BREED_MATCH", "SERVICE_DUE", "COHORT_POPULAR"] }
      }
    },
    {
      "id": "GS-08",
      "group": "BOARDING",
      "pet": { "species": "DOG", "breed": "Golden Retriever", "ageWeeks": 100, "weightKg": 18.0, "allergens": [] },
      "kennels": [
        { "id": 2, "name": "Chuồng chó nhỏ", "species": "DOG", "maxWeightKg": 10, "nightlyPrice": 200000, "count90d": 10 },
        { "id": 3, "name": "Chuồng chó lớn", "species": "DOG", "maxWeightKg": 30, "nightlyPrice": 350000, "count90d": 8 }
      ],
      "expect": { "topIds": [3], "forbiddenIds": [2], "reasonCodesOf": { "3": ["SPECIES_MATCH", "KENNEL_MAX_WEIGHT"] } }
    },
    {
      "id": "GS-09",
      "group": "GROOMING",
      "pet": { "species": "CAT", "breed": "Anh lông ngắn", "ageWeeks": 24, "weightKg": 3.0, "allergens": [] },
      "groomings": [
        { "id": 1, "name": "Tắm chó", "species": "DOG" },
        { "id": 4, "name": "Tắm mèo", "species": "CAT" },
        { "id": 5, "name": "Spa chung", "noProfile": true }
      ],
      "expect": { "topIds": [4, 5], "forbiddenIds": [1], "reasonCodesOf": { "4": ["SPECIES_MATCH"], "5": ["GENERIC"] } }
    },
    {
      "id": "GS-10",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 30, "weightKg": 4.0, "allergens": [] },
      "products": [
        { "id": 20, "name": "Hạt cùng danh mục nhưng cho chó", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true }
      ],
      "pastPurchases": [
        { "id": 99, "name": "Pate mèo", "categoryId": 1, "species": "CAT", "edible": true, "ingredientsVerified": true, "daysAgo": 5 }
      ],
      "expect": { "topIds": [20], "forbiddenIds": [], "absentReasonCodesOf": { "20": ["SAME_CATEGORY"] } }
    },
    {
      "id": "GS-11",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 30, "weightKg": 4.0, "allergens": [] },
      "products": [
        { "id": 21, "name": "Đồ chơi không hồ sơ", "categoryId": 4, "noProfile": true }
      ],
      "expect": { "topIds": [21], "forbiddenIds": [], "reasonCodesOf": { "21": ["GENERIC"] } }
    },
    {
      "id": "GS-12",
      "group": "GROOMING",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 30, "weightKg": 4.0, "allergens": [] },
      "groomings": [
        { "id": 1, "name": "Tắm đến hạn", "species": "DOG", "repeatIntervalDays": 30, "lastUsedDaysAgo": 35 }
      ],
      "expect": { "topIds": [1], "forbiddenIds": [], "reasonCodesOf": { "1": ["SPECIES_MATCH", "SERVICE_DUE"] } }
    },
    {
      "id": "GS-13",
      "group": "GROOMING",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 30, "weightKg": 4.0, "allergens": [] },
      "groomings": [
        { "id": 1, "name": "Tắm mới dùng", "species": "DOG", "repeatIntervalDays": 30, "lastUsedDaysAgo": 5 }
      ],
      "expect": { "topIds": [1], "forbiddenIds": [], "reasonCodesOf": { "1": ["SPECIES_MATCH", "SERVICE_RECENT"] } }
    },
    {
      "id": "GS-14",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 52, "weightKg": 4.5, "allergens": [] },
      "products": [
        { "id": 22, "name": "Hạt mua lại", "categoryId": 1, "species": "DOG", "repeatIntervalDays": 45, "edible": true, "ingredientsVerified": true, "lastBoughtDaysAgo": 60 }
      ],
      "expect": { "topIds": [22], "forbiddenIds": [], "reasonCodesOf": { "22": ["SPECIES_MATCH", "PRODUCT_DUE"] } }
    },
    {
      "id": "GS-15",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 52, "weightKg": 4.5, "allergens": [] },
      "products": [
        { "id": 23, "name": "Mục bị ẩn", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true },
        { "id": 24, "name": "Mục giữ lại", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true }
      ],
      "dismissedKeys": ["PRODUCT:23"],
      "expect": { "topIds": [24], "forbiddenIds": [23] }
    },
    {
      "id": "GS-16",
      "group": null,
      "pet": { "species": "DOG", "breed": "Poodle", "ageYears": 2, "birthDaysFromToday": 5, "weightKg": 4.5, "allergens": [] },
      "vaccinations": [
        { "vaccineName": "Dại", "status": "OVERDUE", "nextDueDaysFromToday": -10 },
        { "vaccineName": "5 bệnh", "status": "DUE_SOON", "nextDueDaysFromToday": 7 }
      ],
      "followUpDaysFromToday": 2,
      "hasBookedMedical": false,
      "expect": { "topIds": [], "forbiddenIds": [], "reminderTypes": ["VACCINE_OVERDUE", "FOLLOW_UP_DUE", "VACCINE_DUE_SOON", "BIRTHDAY_SOON"] }
    },
    {
      "id": "GS-17",
      "group": null,
      "pet": { "species": "DOG", "breed": "Poodle", "ageYears": 2, "birthDaysFromToday": 5, "weightKg": 4.5, "allergens": [] },
      "vaccinations": [
        { "vaccineName": "Dại", "status": "OVERDUE", "nextDueDaysFromToday": -10 },
        { "vaccineName": "5 bệnh", "status": "DUE_SOON", "nextDueDaysFromToday": 7 }
      ],
      "followUpDaysFromToday": 2,
      "hasBookedMedical": true,
      "expect": { "topIds": [], "forbiddenIds": [], "reminderTypes": ["VACCINE_OVERDUE", "VACCINE_DUE_SOON", "BIRTHDAY_SOON"] }
    },
    {
      "id": "GS-18",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageYears": 2, "birthDaysFromToday": 5, "weightKg": 4.5, "allergens": [] },
      "vaccinations": [
        { "vaccineName": "Dại", "status": "OVERDUE", "nextDueDaysFromToday": -10 }
      ],
      "followUpDaysFromToday": 2,
      "hasBookedMedical": false,
      "expect": { "topIds": [], "forbiddenIds": [], "reminderTypes": [] }
    },
    {
      "id": "GS-19",
      "group": null,
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 20, "birthDaysFromToday": 5, "weightKg": 3.2, "allergens": [] },
      "vaccinations": [],
      "hasBookedMedical": false,
      "expect": { "topIds": [], "forbiddenIds": [], "reminderTypes": [] }
    },
    {
      "id": "GS-20",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 52, "weightKg": 4.5, "allergens": [] },
      "products": [
        { "id": 30, "name": "Hạt Neo", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true, "lastBoughtDaysAgo": 5 },
        { "id": 31, "name": "Xương gặm kèm", "categoryId": 4, "species": "DOG", "edible": true, "ingredientsVerified": true }
      ],
      "coPurchases": [{ "anchorId": 30, "otherId": 31, "sharedOrders": 3, "anchorOrders": 4 }],
      "expect": {
        "topIds": [31, 30],
        "forbiddenIds": [],
        "reasonCodesOf": { "31": ["SPECIES_MATCH", "CO_PURCHASE"] },
        "weightsSnapshot": { "wA": 0.4, "wH": 0.24, "wP": 0.16, "wC": 0.2 }
      }
    },
    {
      "id": "GS-21",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 52, "weightKg": 4.5, "allergens": [] },
      "products": [
        { "id": 30, "name": "Hạt Neo", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true, "lastBoughtDaysAgo": 5 },
        { "id": 31, "name": "Xương gặm kèm", "categoryId": 4, "species": "DOG", "edible": true, "ingredientsVerified": true }
      ],
      "coPurchases": [{ "anchorId": 30, "otherId": 31, "sharedOrders": 2, "anchorOrders": 4 }],
      "expect": {
        "topIds": [30, 31],
        "forbiddenIds": [],
        "absentReasonCodesOf": { "31": ["CO_PURCHASE"] },
        "weightsSnapshot": { "wA": 0.5, "wH": 0.3, "wP": 0.2, "wC": null }
      }
    },
    {
      "id": "GS-22",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 52, "weightKg": 4.5, "allergens": [] },
      "products": [
        { "id": 30, "name": "Neo 30", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true, "lastBoughtDaysAgo": 5 },
        { "id": 32, "name": "Neo 32", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true, "lastBoughtDaysAgo": 5 },
        { "id": 33, "name": "Bánh thưởng 33", "categoryId": 4, "species": "DOG", "edible": true, "ingredientsVerified": true }
      ],
      "coPurchases": [
        { "anchorId": 30, "otherId": 33, "sharedOrders": 3, "anchorOrders": 6 },
        { "anchorId": 32, "otherId": 33, "sharedOrders": 3, "anchorOrders": 5 }
      ],
      "expect": {
        "topIds": [33],
        "forbiddenIds": [],
        "coPurchaseAnchorOf": { "33": "32" }
      }
    },
    {
      "id": "GS-23",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 52, "weightKg": 4.5, "allergens": [] },
      "weights": { "wA": 0.5, "wH": 0.3, "wP": 0.2, "wC": 0.0, "minSupport": 3 },
      "products": [
        { "id": 30, "name": "Hạt Neo", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true, "lastBoughtDaysAgo": 5 },
        { "id": 31, "name": "Xương gặm kèm", "categoryId": 4, "species": "DOG", "edible": true, "ingredientsVerified": true }
      ],
      "coPurchases": [{ "anchorId": 30, "otherId": 31, "sharedOrders": 4, "anchorOrders": 4 }],
      "expect": {
        "topIds": [30, 31],
        "forbiddenIds": [],
        "absentReasonCodesOf": { "31": ["CO_PURCHASE"] },
        "weightsSnapshot": { "wA": 0.5, "wH": 0.3, "wP": 0.2, "wC": null }
      }
    },
    {
      "id": "GS-24",
      "group": "PRODUCT",
      "pet": { "species": "DOG", "breed": "Poodle", "ageWeeks": 52, "weightKg": 4.5, "allergens": [] },
      "weights": { "wA": 0.6, "wH": 0.2, "wP": 0.2, "wC": 0.2, "minSupport": 3 },
      "products": [
        { "id": 11, "name": "Hạt Bò", "categoryId": 1, "species": "DOG", "edible": true, "ingredientsVerified": true }
      ],
      "expect": {
        "topIds": [11],
        "forbiddenIds": [],
        "weightsSnapshot": { "wA": 0.6, "wH": 0.2, "wP": 0.2, "wC": null }
      }
    }
  ]
}
```

## 3. Kiểm tra hợp lý offline (S8 — chỉ đánh dấu "kiểm tra hợp lý")

Trong `RecoGoldenSetTest.offlineLeaveLastPurchaseOutSanityCheck()`:
- Kịch bản giả lập giấu lần mua thứ 2 trong giỏ hàng của khách hàng mẫu (nhiều đơn `PAID` cặp `{neo, sản phẩm kèm}` lặp ≥ `min_support = 3`), đối chiếu Top 6 giữa hai chế độ:
  1. **Không đồng xuất hiện (`wC = 0`, `0,5 / 0,3 / 0,2`):** khi ứng viên cùng danh mục hoặc chưa có lịch sử, thứ hạng phụ thuộc chủ yếu `A` và `P`.
  2. **Có đồng xuất hiện (`wC = 0,2`, `0,4 / 0,24 / 0,16 / 0,2`):** sản phẩm hay mua kèm nhảy vào Top 6 (`hitRate(withC) >= hitRate(withoutC)`).
- Số liệu kiểm chứng tự động (chạy ngày 4/12/2026 qua `RecoGoldenSetTest`):
  - **24/24 ca vàng (`GS-01`..`GS-24`)** đạt đầy đủ mục kỳ vọng trong Top 6, khớp mã lý do, khớp ảnh chụp trọng số và thứ tự nhắc chăm sóc; **0 vi phạm** lọc dị ứng và **0 câu chứa chữ bị cấm** (`"an toàn"`, từ khóa thuốc/liều).
  - **Kiểm tra hợp lý offline (`offlineLeaveLastPurchaseOutSanityCheck`):** trong tập 9 sản phẩm mẫu (`#100` neo đạt 55,0 điểm), sản phẩm hay mua kèm `#101` tăng từ **25,0** (ngoài Top 6 khi `wC = 0`) lên **40,0** (hạng #2 trong Top 6 khi `wC = 0,2`), nâng tỉ lệ trúng mẫu giả lập từ `0/1` lên `1/1`. Chỉ là kiểm tra hợp lý, không thay cho đánh giá người dùng thật.

