package com.petcare.module.ai.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.ai.dto.CareReminder;
import com.petcare.module.ai.dto.ItemType;
import com.petcare.module.ai.dto.ReasonRef;
import com.petcare.module.ai.dto.RecoGroup;
import com.petcare.module.ai.dto.RecoWeightsSnapshot;
import com.petcare.module.ai.dto.RecommendationResponse;
import com.petcare.module.ai.dto.RecommendedItem;
import com.petcare.module.ai.dto.SafetyNote;
import com.petcare.module.ai.entity.AiItemProfile;
import com.petcare.module.ai.entity.ProfileCriteria;
import com.petcare.module.ai.repository.AiItemProfileRepository;
import com.petcare.module.ai.service.RecoAttributes.Match;
import com.petcare.module.ai.service.RecommendationCache.Ranked;
import com.petcare.module.boarding.api.BoardingQueryApi;
import com.petcare.module.boarding.api.BoardingQueryApi.StayOfPet;
import com.petcare.module.boarding.api.BoardingQueryApi.StayStatus;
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
import com.petcare.module.customer.api.Species;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.sales.api.OrderQueryApi;
import com.petcare.module.sales.api.OrderQueryApi.CoPurchaseStat;
import com.petcare.module.visit.api.VisitQueryApi;
import com.petcare.module.visit.api.VisitQueryApi.AgeGroup;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;

/**
 * Gợi ý cá nhân hóa cho thú của khách (UC92, BR-AI-18…23, 07 §7, docs/adr/0133). Không gọi LLM: điểm là
 * {@code 100 × (wA·A + wH·H + wP·P)} tính bằng BigDecimal, lý do sinh từ mẫu (BR-AI-22).
 * <p>
 * Thứ tự: quyền sở hữu và thú còn sống (mỗi lần, trước cả bộ nhớ đệm vì module {@code ai} không nghe
 * {@code PetOwnerTransferredEvent}) → đọc lịch sử của thú và khách (không cache, để khóa đổi khi có lượt khám, lưu trú hay
 * đơn mới) → tra cache theo khóa {@code petId + băm(đặc điểm thú, lịch sử)} → nếu trượt thì mới đọc ứng viên, tồn kho,
 * hồ sơ, độ phổ biến và xếp hạng. {@code group} và {@code limit} áp sau cache nên không nằm trong khóa.
 */
@Service
public class RecommendationService {

    public static final String ALGORITHM_VERSION = "reco-v2.0";

    private static final int POPULARITY_DAYS = 90;
    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal DUE = BigDecimal.ONE;
    private static final BigDecimal USED_OTHER_GROOMING = new BigDecimal("0.4");
    private static final BigDecimal SAME_CATEGORY = new BigDecimal("0.4");
    private static final BigDecimal STAYED_ELSEWHERE = new BigDecimal("0.6");
    private static final BigDecimal NOT_DUE_FACTOR = new BigDecimal("0.2");
    private static final BigDecimal MAX_SCORE = new BigDecimal("100.0");
    private static final Set<StayStatus> REAL_STAYS = Set.of(StayStatus.CHECKED_IN, StayStatus.OVERDUE, StayStatus.CHECKED_OUT);
    private static final Comparator<RecommendedItem> RANKING = Comparator.comparing(RecommendedItem::score).reversed()
            .thenComparing(RecommendedItem::itemId);

    private final PetQueryApi pets;
    private final CustomerQueryApi customers;
    private final CatalogQueryApi catalog;
    private final BranchQueryApi branches;
    private final StockQueryApi stock;
    private final VisitQueryApi visits;
    private final BoardingQueryApi boarding;
    private final OrderQueryApi orders;
    private final AiItemProfileRepository profiles;
    private final RecoEventService recoEvents;
    private final CareReminderService careReminders;
    private final SystemConfigApi config;
    private final Clock clock;
    private final RecommendationCache cache;

