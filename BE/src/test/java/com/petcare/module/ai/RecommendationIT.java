package com.petcare.module.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.AiReadFixtures;
import com.petcare.module.appointment.AppointmentItSupport;
import com.petcare.module.identity.service.SessionService;
import com.petcare.platform.config.TimeConfig;
import com.petcare.support.MutableClock;

/**
 * Gợi ý cá nhân hóa UC92 qua HTTP, trên Postgres thật với các {@code *QueryApi} thật của AI-0 (ai-v1 #4
 * {@code GET /me/ai/pets/{petId}/recommendations}; BR-AI-18…23, 07 §7; docs/adr/0133). Embedding và LLM giả để kiểm
 * <b>không bao giờ</b> được gọi (UC92 không dùng LLM). Bộ nhớ đệm là bean thật (10 phút): kiểm quyền sở hữu sau khi chuyển
 * chủ và khóa cache theo cân nặng đều phải đúng ngay cả khi cache đang nóng. Chỉ khẳng định trên id do chính test tạo.
 * Era <b>năm 2044</b>.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RecommendationIT.TestBeans.class})
class RecommendationIT {

    private static final String TAG = "RecommendationIT";
    private static final Instant T0 = Instant.parse("2044-03-10T03:00:00Z");
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {
    };

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(T0);
        }

        @Bean
        @Primary
        FakeEmbeddingClient fakeEmbeddingClient() {
            return new FakeEmbeddingClient();
        }

        @Bean
        @Primary
        FakeLlmClient fakeLlmClient() {
            return new FakeLlmClient();
        }
    }

    private record Customer(long accountId, long customerId, String token) {
    }

    @Autowired
    private TestRestTemplate http;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MutableClock clock;
    @Autowired
    private FakeEmbeddingClient embeddings;
    @Autowired
    private FakeLlmClient llm;
    @Autowired
    private SessionService sessions;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiReadFixtures fx;
    private AppointmentItSupport support;
    private long branch;
    private final List<Long> profiledServices = new ArrayList<>();
    private final List<Long> profiledProducts = new ArrayList<>();

    @BeforeEach
    void setUp() {
        clock.set(T0);
        embeddings.reset();
        llm.reset();
        fx = new AiReadFixtures(jdbc, transactionManager);
        support = new AppointmentItSupport(jdbc);
        branch = fx.branch(TAG + " ", "ACTIVE", false);
    }

    @AfterEach
    void tearDown() {
        profiledServices.forEach(id -> jdbc.update("DELETE FROM ai_item_profiles WHERE service_id = ?", id));
        profiledProducts.forEach(id -> jdbc.update("DELETE FROM ai_item_profiles WHERE product_id = ?", id));
        fx.cleanup();
        support.cleanUp();
    }

    // ================================================================ ví dụ tính tay 07 §7.3

    /**
     * Mochi: chó poodle, 20 tuần, 3,2 kg. Cùng tỉ lệ 18/30 và 15/30 của §7.3 nhưng thu nhỏ còn 6/10 và 5/10 (cùng P = 0,6 và
     * 0,5) để khỏi dựng 63 lượt khám; dịch vụ "Cạo vôi răng" đóng vai mục có 10/10 làm c_max.
     */
    @Test
    void workedExampleThroughTheRealQueryApisGives92ThenTheNeutralItemsAndNeverCallsTheProviders() {
        Customer owner = customer("Chủ Mochi");
        Customer other = customer("Chủ khác");
        long mochi = fx.pet(owner.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, "Poodle");
        fx.weight(mochi, "3.2", "2044-03-01T00:00:00Z");
        long bath = groomingService("Tắm & vệ sinh chó nhỏ");
        long bigCut = groomingService("Cắt tỉa lông chó lớn");
        long spa = groomingService("Spa thư giãn");
        long dental = groomingService("Cạo vôi răng");
        profileOfService(bath, "DOG", 12, null, "1", "8", "poodle", 30);
        profileOfService(bigCut, "DOG", null, null, "15", null, null, null);
        // Cohort (DOG, JUNIOR): Mochi dùng "Tắm" 40 ngày trước + 5 thú con khác; 5 lượt "Spa"; 10 lượt "Cạo vôi răng".
        completedVisit(owner.customerId(), mochi, bath, today().minusDays(40));
        for (int i = 0; i < 5; i++) {
            completedVisit(other.customerId(), puppyOf(other), bath, today().minusDays(10));
            completedVisit(other.customerId(), puppyOf(other), spa, today().minusDays(10));
        }
        for (int i = 0; i < 10; i++) {
            completedVisit(other.customerId(), puppyOf(other), dental, today().minusDays(10));
        }

        Map<String, Object> data = data(get(owner.token(), path(mochi, "")));
        assertThat(data).containsEntry("algorithmVersion", "reco-v2.0");
        assertThat((Map<String, Object>) data.get("weights"))
                .containsKeys("wA", "wH", "wP", "wC");
        List<Map<String, Object>> groom = items(data).stream()
                .filter(i -> "GROOMING".equals(i.get("group"))).toList();
        assertThat(groom).allSatisfy(i -> assertThat((List<?>) i.get("reasonCodes")).isNotEmpty());

        List<Map<String, Object>> items = items(data);
        assertThat(ids(items)).as("92,0 → 47,0 → 37,0; \"Cắt tỉa lông chó lớn\" bị loại (3,2 kg < 15 kg)")
                .containsExactly(bath, dental, spa);
        assertThat(items).extracting(i -> String.valueOf(i.get("score"))).containsExactly("92.0", "47.0", "37.0");
        assertThat(items.get(0)).containsEntry("group", "GROOMING").containsEntry("itemType", "SERVICE")
                .containsEntry("priceIsFrom", true).containsEntry("price", 120000);
        assertThat(reasons(items.get(0))).contains("Phù hợp cân nặng 1–8 kg", "Đã 40 ngày kể từ lần dùng gần nhất",
                "Nhiều chủ chó con chọn");
        assertThat(embeddings.calls()).isZero();
        assertThat(llm.calls()).isEmpty();
    }

    @Test
    void changingTheWeightChangesTheListEvenWhileTheCacheIsWarm() {
        Customer owner = customer("Chủ Mochi");
        long mochi = fx.pet(owner.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, "Poodle");
        fx.weight(mochi, "3.2", "2044-03-01T00:00:00Z");
        long small = groomingService("Cho chó nhỏ");
        long big = groomingService("Cho chó lớn");
        profileOfService(small, "DOG", null, null, "1", "8", null, null);
        profileOfService(big, "DOG", null, null, "15", null, null, null);

        List<Long> light = ids(items(data(get(owner.token(), path(mochi, "")))));
        List<Long> lightAgain = ids(items(data(get(owner.token(), path(mochi, "")))));
        fx.weight(mochi, "30", "2044-03-08T00:00:00Z");
        List<Long> heavy = ids(items(data(get(owner.token(), path(mochi, "")))));

        assertThat(light).contains(small).doesNotContain(big);
        assertThat(lightAgain).isEqualTo(light);
        assertThat(heavy).as("30 kg: mục chó lớn xuất hiện, mục ≤ 8 kg bị loại").contains(big).doesNotContain(small);
    }

    // ================================================================ BR-AI-18, 19

    @Test
    void neverRecommendsDrugsVaccinesMedicalServicesOrUnavailableItems() {
        Customer owner = customer("Chủ");
        long pet = fx.pet(owner.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, null);
        long groom = groomingService("Tắm");
        long notEnabled = fx.service("GROOMING", true);
        long medical = fx.service("MEDICAL", true);
        fx.branchService(branch, medical, true);
        long goods = stockedProduct("GOODS", false);
        long noStock = fx.product("GOODS", false, true);
        long drug = stockedProduct("DRUG", true);
        long otcDrug = stockedProduct("DRUG", false);
        long vaccine = stockedProduct("VACCINE", false);

        Map<String, Object> data = data(get(owner.token(), path(pet, "?limit=12")));

        // Dịch vụ và sản phẩm có hai dãy id riêng nên so từng loại, không so lẫn.
        List<Map<String, Object>> shown = items(data);
        assertThat(idsOf(shown, "SERVICE")).contains(groom).doesNotContain(notEnabled, medical);
        assertThat(idsOf(shown, "PRODUCT")).contains(goods).doesNotContain(noStock, drug, otcDrug, vaccine);
    }

    @Test
    void kennelsMustMatchTheSpeciesAndTheWeightOfThePet() {
        Customer owner = customer("Chủ");
        long pet = fx.pet(owner.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, null);
        fx.weight(pet, "3.2", "2044-03-01T00:00:00Z");
        long fits = kennel("DOG", "5.00");
        long exact = kennel("DOG", "3.20");
        long tooSmall = kennel("DOG", "3.00");
        long forCats = kennel("CAT", "10.00");

        List<Map<String, Object>> items = items(data(get(owner.token(), path(pet, "?group=BOARDING&limit=12"))));

        assertThat(ids(items)).contains(fits, exact).doesNotContain(tooSmall, forCats);
        assertThat(items).allSatisfy(i -> assertThat(i).containsEntry("group", "BOARDING").containsEntry("priceUnit", "đêm"));
    }

    // ================================================================ BR-AI-11, 18: quyền

    @Test
    void aPetThatChangedOwnerIsNotFoundForTheFormerOwnerEvenWithAWarmCache() {
        Customer former = customer("Chủ cũ");
        Customer current = customer("Chủ mới");
        long pet = fx.pet(former.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, null);
        groomingService("Tắm");
        assertThat(get(former.token(), path(pet, "")).getStatusCode().value()).isEqualTo(200);

        fx.movePet(pet, current.customerId());

        assertThat(get(former.token(), path(pet, "")).getStatusCode().value()).isEqualTo(404);
        assertThat(get(current.token(), path(pet, "")).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void aPetOfAnotherCustomerAndAnUnknownPetAreBothNotFoundAndADeceasedPetIsRejectedForItsOwnerOnly() {
        Customer a = customer("Khách A");
        Customer b = customer("Khách B");
        long rocky = fx.pet(b.customerId(), "Rocky", "DOG", today().minusYears(3), null, null);
        long gone = fx.pet(a.customerId(), "Mochi", "DOG", today().minusYears(5), today().minusDays(3), null);

        ResponseEntity<Map<String, Object>> others = get(a.token(), path(rocky, ""));
        ResponseEntity<Map<String, Object>> unknown = get(a.token(), path(AiReadFixtures.next(), ""));
        ResponseEntity<Map<String, Object>> deceased = get(a.token(), path(gone, ""));
        ResponseEntity<Map<String, Object>> deceasedOfOther = get(b.token(), path(gone, ""));

        assertThat(others.getStatusCode().value()).isEqualTo(404);
        assertThat(unknown.getStatusCode().value()).isEqualTo(404);
        assertThat(others.getBody().get("message")).isEqualTo("Không tìm thấy thú cưng #" + rocky);
        assertThat(deceased.getStatusCode().value()).isEqualTo(400);
        assertThat((String) deceased.getBody().get("message")).contains("BR-KH-05");
        assertThat(deceasedOfOther.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void aCustomerTokenIsRequiredAndABadLimitOrGroupIs400() {
        Customer a = customer("Khách A");
        long pet = fx.pet(a.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, null);
        String admin = login(support.staff("ADMIN", null));

        assertThat(get(null, path(pet, "")).getStatusCode().value()).isEqualTo(401);
        assertThat(get(admin, path(pet, "")).getStatusCode().value()).isEqualTo(403);
        for (String bad : List.of("?limit=0", "?limit=13", "?limit=abc", "?group=BOGUS")) {
            ResponseEntity<Map<String, Object>> response = get(a.token(), path(pet, bad));
            assertThat(response.getStatusCode().value()).as(bad).isEqualTo(400);
        }
        assertThat(get(a.token(), path(pet, "?limit=1")).getStatusCode().value()).isEqualTo(200);
        assertThat(get(a.token(), path(pet, "?limit=12")).getStatusCode().value()).isEqualTo(200);
        assertThat(embeddings.calls()).isZero();
        assertThat(llm.calls()).isEmpty();
    }

    // ================================================================ S3: dị ứng & cùng danh mục theo loài

    @Test
    @SuppressWarnings("unchecked")
    void aDeclaredAllergyHidesTheTaggedAndTheUnverifiedFoodButKeepsTheToyAndTheVerifiedFood() {
        Customer owner = customer("Chủ dị ứng");
        long pet = fx.pet(owner.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, null);
        long chicken = stockedProduct("GOODS", false);
        profileOfProduct(chicken, null, true, true, "CHICKEN");
        long unknown = stockedProduct("GOODS", false);
        long toy = stockedProduct("GOODS", false);
        profileOfProduct(toy, null, false, false);
        long safe = stockedProduct("GOODS", false);
        profileOfProduct(safe, null, true, true);

        putAllergies(owner.token(), pet, "CHICKEN");
        Map<String, Object> body = data(get(owner.token(), path(pet, "?group=PRODUCT&limit=12")));
        List<Long> productIds = idsOf(items(body), "PRODUCT");
        assertThat(productIds).contains(toy, safe).doesNotContain(chicken, unknown);

        List<Map<String, Object>> notes = (List<Map<String, Object>>) body.get("safetyNotes");
        assertThat(notes).anySatisfy(n -> {
            assertThat(n.get("code")).isEqualTo("ALLERGEN_MATCH");
            assertThat((Map<String, Object>) n.get("params")).containsEntry("allergens", "Gà");
        });
        assertThat(notes).anySatisfy(n -> assertThat(n.get("code")).isEqualTo("INGREDIENTS_UNKNOWN"));
    }

    @Test
    void removingTheAllergyBringsTheProductBackEvenWhileTheCacheIsWarm() {
        Customer owner = customer("Chủ đổi dị ứng");
        long pet = fx.pet(owner.customerId(), "Mochi", "DOG", today().minusWeeks(20), null, null);
        long chicken = stockedProduct("GOODS", false);
        profileOfProduct(chicken, null, true, true, "CHICKEN");

        assertThat(ids(items(data(get(owner.token(), path(pet, "?group=PRODUCT&limit=12")))))).contains(chicken);

        putAllergies(owner.token(), pet, "CHICKEN");
        assertThat(ids(items(data(get(owner.token(), path(pet, "?group=PRODUCT&limit=12")))))).doesNotContain(chicken);

        putAllergies(owner.token(), pet);
        assertThat(ids(items(data(get(owner.token(), path(pet, "?group=PRODUCT&limit=12")))))).contains(chicken);
    }

    @Test
    void aCatFoodPurchaseDoesNotBoostDogFoodOfTheSameCategory() {
        Customer owner = customer("Chủ cả chó mèo");
        long dog = fx.pet(owner.customerId(), "Mực", "DOG", today().minusWeeks(20), null, null);
        long dogFood = stockedProduct("GOODS", false);
        long catFood = fx.product("GOODS", false, true);
        profileOfProduct(catFood, "CAT", null, false);
        long order = fx.order(owner.customerId(), null, "PAID", noonVn(today().minusDays(10)));
        fx.goodsLine(order, catFood, 1);

        Map<String, Object> body = data(get(owner.token(), path(dog, "?group=PRODUCT&limit=12")));
        Map<String, Object> dogItem = items(body).stream()
                .filter(i -> ((Number) i.get("itemId")).longValue() == dogFood).findFirst().orElseThrow();
        assertThat(reasons(dogItem)).doesNotContain("Bạn từng mua sản phẩm cùng danh mục");
    }

    @Test
    @SuppressWarnings("unchecked")
    void careRemindersRunOutsideCacheInUrgencyOrderAndClearWhenBookedMedical() {
        Customer owner = customer("Chủ nhắc S2");
        LocalDate t = today();
        long examSvc = fx.service("MEDICAL", true);
        fx.branchService(branch, examSvc, true);
        long vaxOverdue = fx.vaccineType("Dại S2", "DOG", true);
        long vaxSoon = fx.vaccineType("5 bệnh S2", "DOG", true);
        fx.protocol("DOG", vaxOverdue, 1, true);
        fx.protocol("DOG", vaxSoon, 1, true);

        long dog = fx.pet(owner.customerId(), "Bông S2", "DOG", t.minusYears(2).plusDays(5), null, "Poodle");
        fx.vaccination(dog, vaxOverdue, 1, t.minusDays(400), t.minusDays(3), false);
        fx.vaccination(dog, vaxSoon, 1, t.minusDays(28), t.plusDays(2), false);
        long vOld = fx.visitAt(owner.customerId(), dog, "MEDICAL", "COMPLETED", noonVn(t.minusDays(10)),
                noonVn(t.minusDays(10)));
        fx.serviceLine(fx.order(owner.customerId(), vOld, "PAID", noonVn(t.minusDays(10))), examSvc);
        fx.medicalRecord(vOld, t.plusDays(1), noonVn(t.minusDays(10)), null, null);

        Map<String, Object> first = data(get(owner.token(), path(dog, "")));
        List<Map<String, Object>> reminders = (List<Map<String, Object>>) first.get("reminders");
        assertThat(reminders).extracting(r -> (String) r.get("type")).containsExactly(
                "VACCINE_OVERDUE", "FOLLOW_UP_DUE", "VACCINE_DUE_SOON", "BIRTHDAY_SOON");
        assertThat((List<?>) data(get(owner.token(), path(dog, "?group=PRODUCT"))).get("reminders")).isEmpty();
        for (Map<String, Object> r : reminders) {
            String lower = (r.get("title") + " " + r.get("actionLabel")).toLowerCase();
            for (String bad : List.of("thuốc", "liều", "mg", "ml", "viên", "kê đơn", "chẩn đoán", "an toàn")) {
                assertThat(lower).doesNotContain(bad);
            }
        }

        // Đặt lịch Khám BOOKED: dù cache đang ấm (generatedAt không đổi), thẻ FOLLOW_UP_DUE biến mất ngay
        fx.appointment(owner.customerId(), dog, examSvc, "BOOKED", t.plusDays(1), java.time.LocalTime.of(9, 0));
        Map<String, Object> afterBook = data(get(owner.token(), path(dog, "")));
        assertThat(afterBook.get("generatedAt")).isEqualTo(first.get("generatedAt"));
        List<Map<String, Object>> afterReminders = (List<Map<String, Object>>) afterBook.get("reminders");
        assertThat(afterReminders).extracting(r -> (String) r.get("type"))
                .containsExactly("VACCINE_OVERDUE", "VACCINE_DUE_SOON", "BIRTHDAY_SOON");
    }

    // ================================================================ hỗ trợ

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static Instant noonVn(LocalDate day) {
        return day.atTime(12, 0).atZone(TimeConfig.BUSINESS_ZONE).toInstant();
    }

    private Customer customer(String name) {
        long account = support.customerAccount("reco-" + UUID.randomUUID() + "@example.com", "ACTIVE");
        long customerId = support.onlineCustomer(account, name);
        return new Customer(account, customerId, login(account));
    }

    private String login(long accountId) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return tx.execute(status -> sessions.open(accountId, "203.0.113.9", TAG)).accessToken();
    }

    /** Thú con (dưới 52 tuần) của khách: cùng cohort (DOG, JUNIOR) với Mochi. */
    private long puppyOf(Customer customer) {
        return fx.pet(customer.customerId(), "DOG", today().minusWeeks(10));
    }

    private long groomingService(String name) {
        long id = fx.service("GROOMING", true);
        jdbc.update("UPDATE services SET name = ? WHERE id = ?", name + " " + TAG + " " + id, id);
        fx.branchService(branch, id, true);
        return id;
    }

    private long kennel(String species, String maxKg) {
        long id = fx.service("BOARDING", true);
        fx.kennelType(id, species, maxKg);
        fx.branchService(branch, id, true);
        return id;
    }

    private long stockedProduct(String type, boolean prescription) {
        long id = fx.product(type, prescription, true);
        fx.lot(branch, id, 10, null);
        return id;
    }

    private void profileOfService(long serviceId, String species, Integer minAge, Integer maxAge, String minKg, String maxKg,
            String breed, Integer repeat) {
        profiledServices.add(serviceId);
        jdbc.update("""
                INSERT INTO ai_item_profiles (service_id, species, min_age_weeks, max_age_weeks, min_weight_kg,
                                              max_weight_kg, breed_keywords, repeat_interval_days)
                VALUES (?, ?, ?, ?, ?::numeric, ?::numeric, CASE WHEN ?::text IS NULL THEN NULL
                        ELSE ARRAY[?::text]::varchar[] END, ?)""", serviceId, species, minAge, maxAge, minKg, maxKg, breed,
                breed, repeat);
    }

    private void profileOfProduct(long productId, String species, Boolean edible, boolean verified, String... tags) {
        profiledProducts.add(productId);
        String pgTags = "{" + String.join(",", tags) + "}";
        jdbc.update("""
                INSERT INTO ai_item_profiles (product_id, species, edible, ingredients_verified, ingredient_tags)
                VALUES (?, ?, ?, ?, ?::varchar(30)[])""", productId, species, edible, verified, pgTags);
    }

    private void putAllergies(String token, long petId, String... codes) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (String code : codes) {
            items.add(Map.of("allergen", code));
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        ResponseEntity<Map<String, Object>> res = http.exchange(
                URI.create(http.getRootUri() + "/api/pets/" + petId + "/allergies"),
                HttpMethod.PUT, new HttpEntity<>(Map.of("allergies", items), headers), MAP);
        assertThat(res.getStatusCode().value()).as(String.valueOf(res.getBody())).isEqualTo(200);
    }

    private void completedVisit(long customerId, long petId, long serviceId, LocalDate day) {
        long visit = fx.visit(customerId, petId, "COMPLETED", noonVn(day));
        fx.serviceLine(fx.order(customerId, visit, "PAID", noonVn(day)), serviceId);
    }

    // ================================================================ S6: đồng xuất hiện mua chung

    @Test
    @SuppressWarnings("unchecked")
    void coPurchaseBoostsProductWhenSupportMetAndRevertsWhenMinSupportRaisedEvenWithWarmCache() {
        Customer owner = customer("Chủ S6");
        Customer peer1 = customer("Bạn S6-1");
        Customer peer2 = customer("Bạn S6-2");
        long dog = fx.pet(owner.customerId(), "Bim", "DOG", today().minusWeeks(30), null, null);
        long anchor = stockedProduct("GOODS", false);
        long companion = stockedProduct("GOODS", false);
        profileOfProduct(anchor, "DOG", true, true);
        profileOfProduct(companion, "DOG", true, true);
        String anchorName = jdbc.queryForObject("SELECT name FROM products WHERE id = ?", String.class, anchor);

        // 3 đơn PAID (owner + 2 khách khác) trong 90 ngày đều mua chung anchor & companion -> đạt min_support = 3
        Instant recent = noonVn(today().minusDays(10));
        for (long cid : List.of(owner.customerId(), peer1.customerId(), peer2.customerId())) {
            long order = fx.order(cid, null, "PAID", recent);
            fx.goodsLine(order, anchor, 1);
            fx.goodsLine(order, companion, 1);
        }

        String admin = login(support.staff("ADMIN", null));
        putConfig(admin, "ai.reco.cache_minutes", "10");
        try {
            Map<String, Object> hitBody = data(get(owner.token(), path(dog, "?group=PRODUCT&limit=12")));
            Map<String, Object> wHit = (Map<String, Object>) hitBody.get("weights");
            assertThat(((Number) wHit.get("wA")).doubleValue()).isEqualTo(0.4);
            assertThat(((Number) wHit.get("wH")).doubleValue()).isEqualTo(0.24);
            assertThat(((Number) wHit.get("wP")).doubleValue()).isEqualTo(0.16);
            assertThat(((Number) wHit.get("wC")).doubleValue()).isEqualTo(0.2);

            Map<String, Object> compItem = items(hitBody).stream()
                    .filter(i -> companion == ((Number) i.get("itemId")).longValue()).findFirst().orElseThrow();
            assertThat(reasons(compItem)).contains("Khách mua " + anchorName + " thường mua thêm");

            // Cache đang ấm (10 phút): tăng ngưỡng lên 4 -> rớt ngưỡng ngay và quay về 0.5/0.3/0.2
            putConfig(admin, "ai.reco.copurchase_min_support", "4");
            Map<String, Object> missBody = data(get(owner.token(), path(dog, "?group=PRODUCT&limit=12")));
            Map<String, Object> wMiss = (Map<String, Object>) missBody.get("weights");
            assertThat(((Number) wMiss.get("wA")).doubleValue()).isEqualTo(0.5);
            assertThat(wMiss.get("wC")).isNull();
            Map<String, Object> compAfter = items(missBody).stream()
                    .filter(i -> companion == ((Number) i.get("itemId")).longValue()).findFirst().orElseThrow();
            assertThat(reasons(compAfter)).noneMatch(r -> r.contains("thường mua thêm"));
        } finally {
            putConfig(admin, "ai.reco.copurchase_min_support", "3");
            putConfig(admin, "ai.reco.cache_minutes", "0");
            jdbc.update(
                    "UPDATE system_configs SET updated_by = NULL WHERE key IN ('ai.reco.copurchase_min_support', 'ai.reco.cache_minutes')");
        }
    }

    private void putConfig(String token, String key, String value) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        ResponseEntity<Map<String, Object>> res = http.exchange(
                URI.create(http.getRootUri() + "/api/system-configs/" + key),
                HttpMethod.PUT, new HttpEntity<>(Map.of("value", value), headers), MAP);
        assertThat(res.getStatusCode().value()).as(String.valueOf(res.getBody())).isEqualTo(200);
    }

    private static String path(long petId, String query) {
        return "/api/me/ai/pets/" + petId + "/recommendations" + query;
    }

    private ResponseEntity<Map<String, Object>> get(String token, String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return http.exchange(URI.create(http.getRootUri() + path), HttpMethod.GET, new HttpEntity<>(headers), MAP);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> data(ResponseEntity<Map<String, Object>> response) {
        assertThat(response.getStatusCode().value()).as(String.valueOf(response.getBody())).isEqualTo(200);
        return (Map<String, Object>) response.getBody().get("data");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> data) {
        return (List<Map<String, Object>>) data.get("items");
    }

    @SuppressWarnings("unchecked")
    private static List<String> reasons(Map<String, Object> item) {
        return (List<String>) item.get("reasons");
    }

    private static List<Long> idsOf(List<Map<String, Object>> items, String itemType) {
        return items.stream().filter(i -> itemType.equals(i.get("itemType"))).map(i -> ((Number) i.get("itemId")).longValue())
                .collect(Collectors.toList());
    }

    private static List<Long> ids(List<Map<String, Object>> items) {
        return items.stream().map(i -> ((Number) i.get("itemId")).longValue()).collect(Collectors.toList());
    }
}
