package com.petcare.module.ai.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.ai.dto.RelatedProductItem;
import com.petcare.module.ai.entity.AiItemProfile;
import com.petcare.module.ai.entity.ProfileCriteria;
import com.petcare.module.ai.entity.ProfileSpecies;
import com.petcare.module.ai.repository.AiItemProfileRepository;
import com.petcare.module.catalog.api.CatalogQueryApi;
import com.petcare.module.catalog.api.CatalogQueryApi.ProductDisplay;
import com.petcare.module.catalog.api.CatalogQueryApi.ProductInfo;
import com.petcare.module.catalog.api.CatalogQueryApi.ProductSaleDisplay;
import com.petcare.module.catalog.api.CatalogQueryApi.RecommendDisplay;
import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.sales.api.OrderQueryApi;
import com.petcare.module.sales.api.OrderQueryApi.CoPurchaseStat;

/**
 * Gợi ý sản phẩm thường mua kèm (co-purchase) và sản phẩm tương tự cùng danh mục / loài cho trang {@code /shop/:id}.
 * Luôn lọc sản phẩm {@code GOODS}, đang kinh doanh, không kê đơn và còn tồn kho ở ít nhất một chi nhánh (BR-AI-18).
 */
@Service
public class RelatedProductService {

    private static final int LOOKBACK_DAYS = 90;
    private static final String CO_PURCHASE = "CO_PURCHASE";
    private static final String SIMILAR = "SIMILAR";

    private final CatalogQueryApi catalog;
    private final StockQueryApi stock;
    private final OrderQueryApi orders;
    private final AiItemProfileRepository profiles;
    private final SystemConfigApi config;
    private final Clock clock;