    public RecommendationService(PetQueryApi pets, CustomerQueryApi customers, CatalogQueryApi catalog,
            BranchQueryApi branches, StockQueryApi stock, VisitQueryApi visits, BoardingQueryApi boarding,
            OrderQueryApi orders, AiItemProfileRepository profiles, RecoEventService recoEvents,
            CareReminderService careReminders, SystemConfigApi config, Clock clock, RecommendationCache cache) {
        this.pets = pets;
        this.customers = customers;
        this.catalog = catalog;
        this.branches = branches;
        this.stock = stock;
        this.visits = visits;
        this.boarding = boarding;
        this.orders = orders;
        this.profiles = profiles;
        this.recoEvents = recoEvents;
        this.careReminders = careReminders;
        this.config = config;
        this.clock = clock;
        this.cache = cache;
    }

    /** ai-v1 #4. {@code group} null = cả ba nhóm; {@code limit} null = [CFG] {@code ai.reco.max_per_group} mỗi nhóm. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RecommendationResponse recommend(Long accountId, Long petId, RecoGroup group, Integer limit) {
        PetProfile pet = ownedLivingPet(accountId, petId);
        Long customerId = pet.customerId();
        LocalDate today = LocalDate.now(clock);
        Instant now = clock.instant();

        Recommendable source = catalog.listRecommendable();
        // Catalog đã lọc (I-3) nhưng BR-AI-18 là "không bao giờ": lọc lại ở đây để một lỗi của catalog không thành thuốc trong gợi ý.
        List<ServiceInfo> grooming = source.groomingServices().stream()
                .filter(s -> s.group() == ServiceGroup.GROOMING && s.active()).toList();
        List<KennelTypeInfo> kennels = source.kennelTypes().stream().filter(KennelTypeInfo::active).toList();
        List<ProductInfo> goods = source.products().stream()
                .filter(p -> p.type() == ProductType.GOODS && !p.prescription() && p.active()).toList();
        List<Long> goodsIds = goods.stream().map(ProductInfo::productId).toList();

        Map<Long, LocalDate> lastServices = visits.findLastServiceDates(petId);
        List<StayOfPet> stays = boarding.findStaysOfPet(petId);
        Map<Long, LocalDate> purchases = goodsIds.isEmpty() ? Map.of() : orders.findLastPurchaseDates(customerId, goodsIds);
        Set<Allergen> allergens = pets.findAllergens(petId);
        Set<String> dismissed = recoEvents.findDismissedItems(petId, now);
        Map<String, Integer> rawEngaged = recoEvents.findEngagedBonusPoints(petId, now);
        Map<String, Integer> engaged = rawEngaged == null ? Map.of() : rawEngaged;

        RecoWeights weights = RecoWeights.normalized(config.getDecimal(ConfigKey.AI_RECO_WEIGHT_ATTR),
                config.getDecimal(ConfigKey.AI_RECO_WEIGHT_HISTORY), config.getDecimal(ConfigKey.AI_RECO_WEIGHT_POPULARITY));
        BigDecimal wC = config.getDecimal(ConfigKey.AI_RECO_WEIGHT_COPURCHASE);
        int minSupport = config.getInt(ConfigKey.AI_RECO_COPURCHASE_MIN_SUPPORT);
        List<CoPurchaseStat> coStats = (!purchases.isEmpty() && wC.signum() > 0)
                ? orders.findCoPurchaseCounts(purchases.keySet(), today.minusDays(POPULARITY_DAYS))
                : List.of();
        int cacheMinutes = config.getInt(ConfigKey.AI_RECO_CACHE_MINUTES);
        String key = petId + ":" + Sha256.hex(trace(pet, allergens, dismissed, engaged, weights.snapshot(), wC, minSupport,
                lastServices, stays, purchases, coStats));
        Ranked ranked = cacheMinutes > 0 ? cache.get(key, now).orElse(null) : null;
        if (ranked == null) {
            ranked = rank(pet, allergens, dismissed, engaged, weights, wC, minSupport, today, now, grooming, kennels, goods,
                    lastServices, stays, purchases, coStats);
            if (cacheMinutes > 0) {
                cache.put(key, ranked, now, now.plus(cacheMinutes, ChronoUnit.MINUTES));
            }
        }
        // Nhắc chăm sóc phụ thuộc ngày hôm nay và lịch hẹn mới nhất nên luôn tính ngoài bộ nhớ đệm (BR-AI-39).
        List<CareReminder> reminders = group == null ? careReminders.remindersFor(petId, pet, today) : List.of();
        RecoWeightsSnapshot shownWeights = (group == null || group == RecoGroup.PRODUCT)
                ? ranked.weights()
                : weights.snapshot();
        return respond(petId, ranked, shownWeights, group,
                limit == null ? config.getInt(ConfigKey.AI_RECO_MAX_PER_GROUP) : limit, reminders);
    }

    // ---------------------------------------------------------------- quyền

    /** Chủ hiện tại và còn sống; kiểm chủ trước kiểm "đã mất" để thú mất của người khác vẫn là 404 (ADR-0006). */
    private PetProfile ownedLivingPet(Long accountId, Long petId) {
        Long customerId = customers.findCustomerIdByAccountId(accountId).orElse(null);
        PetProfile pet = pets.findPetProfile(petId).filter(p -> customerId != null && customerId.equals(p.customerId()))
                .orElseThrow(() -> new ResourceNotFoundException("thú cưng", petId));
        if (pet.deceased()) {
            throw new BusinessRuleViolationException("BR-KH-05", "Thú cưng đã mất, không gợi ý được");
        }
        return pet;
    }

