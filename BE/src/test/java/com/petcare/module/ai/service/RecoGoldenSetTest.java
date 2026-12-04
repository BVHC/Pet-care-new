package com.petcare.module.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.module.ai.dto.CareReminder;
import com.petcare.module.ai.dto.CareReminderType;
import com.petcare.module.ai.dto.ReasonCode;
import com.petcare.module.ai.dto.ReasonRef;
import com.petcare.module.ai.dto.RecoGroup;
import com.petcare.module.ai.dto.RecommendationResponse;
import com.petcare.module.ai.dto.RecommendedItem;
import com.petcare.module.ai.dto.SafetyNote;
import com.petcare.module.ai.dto.SafetyNoteCode;
import com.petcare.module.ai.dto.VaccinationItem;
import com.petcare.module.ai.dto.VaccinationStatus;
import com.petcare.module.ai.entity.AiItemProfile;
import com.petcare.module.ai.entity.ProfileCriteria;
import com.petcare.module.ai.entity.ProfileSpecies;
import com.petcare.module.ai.repository.AiItemProfileRepository;
import com.petcare.module.appointment.api.AppointmentQueryApi;
import com.petcare.module.boarding.api.BoardingQueryApi;
import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.catalog.api.CatalogQueryApi;
import com.petcare.module.catalog.api.CatalogQueryApi.KennelTypeInfo;
import com.petcare.module.catalog.api.CatalogQueryApi.ProductDisplay;
import com.petcare.module.catalog.api.CatalogQueryApi.ProductInfo;
import com.petcare.module.catalog.api.CatalogQueryApi.RecommendDisplay;
import com.petcare.module.catalog.api.CatalogQueryApi.Recommendable;
import com.petcare.module.catalog.api.CatalogQueryApi.ServiceInfo;
import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.catalog.api.ServiceGroup;
import com.petcare.module.customer.api.Allergen;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.customer.api.PetQueryApi.PetProfile;
import com.petcare.module.customer.api.Sex;
import com.petcare.module.customer.api.Species;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.sales.api.OrderQueryApi;
import com.petcare.module.sales.api.OrderQueryApi.CoPurchaseStat;
import com.petcare.module.visit.api.VisitQueryApi;

/**
 * S8 (T101): đọc bộ 24 ca vàng từ {@code docs/testcases/reco-golden-set.md} và chạy trực tiếp qua
 * {@link RecommendationService} + {@link CareReminderService} thật, cùng kiểm tra hợp lý offline (không công bố
 * Precision@K / NDCG).
 */
class RecoGoldenSetTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);
    private static final List<String> FORBIDDEN_WORDS = List.of("an toàn", "thuốc", "liều", "mg", "ml", "viên",
            "kê đơn", "chẩn đoán");

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void executesAllGoldenCasesWithZeroSafetyViolationsAndFullTop6Coverage() throws Exception {
        GoldenDoc doc = loadGoldenDoc();
        assertThat(doc.cases()).hasSizeBetween(20, 30);

        int safetyViolations = 0;
        int totalExpected = 0;
        int matchedExpected = 0;

        for (GoldenCase gc : doc.cases()) {
            RecommendationResponse res = runGoldenCase(gc);

            // Kiểm tra bất biến câu chữ (spec §0.2, BR-AI-39)
            for (SafetyNote note : res.safetyNotes()) {
                assertNoForbiddenWords(gc.id(), note.text());
            }
            for (CareReminder r : res.reminders()) {
                assertNoForbiddenWords(gc.id(), r.title() + " " + r.actionLabel());
            }
            for (RecommendedItem item : res.items()) {
                assertNoForbiddenWords(gc.id(), String.join(" ", item.reasons()));
            }

            List<Long> returnedIds = res.items().stream().map(RecommendedItem::itemId).toList();
            for (Long forbidden : gc.expect().forbiddenIdsOrEmpty()) {
                if (returnedIds.contains(forbidden)) {
                    safetyViolations++;
                }
            }
            for (Long topId : gc.expect().topIdsOrEmpty()) {
                totalExpected++;
                if (returnedIds.contains(topId)) {
                    matchedExpected++;
                }
            }
            assertThat(returnedIds).as("GS %s topIds", gc.id()).containsAll(gc.expect().topIdsOrEmpty());

            Map<Long, RecommendedItem> byId = new HashMap<>();
            res.items().forEach(i -> byId.put(i.itemId(), i));
            for (var e : gc.expect().reasonCodesOfOrEmpty().entrySet()) {
                RecommendedItem item = byId.get(Long.valueOf(e.getKey()));
                assertThat(item).as("GS %s item %s", gc.id(), e.getKey()).isNotNull();
                List<String> actualCodes = item.reasonCodes().stream().map(r -> r.code().name()).toList();
                assertThat(actualCodes).as("GS %s codes for %s", gc.id(), e.getKey()).containsAll(e.getValue());
            }
            for (var e : gc.expect().absentReasonCodesOfOrEmpty().entrySet()) {
                RecommendedItem item = byId.get(Long.valueOf(e.getKey()));
                assertThat(item).as("GS %s item %s", gc.id(), e.getKey()).isNotNull();
                List<String> actualCodes = item.reasonCodes().stream().map(r -> r.code().name()).toList();
                assertThat(actualCodes).as("GS %s absent codes for %s", gc.id(), e.getKey())
                        .doesNotContainAnyElementsOf(e.getValue());
            }
            for (var e : gc.expect().coPurchaseAnchorOfOrEmpty().entrySet()) {
                RecommendedItem item = byId.get(Long.valueOf(e.getKey()));
                ReasonRef ref = item.reasonCodes().stream().filter(r -> r.code() == ReasonCode.CO_PURCHASE)
                        .findFirst().orElseThrow();
                assertThat(ref.params()).containsEntry("anchorId", e.getValue());
            }
            if (gc.expect().weightsSnapshot() != null) {
                ExpectWeights w = gc.expect().weightsSnapshot();
                assertThat(res.weights().wA().doubleValue()).isEqualTo(w.wA());
                assertThat(res.weights().wH().doubleValue()).isEqualTo(w.wH());
                assertThat(res.weights().wP().doubleValue()).isEqualTo(w.wP());
                if (w.wC() == null) {
                    assertThat(res.weights().wC()).isNull();
                } else {
                    assertThat(res.weights().wC().doubleValue()).isEqualTo(w.wC());
                }
            }
            if (gc.expect().safetyNoteCodes() != null) {
                assertThat(res.safetyNotes().stream().map(n -> n.code().name()).toList())
                        .as("GS %s safetyNotes", gc.id()).isEqualTo(gc.expect().safetyNoteCodes());
            }
            if (gc.expect().reminderTypes() != null) {
                assertThat(res.reminders().stream().map(r -> r.type().name()).toList())
                        .as("GS %s reminders", gc.id()).isEqualTo(gc.expect().reminderTypes());
            }
        }

        assertThat(safetyViolations).isZero();
        assertThat(matchedExpected).isEqualTo(totalExpected);
    }

    @Test
    void offlineLeaveLastPurchaseOutSanityCheck() {
        // Giả lập 8 sản phẩm, trong đó neo 100 hay mua kèm 101 (4/4 đơn) còn 102..107 có điểm nền cao hơn 101 một chút
        GoldenCase baseCase = syntheticBasketCase(0.0);
        GoldenCase coCase = syntheticBasketCase(0.2);

        List<Long> withoutCo = runGoldenCase(baseCase).items().stream().map(RecommendedItem::itemId).limit(6).toList();
        List<Long> withCo = runGoldenCase(coCase).items().stream().map(RecommendedItem::itemId).limit(6).toList();

        int hitsWithout = withoutCo.contains(101L) ? 1 : 0;
        int hitsWith = withCo.contains(101L) ? 1 : 0;
        assertThat(hitsWith).isGreaterThan(hitsWithout);
        assertThat(withoutCo).doesNotContain(101L);
        assertThat(withCo).contains(101L);
    }

    private GoldenCase syntheticBasketCase(double wC) {
        List<GoldenProduct> prods = new ArrayList<>();
        prods.add(new GoldenProduct(100L, "Hạt Neo", 1L, "DOG", null, null, null, null, null, true, true,
                List.of(), false, 5, 5L));
        prods.add(new GoldenProduct(101L, "Đồ chơi Kèm", 4L, null, null, null, null, null, null, false, true,
                List.of(), false, null, 10L));
        for (long i = 102; i <= 108; i++) {
            prods.add(new GoldenProduct(i, "Sản phẩm phổ biến " + i, 4L, null, null, null, null, null, null, false, true,
                    List.of(), false, null, 20L - (i - 102)));
        }
        return new GoldenCase(
                "OFFLINE",
                "PRODUCT",
                new GoldenPet("DOG", "Poodle", 40, null, null, 5.0, List.of()),
                new GoldenWeights(0.5, 0.3, 0.2, wC, 3),
                List.of(),
                List.of(),
                prods,
                List.of(),
                List.of(new GoldenCoPurchase(100L, 101L, 4L, 4L)),
                List.of(),
                List.of(),
                null,
                false,
                new GoldenExpect(List.of(), List.of(), Map.of(), Map.of(), Map.of(), null, null, null));
    }

    private static void assertNoForbiddenWords(String caseId, String text) {
        String lower = text.toLowerCase();
        for (String w : FORBIDDEN_WORDS) {
            assertThat(lower).as("GS %s text '%s' must not contain '%s'", caseId, text, w).doesNotContain(w);
        }
    }

    private RecommendationResponse runGoldenCase(GoldenCase gc) {
        PetQueryApi pets = mock(PetQueryApi.class);
        CustomerQueryApi customers = mock(CustomerQueryApi.class);
        CatalogQueryApi catalog = mock(CatalogQueryApi.class);
        BranchQueryApi branches = mock(BranchQueryApi.class);
        StockQueryApi stock = mock(StockQueryApi.class);
        VisitQueryApi visits = mock(VisitQueryApi.class);
        BoardingQueryApi boarding = mock(BoardingQueryApi.class);
        OrderQueryApi orders = mock(OrderQueryApi.class);
        AiItemProfileRepository profiles = mock(AiItemProfileRepository.class);
        RecoEventService recoEvents = mock(RecoEventService.class);
        VaccinationSummaryService vaccinationSummary = mock(VaccinationSummaryService.class);
        AppointmentQueryApi appointments = mock(AppointmentQueryApi.class);
        CareReminderService careReminders = new CareReminderService(vaccinationSummary, visits, appointments);

        Map<ConfigKey, BigDecimal> cfgMap = new HashMap<>();
        GoldenWeights gw = gc.weights() != null ? gc.weights() : new GoldenWeights(0.5, 0.3, 0.2, 0.2, 3);
        cfgMap.put(ConfigKey.AI_RECO_WEIGHT_ATTR, BigDecimal.valueOf(gw.wA()));
        cfgMap.put(ConfigKey.AI_RECO_WEIGHT_HISTORY, BigDecimal.valueOf(gw.wH()));
        cfgMap.put(ConfigKey.AI_RECO_WEIGHT_POPULARITY, BigDecimal.valueOf(gw.wP()));
        cfgMap.put(ConfigKey.AI_RECO_WEIGHT_COPURCHASE, BigDecimal.valueOf(gw.wC()));
        cfgMap.put(ConfigKey.AI_RECO_COPURCHASE_MIN_SUPPORT, BigDecimal.valueOf(gw.minSupport()));
        cfgMap.put(ConfigKey.AI_RECO_MAX_PER_GROUP, BigDecimal.valueOf(6));
        cfgMap.put(ConfigKey.AI_RECO_CACHE_MINUTES, BigDecimal.ZERO);
        cfgMap.put(ConfigKey.AI_RECO_DEFAULT_GROOM_INTERVAL_DAYS, BigDecimal.valueOf(30));
        cfgMap.put(ConfigKey.AI_RECO_DEFAULT_PRODUCT_INTERVAL_DAYS, BigDecimal.valueOf(45));
        cfgMap.put(ConfigKey.AI_RECO_SENIOR_AGE_YEARS_DOG, BigDecimal.valueOf(7));
        cfgMap.put(ConfigKey.AI_RECO_SENIOR_AGE_YEARS_CAT, BigDecimal.valueOf(10));
        cfgMap.put(ConfigKey.AI_RECO_SENIOR_AGE_YEARS_OTHER, BigDecimal.valueOf(7));
        SystemConfigApi config = new SystemConfigApi() {
            @Override
            public int getInt(ConfigKey key) {
                return cfgMap.get(key).intValueExact();
            }

            @Override
            public BigDecimal getDecimal(ConfigKey key) {
                return cfgMap.get(key);
            }

            @Override
            public boolean getBool(ConfigKey key) {
                return false;
            }

            @Override
            public java.time.LocalTime getTime(ConfigKey key) {
                return java.time.LocalTime.NOON;
            }
        };

        Species species = Species.valueOf(gc.pet().species());
        LocalDate birthDate = computeBirthDate(gc.pet());
        PetProfile petProfile = new PetProfile(1L, 10L, species, gc.pet().breed(), birthDate,
                gc.pet().weightKg() == null ? null : BigDecimal.valueOf(gc.pet().weightKg()), null, Sex.MALE, null);
        Set<Allergen> allergens = gc.pet().allergens() == null || gc.pet().allergens().isEmpty()
                ? Set.of()
                : gc.pet().allergens().stream().map(Allergen::valueOf).collect(java.util.stream.Collectors.toSet());

        List<ServiceInfo> groomings = new ArrayList<>();
        Map<Long, ServiceInfo> serviceMap = new HashMap<>();
        List<KennelTypeInfo> kennels = new ArrayList<>();
        List<ProductInfo> products = new ArrayList<>();
        Map<Long, ProductDisplay> displayProducts = new HashMap<>();
        Set<Long> enabledServices = new HashSet<>();
        Set<Long> inStockProducts = new HashSet<>();
        Map<Long, ProfileCriteria> serviceCriteria = new HashMap<>();
        Map<Long, ProfileCriteria> productCriteria = new HashMap<>();
        Map<Long, LocalDate> lastServices = new HashMap<>();
        Map<Long, Long> groomCounts = new HashMap<>();
        Map<Long, Long> stayCounts = new HashMap<>();
        Map<Long, LocalDate> purchases = new HashMap<>();
        Map<Long, Long> soldUnits = new HashMap<>();

        for (GoldenGrooming g : gc.groomingsOrEmpty()) {
            ServiceInfo si = new ServiceInfo(g.id(), g.name(), ServiceGroup.GROOMING, null, 150_000, true);
            groomings.add(si);
            serviceMap.put(g.id(), si);
            enabledServices.add(g.id());
            if (!Boolean.TRUE.equals(g.noProfile())) {
                serviceCriteria.put(g.id(), new ProfileCriteria(
                        g.species() == null ? null : ProfileSpecies.valueOf(g.species()),
                        g.minAgeWeeks(), null,
                        g.minWeightKg() == null ? null : BigDecimal.valueOf(g.minWeightKg()),
                        g.maxWeightKg() == null ? null : BigDecimal.valueOf(g.maxWeightKg()),
                        g.breedKeywords() == null ? List.of() : g.breedKeywords(),
                        g.repeatIntervalDays(), null, false, List.of()));
            }
            if (g.lastUsedDaysAgo() != null) {
                lastServices.put(g.id(), TODAY.minusDays(g.lastUsedDaysAgo()));
            }
            if (g.count90d() != null) {
                groomCounts.put(g.id(), g.count90d());
            }
        }
        for (GoldenKennel k : gc.kennelsOrEmpty()) {
            KennelTypeInfo ki = new KennelTypeInfo(k.id(), k.name(), Species.valueOf(k.species()),
                    k.maxWeightKg() == null ? null : BigDecimal.valueOf(k.maxWeightKg()),
                    k.nightlyPrice() == null ? 200_000L : k.nightlyPrice(), true);
            kennels.add(ki);
            enabledServices.add(k.id());
            if (k.count90d() != null) {
                stayCounts.put(k.id(), k.count90d());
            }
        }
        for (GoldenProduct p : gc.productsOrEmpty()) {
            ProductInfo pi = new ProductInfo(p.id(), p.name(), ProductType.GOODS, false, false, null, 90_000, true);
            products.add(pi);
            inStockProducts.add(p.id());
            displayProducts.put(p.id(), new ProductDisplay(p.categoryId() == null ? 1L : p.categoryId(), null));
            if (!Boolean.TRUE.equals(p.noProfile())) {
                List<Allergen> tags = p.ingredientTags() == null ? List.of()
                        : p.ingredientTags().stream().map(Allergen::valueOf).toList();
                productCriteria.put(p.id(), new ProfileCriteria(
                        p.species() == null ? null : ProfileSpecies.valueOf(p.species()),
                        p.minAgeWeeks(), null,
                        p.minWeightKg() == null ? null : BigDecimal.valueOf(p.minWeightKg()),
                        p.maxWeightKg() == null ? null : BigDecimal.valueOf(p.maxWeightKg()),
                        p.breedKeywords() == null ? List.of() : p.breedKeywords(),
                        p.repeatIntervalDays(), p.edible(), Boolean.TRUE.equals(p.ingredientsVerified()), tags));
            }
            if (p.lastBoughtDaysAgo() != null) {
                purchases.put(p.id(), TODAY.minusDays(p.lastBoughtDaysAgo()));
            }
            if (p.sold90d() != null) {
                soldUnits.put(p.id(), p.sold90d());
            }
        }
        for (GoldenPastPurchase past : gc.pastPurchasesOrEmpty()) {
            ProductInfo pi = new ProductInfo(past.id(), past.name(), ProductType.GOODS, false, false, null, 50_000, true);
            products.add(pi);
            displayProducts.put(past.id(), new ProductDisplay(past.categoryId(), null));
            List<Allergen> tags = past.ingredientTags() == null ? List.of()
                    : past.ingredientTags().stream().map(Allergen::valueOf).toList();
            productCriteria.put(past.id(), new ProfileCriteria(
                    past.species() == null ? null : ProfileSpecies.valueOf(past.species()),
                    null, null, null, null, List.of(), null,
                    past.edible(), Boolean.TRUE.equals(past.ingredientsVerified()), tags));
            purchases.put(past.id(), TODAY.minusDays(past.daysAgo()));
        }

        List<CoPurchaseStat> coStats = gc.coPurchasesOrEmpty().stream()
                .map(c -> new CoPurchaseStat(c.anchorId(), c.otherId(), c.sharedOrders(), c.anchorOrders()))
                .toList();

        when(customers.findCustomerIdByAccountId(100L)).thenReturn(Optional.of(10L));
        when(pets.findPetProfile(1L)).thenReturn(Optional.of(petProfile));
        when(pets.findAllergens(1L)).thenReturn(allergens);
        when(catalog.listRecommendable()).thenReturn(new Recommendable(groomings, kennels, products));
        when(catalog.findServices(any())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(serviceMap::get).filter(java.util.Objects::nonNull).toList());
        when(catalog.findProducts(any())).thenReturn(List.of());
        when(catalog.findRecommendDisplay(any(), any())).thenReturn(new RecommendDisplay(Set.of(), displayProducts));
        when(branches.findServiceIdsEnabledAnywhere()).thenReturn(enabledServices);
        when(stock.findProductIdsInStockAnywhere(any())).thenReturn(inStockProducts);
        when(visits.findLastServiceDates(1L)).thenReturn(lastServices);
        when(visits.countCompletedByService(any(), any(), any())).thenReturn(groomCounts);
        when(boarding.findStaysOfPet(1L)).thenReturn(List.of());
        when(boarding.countStaysByKennelType(any(), any(), any())).thenReturn(stayCounts);
        when(orders.findLastPurchaseDates(eq(10L), any())).thenReturn(purchases);
        when(orders.sumSoldUnitsByProduct(any())).thenReturn(soldUnits);
        when(orders.findCoPurchaseCounts(any(), any())).thenReturn(coStats);
        when(profiles.findByServiceIdIn(any())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .filter(serviceCriteria::containsKey).map(id -> AiItemProfile.forService(id, serviceCriteria.get(id), 1L))
                .toList());
        when(profiles.findByProductIdIn(any())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .filter(productCriteria::containsKey).map(id -> AiItemProfile.forProduct(id, productCriteria.get(id), 1L))
                .toList());
        when(recoEvents.findDismissedItems(eq(1L), any()))
                .thenReturn(gc.dismissedKeys() == null ? Set.of() : Set.copyOf(gc.dismissedKeys()));

        List<VaccinationItem> vaxItems = gc.vaccinationsOrEmpty().stream()
                .map(v -> new VaccinationItem(1L, v.vaccineName(), VaccinationStatus.valueOf(v.status()), 1,
                        TODAY.minusDays(200), 2, TODAY.plusDays(v.nextDueDaysFromToday()), null))
                .toList();
        when(vaccinationSummary.summarizeItems(1L, species, birthDate, TODAY)).thenReturn(vaxItems);
        when(appointments.hasBookedMedical(1L)).thenReturn(Boolean.TRUE.equals(gc.hasBookedMedical()));
        when(visits.findPendingFollowUpDate(1L, TODAY)).thenReturn(
                gc.followUpDaysFromToday() == null ? Optional.empty()
                        : Optional.of(TODAY.plusDays(gc.followUpDaysFromToday())));

        Instant now = TODAY.atTime(10, 0).toInstant(ZoneOffset.ofHours(7));
        RecommendationService service = new RecommendationService(pets, customers, catalog, branches, stock, visits,
                boarding, orders, profiles, recoEvents, careReminders, config,
                java.time.Clock.fixed(now, com.petcare.platform.config.TimeConfig.BUSINESS_ZONE),
                new RecommendationCache());

        RecoGroup group = gc.group() == null ? null : RecoGroup.valueOf(gc.group());
        return service.recommend(100L, 1L, group, 6);
    }

    private static LocalDate computeBirthDate(GoldenPet p) {
        if (p.ageYears() != null && p.birthDaysFromToday() != null) {
            return TODAY.minusYears(p.ageYears()).plusDays(p.birthDaysFromToday());
        }
        if (p.ageWeeks() != null) {
            return TODAY.minusWeeks(p.ageWeeks());
        }
        return TODAY.minusYears(2);
    }

    private static GoldenDoc loadGoldenDoc() throws Exception {
        Path p = Files.exists(Path.of("docs/testcases/reco-golden-set.md"))
                ? Path.of("docs/testcases/reco-golden-set.md")
                : Path.of("../docs/testcases/reco-golden-set.md");
        String md = Files.readString(p);
        Matcher m = Pattern.compile("```json\\s*(\\{.*?\\})\\s*```", Pattern.DOTALL).matcher(md);
        if (!m.find()) {
            throw new IllegalStateException("Missing json block in reco-golden-set.md");
        }
        return JSON.readValue(m.group(1), GoldenDoc.class);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenDoc(List<GoldenCase> cases) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenCase(String id, String group, GoldenPet pet, GoldenWeights weights, List<GoldenGrooming> groomings,
            List<GoldenKennel> kennels, List<GoldenProduct> products, List<GoldenPastPurchase> pastPurchases,
            List<GoldenCoPurchase> coPurchases, List<String> dismissedKeys, List<GoldenVax> vaccinations,
            Integer followUpDaysFromToday, Boolean hasBookedMedical, GoldenExpect expect) {
        List<GoldenGrooming> groomingsOrEmpty() { return groomings == null ? List.of() : groomings; }
        List<GoldenKennel> kennelsOrEmpty() { return kennels == null ? List.of() : kennels; }
        List<GoldenProduct> productsOrEmpty() { return products == null ? List.of() : products; }
        List<GoldenPastPurchase> pastPurchasesOrEmpty() { return pastPurchases == null ? List.of() : pastPurchases; }
        List<GoldenCoPurchase> coPurchasesOrEmpty() { return coPurchases == null ? List.of() : coPurchases; }
        List<GoldenVax> vaccinationsOrEmpty() { return vaccinations == null ? List.of() : vaccinations; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenPet(String species, String breed, Integer ageWeeks, Integer ageYears, Integer birthDaysFromToday,
            Double weightKg, List<String> allergens) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenWeights(double wA, double wH, double wP, double wC, int minSupport) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenGrooming(long id, String name, String species, Integer minAgeWeeks, Double minWeightKg,
            Double maxWeightKg, List<String> breedKeywords, Integer repeatIntervalDays, Boolean noProfile,
            Integer lastUsedDaysAgo, Long count90d) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenKennel(long id, String name, String species, Double maxWeightKg, Long nightlyPrice, Long count90d) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenProduct(long id, String name, Long categoryId, String species, Integer minAgeWeeks,
            Double minWeightKg, Double maxWeightKg, List<String> breedKeywords, Integer repeatIntervalDays,
            Boolean edible, Boolean ingredientsVerified, List<String> ingredientTags, Boolean noProfile,
            Integer lastBoughtDaysAgo, Long sold90d) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenPastPurchase(long id, String name, long categoryId, String species, Boolean edible,
            Boolean ingredientsVerified, List<String> ingredientTags, int daysAgo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenCoPurchase(long anchorId, long otherId, long sharedOrders, long anchorOrders) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenVax(String vaccineName, String status, int nextDueDaysFromToday) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoldenExpect(List<Long> topIds, List<Long> forbiddenIds, Map<String, List<String>> reasonCodesOf,
            Map<String, List<String>> absentReasonCodesOf, Map<String, String> coPurchaseAnchorOf,
            ExpectWeights weightsSnapshot, List<String> safetyNoteCodes, List<String> reminderTypes) {
        List<Long> topIdsOrEmpty() { return topIds == null ? List.of() : topIds; }
        List<Long> forbiddenIdsOrEmpty() { return forbiddenIds == null ? List.of() : forbiddenIds; }
        Map<String, List<String>> reasonCodesOfOrEmpty() { return reasonCodesOf == null ? Map.of() : reasonCodesOf; }
        Map<String, List<String>> absentReasonCodesOfOrEmpty() {
            return absentReasonCodesOf == null ? Map.of() : absentReasonCodesOf;
        }
        Map<String, String> coPurchaseAnchorOfOrEmpty() {
            return coPurchaseAnchorOf == null ? Map.of() : coPurchaseAnchorOf;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ExpectWeights(Double wA, Double wH, Double wP, Double wC) {
    }
}