    public RelatedProductService(CatalogQueryApi catalog, StockQueryApi stock, OrderQueryApi orders,
            AiItemProfileRepository profiles, SystemConfigApi config, Clock clock) {
        this.catalog = catalog;
        this.stock = stock;
        this.orders = orders;
        this.profiles = profiles;
        this.config = config;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<RelatedProductItem> findRelated(Long productId, int limit) {
        if (productId == null || limit <= 0) {
            return List.of();
        }
        List<ProductInfo> goods = catalog.listRecommendable().products().stream()
                .filter(p -> p.type() == ProductType.GOODS && !p.prescription() && p.active())
                .toList();
        boolean anchorValid = goods.stream().anyMatch(p -> p.productId().equals(productId));
        if (!anchorValid) {
            return List.of();
        }

        List<Long> goodsIds = goods.stream().map(ProductInfo::productId).toList();
        Set<Long> inStock = goodsIds.isEmpty() ? Set.of() : stock.findProductIdsInStockAnywhere(goodsIds);
        Map<Long, ProductInfo> candidates = new LinkedHashMap<>();
        for (ProductInfo p : goods) {
            if (!p.productId().equals(productId) && inStock.contains(p.productId())) {
                candidates.put(p.productId(), p);
            }
        }
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<Long> allIds = new ArrayList<>(candidates.keySet());
        allIds.add(productId);
        RecommendDisplay display = catalog.findRecommendDisplay(List.of(), allIds);
        Map<Long, ProductDisplay> displays = display == null || display.products() == null ? Map.of() : display.products();
        Map<Long, ProfileCriteria> profileOf = profiles.findByProductIdIn(allIds).stream()
                .collect(Collectors.toMap(AiItemProfile::getProductId, AiItemProfile::criteria, (a, b) -> a));

        ProfileCriteria anchorProfile = profileOf.get(productId);
        Long anchorCategoryId = displays.get(productId) == null ? null : displays.get(productId).categoryId();
        LocalDate since = LocalDate.now(clock).minusDays(LOOKBACK_DAYS);
        int minSupport = config.getInt(ConfigKey.AI_RECO_COPURCHASE_MIN_SUPPORT);

        List<Picked> picked = new ArrayList<>();
        Set<Long> usedIds = new HashSet<>();

        List<CoPurchaseStat> coStats = orders.findCoPurchaseCounts(List.of(productId), since);
        coStats.stream()
                .filter(s -> productId.equals(s.anchorProductId()) && s.sharedOrders() >= minSupport)
                .filter(s -> candidates.containsKey(s.otherProductId()))
                .filter(s -> compatibleSpecies(anchorProfile, profileOf.get(s.otherProductId())))
                .sorted(Comparator.comparingLong(CoPurchaseStat::sharedOrders).reversed()
                        .thenComparingLong(CoPurchaseStat::otherProductId))
                .limit(limit)
                .forEach(s -> {
                    picked.add(new Picked(candidates.get(s.otherProductId()), CO_PURCHASE, "Khách thường mua kèm"));
                    usedIds.add(s.otherProductId());
                });

        if (picked.size() < limit) {
            Map<Long, Long> soldUnits = orders.sumSoldUnitsByProduct(since);
            List<ProductInfo> compatibleRemaining = candidates.values().stream()
                    .filter(p -> !usedIds.contains(p.productId()))
                    .filter(p -> compatibleSpecies(anchorProfile, profileOf.get(p.productId())))
                    .toList();

            Comparator<ProductInfo> similarRank = Comparator
                    .comparingInt((ProductInfo p) -> similarTier(anchorCategoryId, displays.get(p.productId()),
                            anchorProfile, profileOf.get(p.productId())))
                    .thenComparing(Comparator.comparingLong(
                            (ProductInfo p) -> soldUnits.getOrDefault(p.productId(), 0L)).reversed())
                    .thenComparingLong(ProductInfo::productId);

            // Ưu tiên cùng danh mục trước; thiếu mới mở rộng sang sản phẩm cùng loài còn hàng.
            List<ProductInfo> sameCategory = anchorCategoryId == null ? List.of()
                    : compatibleRemaining.stream()
                            .filter(p -> Objects.equals(anchorCategoryId, categoryOf(displays.get(p.productId()))))
                            .sorted(similarRank)
                            .toList();

            List<ProductInfo> orderedFallback = new ArrayList<>(sameCategory);
            if (picked.size() + orderedFallback.size() < limit) {
                Set<Long> already = sameCategory.stream().map(ProductInfo::productId).collect(Collectors.toSet());
                compatibleRemaining.stream()
                        .filter(p -> !already.contains(p.productId()))
                        .sorted(similarRank)
                        .forEach(orderedFallback::add);
            }

            int remaining = limit - picked.size();
            for (int i = 0; i < Math.min(remaining, orderedFallback.size()); i++) {
                ProductInfo candidate = orderedFallback.get(i);
                String reason = similarReason(anchorCategoryId, displays.get(candidate.productId()),
                        profileOf.get(candidate.productId()));
                picked.add(new Picked(candidate, SIMILAR, reason));
            }
        }

        if (picked.isEmpty()) {
            return List.of();
        }
        List<Long> pickedIds = picked.stream().map(x -> x.product().productId()).toList();
        Map<Long, ProductSaleDisplay> saleDisplays = new HashMap<>(
                catalog.findProductSaleDisplay(pickedIds));

        return picked.stream()
                .map(x -> {
                    ProductInfo p = x.product();
                    ProductDisplay d = displays.get(p.productId());
                    ProductSaleDisplay sd = saleDisplays.get(p.productId());
                    String imageUrl = d != null && d.imageUrl() != null ? d.imageUrl()
                            : (sd == null ? null : sd.imageUrl());
                    String unit = sd == null ? null : sd.unit();
                    return new RelatedProductItem(p.productId(), p.name(), p.price(), unit, imageUrl,
                            x.relationType(), x.reason());
                })
                .toList();
    }

    private record Picked(ProductInfo product, String relationType, String reason) {
    }

    private static boolean compatibleSpecies(ProfileCriteria anchor, ProfileCriteria candidate) {
        if (anchor != null && anchor.species() != null && candidate != null && candidate.species() != null) {
            return anchor.species() == candidate.species();
        }
        return true;
    }

    private static Long categoryOf(ProductDisplay display) {
        return display == null ? null : display.categoryId();
    }

    private static int similarTier(Long anchorCategoryId, ProductDisplay candDisplay,
            ProfileCriteria anchorProfile, ProfileCriteria candProfile) {
        boolean sameCategory = anchorCategoryId != null && Objects.equals(anchorCategoryId, categoryOf(candDisplay));
        boolean exactSameSpecies = anchorProfile != null && anchorProfile.species() != null
                && candProfile != null && anchorProfile.species() == candProfile.species();
        if (sameCategory && exactSameSpecies) {
            return 0;
        }
        if (sameCategory) {
            return 1;
        }
        if (exactSameSpecies) {
            return 2;
        }
        return 3;
    }

    private static String similarReason(Long anchorCategoryId, ProductDisplay candDisplay, ProfileCriteria candProfile) {
        boolean sameCategory = anchorCategoryId != null && Objects.equals(anchorCategoryId, categoryOf(candDisplay));
        ProfileSpecies sp = candProfile == null ? null : candProfile.species();
        if (sameCategory && sp == ProfileSpecies.DOG) {
            return "Cùng danh mục cho chó";
        }
        if (sameCategory && sp == ProfileSpecies.CAT) {
            return "Cùng danh mục cho mèo";
        }
        if (sameCategory) {
            return "Cùng danh mục sản phẩm";
        }
        return "Phù hợp cùng thú cưng";
    }
}