    // ---------------------------------------------------------------- khóa cache

    /**
     * Dấu vết của mọi thứ làm gợi ý đổi theo thú và khách: đặc điểm thú (BR-AI-23), trọng số (BR-AI-37) cùng lịch sử dùng dịch
     * vụ, lưu trú và mua hàng. Thiếu một trong số này thì lượt khám, đơn mới hoặc đổi trọng số vẫn nhận gợi ý cũ tới hết hạn.
     */
    private static String trace(PetProfile pet, Set<Allergen> allergens, Set<String> dismissed,
            Map<String, Integer> engaged, RecoWeightsSnapshot weights, BigDecimal wC, int minSupport,
            Map<Long, LocalDate> lastServices, List<StayOfPet> stays, Map<Long, LocalDate> purchases,
            List<CoPurchaseStat> coStats) {
        String weight = pet.currentWeightKg() == null ? "" : pet.currentWeightKg().stripTrailingZeros().toPlainString();
        String stayTrace = stays.stream().map(s -> s.bookingId() + "/" + s.kennelTypeId() + "/" + s.status() + "/"
                + s.checkInDate() + "/" + s.checkOutDate()).sorted().collect(Collectors.joining(","));
        String coTrace = coStats.stream()
                .map(s -> s.anchorProductId() + ">" + s.otherProductId() + ":" + s.sharedOrders() + "/" + s.anchorOrders())
                .sorted().collect(Collectors.joining(","));
        return String.join("|", ALGORITHM_VERSION, String.valueOf(pet.species()), String.valueOf(pet.breed()),
                String.valueOf(pet.birthDate()), weight,
                weights.wA() + "/" + weights.wH() + "/" + weights.wP() + "/" + wC.stripTrailingZeros().toPlainString()
                        + "/" + minSupport,
                new TreeSet<>(allergens).toString(), new TreeSet<>(dismissed).toString(),
                new TreeMap<>(engaged).toString(),
                new TreeMap<>(lastServices).toString(), stayTrace, new TreeMap<>(purchases).toString(), coTrace);
    }

    // ---------------------------------------------------------------- xếp hạng

    private Ranked rank(PetProfile pet, Set<Allergen> allergens, Set<String> dismissed, Map<String, Integer> engaged,
            RecoWeights weights, BigDecimal wC, int minSupport, LocalDate today, Instant now, List<ServiceInfo> grooming,
            List<KennelTypeInfo> kennels, List<ProductInfo> goods, Map<Long, LocalDate> lastServices,
            List<StayOfPet> stays, Map<Long, LocalDate> purchases, List<CoPurchaseStat> coStats) {
        Species species = pet.species();
        AgeGroup ageGroup = AgeGroup.of(pet.birthDate(), today, seniorAgeYears(species));
        PetFacts facts = new PetFacts(species, pet.breed(),
                pet.birthDate() == null ? null : ChronoUnit.WEEKS.between(pet.birthDate(), today), pet.currentWeightKg());

        // BR-AI-19: ứng viên.
        Set<Long> enabled = branches.findServiceIdsEnabledAnywhere();
        List<Long> goodsIds = goods.stream().map(ProductInfo::productId).toList();
        Set<Long> inStock = goodsIds.isEmpty() ? Set.of() : stock.findProductIdsInStockAnywhere(goodsIds);
        List<ServiceInfo> groomCandidates = grooming.stream().filter(s -> enabled.contains(s.serviceId())).toList();
        List<KennelTypeInfo> kennelCandidates = kennels.stream().filter(k -> enabled.contains(k.serviceId()))
                .filter(k -> k.species() == species)
                .filter(k -> pet.currentWeightKg() == null || k.maxWeightKg() == null
                        || k.maxWeightKg().compareTo(pet.currentWeightKg()) >= 0)
                .toList();
        List<ProductInfo> productCandidates = goods.stream().filter(p -> inStock.contains(p.productId())).toList();

        List<Long> serviceIds = Stream.concat(groomCandidates.stream().map(ServiceInfo::serviceId),
                kennelCandidates.stream().map(KennelTypeInfo::serviceId)).toList();
        RecommendDisplay display = catalog.findRecommendDisplay(serviceIds, goodsIds);

        Map<Long, ProfileCriteria> serviceProfiles = groomCandidates.isEmpty() ? Map.of()
                : criteriaOf(profiles.findByServiceIdIn(groomCandidates.stream().map(ServiceInfo::serviceId).toList()),
                        AiItemProfile::getServiceId);
        Set<Long> productProfileIds = Stream.concat(productCandidates.stream().map(ProductInfo::productId),
                purchases.keySet().stream()).collect(Collectors.toSet());
        Map<Long, ProfileCriteria> productProfiles = productProfileIds.isEmpty() ? Map.of()
                : criteriaOf(profiles.findByProductIdIn(productProfileIds), AiItemProfile::getProductId);
        RecoSafetyFilter.Result safety = RecoSafetyFilter.apply(allergens,
                productCandidates.stream().map(ProductInfo::productId).toList(), productProfiles);
        Set<Long> keptProducts = Set.copyOf(safety.kept());

        // P: cùng cohort (loài, nhóm tuổi) trong 90 ngày; sản phẩm toàn chuỗi (A4).
        LocalDate since = today.minusDays(POPULARITY_DAYS);
        Map<Long, Long> groomCounts = visits.countCompletedByService(species, ageGroup, since);
        Map<Long, Long> stayCounts = boarding.countStaysByKennelType(species, ageGroup, since);
        Map<Long, Long> soldUnits = orders.sumSoldUnitsByProduct(since);

        String cohort = cohortWords(species, ageGroup);
        Map<RecoGroup, List<RecommendedItem>> byGroup = new EnumMap<>(RecoGroup.class);
        byGroup.put(RecoGroup.GROOMING, rankGrooming(groomCandidates, dismissed, engaged, serviceProfiles, facts, weights, today,
                lastServices, groomCounts, display, cohort));
        byGroup.put(RecoGroup.BOARDING, rankBoarding(kennelCandidates, dismissed, engaged, facts, weights, stays, stayCounts,
                display, cohort));
        ProductRankResult productRank = rankProducts(productCandidates, keptProducts, dismissed, engaged, productProfiles, facts,
                weights, wC, minSupport, today, goods, purchases, coStats, soldUnits, display);
        byGroup.put(RecoGroup.PRODUCT, productRank.items());
        RecoWeightsSnapshot snapshot = productRank.usedCoPurchase()
                ? weights.snapshotWithCoPurchase(wC)
                : weights.snapshot();
        return new Ranked(now, snapshot, byGroup, safety.notes());
    }

    private record ProductRankResult(List<RecommendedItem> items, boolean usedCoPurchase) {
    }

    private List<RecommendedItem> rankGrooming(List<ServiceInfo> candidates, Set<String> dismissed,
            Map<String, Integer> engaged, Map<Long, ProfileCriteria> profileOf, PetFacts facts, RecoWeights weights, LocalDate today,
            Map<Long, LocalDate> lastServices, Map<Long, Long> counts, RecommendDisplay display, String cohort) {
        // "Từng dùng dịch vụ thẩm mỹ khác": lịch sử có cả khám, tiêm nên phải phân loại theo nhóm của dịch vụ.
        boolean usedAnyGrooming = !lastServices.isEmpty() && catalog.findServices(lastServices.keySet()).stream()
                .anyMatch(s -> s.group() == ServiceGroup.GROOMING);
        long max = candidates.stream().mapToLong(s -> counts.getOrDefault(s.serviceId(), 0L)).max().orElse(0);
        int defaultInterval = config.getInt(ConfigKey.AI_RECO_DEFAULT_GROOM_INTERVAL_DAYS);
        List<RecommendedItem> items = new ArrayList<>();
        for (ServiceInfo s : candidates) {
            if (dismissed.contains("SERVICE:" + s.serviceId())) {
                continue;
            }
            ProfileCriteria criteria = profileOf.get(s.serviceId());
            Optional<Match> match = RecoAttributes.evaluate(criteria, facts);
            if (match.isEmpty()) {
                continue;
            }
            List<ReasonRef> reasonCodes = new ArrayList<>(match.get().reasonCodes());
            BigDecimal h = BigDecimal.ZERO;
            LocalDate last = lastServices.get(s.serviceId());
            if (last != null) {
                long days = Math.max(0, ChronoUnit.DAYS.between(last, today));
                int interval = interval(criteria, defaultInterval);
                if (days >= interval) {
                    h = DUE;
                    reasonCodes.add(RecoReasonGenerator.serviceDue(days));
                } else {
                    h = NOT_DUE_FACTOR.multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(interval), MC);
                    reasonCodes.add(RecoReasonGenerator.serviceRecent(days));
                }
            } else if (usedAnyGrooming) {
                h = USED_OTHER_GROOMING;
                reasonCodes.add(RecoReasonGenerator.usedOtherGrooming());
            }
            BigDecimal p = popularity(counts.getOrDefault(s.serviceId(), 0L), max);
            if (p.signum() > 0) {
                reasonCodes.add(RecoReasonGenerator.cohortPopular(cohort));
            }
            items.add(item(RecoGroup.GROOMING, ItemType.SERVICE, s.serviceId(), s.name(), s.price(),
                    display.priceFromServiceIds().contains(s.serviceId()), null, null,
                    applyEngagementBonus(weights.score(match.get().a(), h, p), engaged, "SERVICE:" + s.serviceId()),
                    reasonCodes));
        }
        return sorted(items);
    }

    private List<RecommendedItem> rankBoarding(List<KennelTypeInfo> candidates, Set<String> dismissed,
            Map<String, Integer> engaged, PetFacts facts, RecoWeights weights, List<StayOfPet> stays,
            Map<Long, Long> counts, RecommendDisplay display, String cohort) {
        List<StayOfPet> real = stays.stream().filter(s -> REAL_STAYS.contains(s.status())).toList();
        long max = candidates.stream().mapToLong(k -> counts.getOrDefault(k.serviceId(), 0L)).max().orElse(0);
        List<RecommendedItem> items = new ArrayList<>();
        for (KennelTypeInfo k : candidates) {
            if (dismissed.contains("SERVICE:" + k.serviceId())) {
                continue;
            }
            // Loài và cân nặng tối đa đã được BR-AI-19 kiểm khi chọn ứng viên: mọi tiêu chí đánh giá được đều khớp, A = 1.
            List<ReasonRef> reasonCodes = new ArrayList<>(List.of(RecoReasonGenerator.speciesMatch(k.species())));
            if (k.maxWeightKg() != null && facts.weightKg() != null) {
                reasonCodes.add(RecoReasonGenerator.kennelMaxWeight(k.maxWeightKg()));
            }
            BigDecimal h = BigDecimal.ZERO;
            if (real.stream().anyMatch(s -> k.serviceId().equals(s.kennelTypeId()))) {
                h = DUE;
                reasonCodes.add(RecoReasonGenerator.stayedSameKennel());
            } else if (!real.isEmpty()) {
                h = STAYED_ELSEWHERE;
                reasonCodes.add(RecoReasonGenerator.stayedBefore());
            }
            BigDecimal p = popularity(counts.getOrDefault(k.serviceId(), 0L), max);
            if (p.signum() > 0) {
                reasonCodes.add(RecoReasonGenerator.cohortPopular(cohort));
            }
            items.add(item(RecoGroup.BOARDING, ItemType.SERVICE, k.serviceId(), k.name(), k.nightlyPrice(),
                    display.priceFromServiceIds().contains(k.serviceId()), "đêm", null,
                    applyEngagementBonus(weights.score(BigDecimal.ONE, h, p), engaged, "SERVICE:" + k.serviceId()),
                    reasonCodes));
        }
        return sorted(items);
    }

    private ProductRankResult rankProducts(List<ProductInfo> candidates, Set<Long> keptIds, Set<String> dismissed,
            Map<String, Integer> engaged, Map<Long, ProfileCriteria> profileOf, PetFacts facts, RecoWeights weights,
            BigDecimal wC, int minSupport, LocalDate today, List<ProductInfo> goods, Map<Long, LocalDate> purchases,
            List<CoPurchaseStat> coStats, Map<Long, Long> sold, RecommendDisplay display) {
        // Chỉ neo và danh mục của sản phẩm cùng loài (hoặc chưa gắn loài) để nhà nhiều thú không trộn chó/mèo (S3/S6).
        Set<Long> validAnchors = purchases.keySet().stream()
                .filter(id -> {
                    ProfileCriteria c = profileOf.get(id);
                    return c == null || c.species() == null
                            || c.species().name().equals(facts.species().name());
                })
                .collect(Collectors.toSet());
        Set<Long> boughtCategories = validAnchors.stream()
                .map(display.products()::get)
                .filter(java.util.Objects::nonNull).map(ProductDisplay::categoryId)
                .collect(Collectors.toCollection(HashSet::new));
        Map<Long, String> anchorNames = new HashMap<>();
        goods.forEach(g -> anchorNames.put(g.productId(), g.name()));
        List<Long> missingNames = validAnchors.stream().filter(id -> !anchorNames.containsKey(id)).toList();
        if (!missingNames.isEmpty() && !coStats.isEmpty() && wC.signum() > 0) {
            catalog.findProducts(missingNames).forEach(p -> anchorNames.put(p.productId(), p.name()));
        }
        Map<Long, CoPurchaseScorer.Hit> coHits = wC.signum() > 0
                ? CoPurchaseScorer.score(validAnchors, coStats, anchorNames, minSupport)
                : Map.of();

        long max = candidates.stream().mapToLong(p -> sold.getOrDefault(p.productId(), 0L)).max().orElse(0);
        int defaultInterval = config.getInt(ConfigKey.AI_RECO_DEFAULT_PRODUCT_INTERVAL_DAYS);
        boolean usedCoPurchase = false;
        List<RecommendedItem> items = new ArrayList<>();
        for (ProductInfo p : candidates) {
            if (!keptIds.contains(p.productId()) || dismissed.contains("PRODUCT:" + p.productId())) {
                continue;
            }
            ProfileCriteria criteria = profileOf.get(p.productId());
            Optional<Match> match = RecoAttributes.evaluate(criteria, facts);
            if (match.isEmpty()) {
                continue;
            }
            List<ReasonRef> reasonCodes = new ArrayList<>(match.get().reasonCodes());
            BigDecimal h = BigDecimal.ZERO;
            LocalDate last = purchases.get(p.productId());
            ProductDisplay shown = display.products().get(p.productId());
            if (last != null) {
                long days = Math.max(0, ChronoUnit.DAYS.between(last, today));
                if (days >= interval(criteria, defaultInterval)) {
                    h = DUE;
                    reasonCodes.add(RecoReasonGenerator.productDue(days));
                }
            } else if (shown != null && boughtCategories.contains(shown.categoryId())) {
                h = SAME_CATEGORY;
                reasonCodes.add(RecoReasonGenerator.sameCategory());
            }
            BigDecimal pop = popularity(sold.getOrDefault(p.productId(), 0L), max);
            if (pop.signum() > 0) {
                reasonCodes.add(RecoReasonGenerator.recentlyPopular());
            }
            CoPurchaseScorer.Hit coHit = coHits.get(p.productId());
            BigDecimal score;
            if (coHit != null) {
                usedCoPurchase = true;
                score = weights.scoreWithCoPurchase(match.get().a(), h, pop, coHit.c(), wC);
                reasonCodes.add(RecoReasonGenerator.coPurchase(coHit.anchorId(), coHit.anchorName()));
            } else {
                score = weights.score(match.get().a(), h, pop);
            }
            items.add(item(RecoGroup.PRODUCT, ItemType.PRODUCT, p.productId(), p.name(), p.price(), false,
                    null, shown == null ? null : shown.imageUrl(),
                    applyEngagementBonus(score, engaged, "PRODUCT:" + p.productId()), reasonCodes));
        }
        return new ProductRankResult(sorted(items), usedCoPurchase);
    }

    private static BigDecimal applyEngagementBonus(BigDecimal baseScore, Map<String, Integer> engaged, String itemKey) {
        int bonus = engaged.getOrDefault(itemKey, 0);
        if (bonus <= 0) {
            return baseScore;
        }
        return baseScore.add(BigDecimal.valueOf(bonus)).min(MAX_SCORE).setScale(1, RoundingMode.HALF_UP);
    }

    private static RecommendedItem item(RecoGroup group, ItemType itemType, Long itemId, String name, long price,
            boolean priceIsFrom, String priceUnit, String imageUrl, BigDecimal score, List<ReasonRef> reasonCodes) {
        List<ReasonRef> codes = List.copyOf(reasonCodes);
        List<String> reasons = codes.stream().map(RecoReasonGenerator::render).toList();
        return new RecommendedItem(group, itemType, itemId, name, price, priceIsFrom, priceUnit, imageUrl, score,
                reasons, codes);
    }

    // ---------------------------------------------------------------- phụ trợ

    private static List<RecommendedItem> sorted(List<RecommendedItem> items) {
        return items.stream().sorted(RANKING).toList();
    }

    private static int interval(ProfileCriteria criteria, int defaultDays) {
        return criteria != null && criteria.repeatIntervalDays() != null ? criteria.repeatIntervalDays() : defaultDays;
    }

    /** {@code P = c / c_max} trong cùng nhóm; {@code c_max = 0} thì {@code P = 0} (07 §7.3). */
    private static BigDecimal popularity(long count, long max) {
        return max <= 0 ? BigDecimal.ZERO : BigDecimal.valueOf(count).divide(BigDecimal.valueOf(max), MC);
    }

    private static Map<Long, ProfileCriteria> criteriaOf(Collection<AiItemProfile> rows, Function<AiItemProfile, Long> idOf) {
        return rows.stream().collect(Collectors.toMap(idOf, AiItemProfile::criteria, (a, b) -> a));
    }

    private int seniorAgeYears(Species species) {
        return config.getInt(switch (species) {
            case DOG -> ConfigKey.AI_RECO_SENIOR_AGE_YEARS_DOG;
            case CAT -> ConfigKey.AI_RECO_SENIOR_AGE_YEARS_CAT;
            case OTHER -> ConfigKey.AI_RECO_SENIOR_AGE_YEARS_OTHER;
        });
    }

    /** "chó con", "mèo lớn tuổi"...: cohort của cột P, đúng như ví dụ "Nhiều chủ chó con chọn" (07 §7.3). */
    private static String cohortWords(Species species, AgeGroup ageGroup) {
        String word = species == Species.OTHER ? "thú cưng" : RecoReasonGenerator.speciesWord(species);
        return switch (ageGroup) {
            case JUNIOR -> word + " con";
            case ADULT -> word + " trưởng thành";
            case SENIOR -> word + " lớn tuổi";
            case UNKNOWN -> word;
        };
    }

    private static RecommendationResponse respond(Long petId, Ranked ranked, RecoWeightsSnapshot weights,
            RecoGroup group, int perGroup, List<CareReminder> reminders) {
        List<RecommendedItem> items = new ArrayList<>();
        for (RecoGroup g : RecoGroup.values()) {
            if (group == null || group == g) {
                items.addAll(ranked.byGroup().getOrDefault(g, List.of()).stream().limit(perGroup).toList());
            }
        }
        List<SafetyNote> safetyNotes = (group == null || group == RecoGroup.PRODUCT) ? ranked.safetyNotes() : List.of();
        return new RecommendationResponse(petId, ranked.generatedAt(), ALGORITHM_VERSION, weights, items,
                safetyNotes, reminders);
    }
}
