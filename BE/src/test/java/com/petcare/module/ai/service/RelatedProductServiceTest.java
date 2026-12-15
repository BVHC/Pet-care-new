package com.petcare.module.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
import com.petcare.module.catalog.api.CatalogQueryApi.Recommendable;
import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.sales.api.OrderQueryApi;
import com.petcare.module.sales.api.OrderQueryApi.CoPurchaseStat;
import com.petcare.platform.config.TimeConfig;
import com.petcare.support.MutableClock;

class RelatedProductServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    private final CatalogQueryApi catalog = mock(CatalogQueryApi.class);
    private final StockQueryApi stock = mock(StockQueryApi.class);
    private final OrderQueryApi orders = mock(OrderQueryApi.class);
    private final AiItemProfileRepository profiles = mock(AiItemProfileRepository.class);
    private final SystemConfigApi config = mock(SystemConfigApi.class);
    private final MutableClock clock = new MutableClock(
            TODAY.atTime(10, 0).atZone(TimeConfig.BUSINESS_ZONE).toInstant());

    private final Map<Long, ProductInfo> catalogProducts = new HashMap<>();
    private final Set<Long> inStock = new HashSet<>();
    private final Map<Long, ProductDisplay> displays = new HashMap<>();
    private final Map<Long, ProductSaleDisplay> saleDisplays = new HashMap<>();
    private final Map<Long, ProfileCriteria> profileMap = new HashMap<>();
    private List<CoPurchaseStat> coStats = List.of();
    private Map<Long, Long> soldUnits = Map.of();

    private RelatedProductService service;

    @BeforeEach
    void setUp() {
        when(config.getInt(ConfigKey.AI_RECO_COPURCHASE_MIN_SUPPORT)).thenReturn(3);
        when(catalog.listRecommendable()).thenAnswer(i -> new Recommendable(List.of(), List.of(),
                catalogProducts.values().stream().toList()));
        when(stock.findProductIdsInStockAnywhere(any())).thenAnswer(i -> inStock);
        when(catalog.findRecommendDisplay(any(), any())).thenAnswer(i -> new RecommendDisplay(Set.of(), displays));
        when(catalog.findProductSaleDisplay(any())).thenAnswer(i -> saleDisplays);
        when(profiles.findByProductIdIn(any())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .filter(profileMap::containsKey)
                .map(id -> AiItemProfile.forProduct(id, profileMap.get(id), 1L))
                .toList());
        when(orders.findCoPurchaseCounts(any(), any())).thenAnswer(i -> coStats);
        when(orders.sumSoldUnitsByProduct(any())).thenAnswer(i -> soldUnits);

        service = new RelatedProductService(catalog, stock, orders, profiles, config, clock);
    }

    private void addGoods(long id, String name, long categoryId, ProfileSpecies species, boolean active, boolean rx,
            boolean stocked) {
        catalogProducts.put(id, new ProductInfo(id, name, ProductType.GOODS, rx, false, null, id * 10_000L, active));
        displays.put(id, new ProductDisplay(categoryId, "/imgs/p" + id + ".jpg"));
        saleDisplays.put(id, new ProductSaleDisplay("túi", "/imgs/p" + id + ".jpg"));
        if (species != null) {
            profileMap.put(id, new ProfileCriteria(species, null, null, null, null, List.of(), null,
                    true, true, List.of()));
        }
        if (stocked) {
            inStock.add(id);
        }
    }

    @Test
    void returnsCoPurchaseFirstThenSameCategorySameSpeciesAndExcludesOppositeSpeciesOrOutOfStock() {
        addGoods(1L, "Hạt chó A", 1L, ProfileSpecies.DOG, true, false, true);
        addGoods(2L, "Pate mèo B", 1L, ProfileSpecies.CAT, true, false, true);
        addGoods(10L, "Hạt chó cao cấp", 1L, ProfileSpecies.DOG, true, false, true);
        addGoods(47L, "Xương chải răng chó", 2L, ProfileSpecies.DOG, true, false, true);
        addGoods(71L, "Sữa tắm chó", 4L, ProfileSpecies.DOG, true, false, false); // hết hàng
        addGoods(99L, "Thuốc kê đơn", 1L, ProfileSpecies.DOG, true, true, true);
        addGoods(100L, "Sản phẩm ngừng bán", 1L, ProfileSpecies.DOG, false, false, true);
        addGoods(101L, "Đồ dùng chung", 1L, null, true, false, true);

        coStats = List.of(
                new CoPurchaseStat(1L, 47L, 5L, 5L),
                new CoPurchaseStat(1L, 2L, 4L, 5L),   // khác loài DOG vs CAT -> loại
                new CoPurchaseStat(1L, 71L, 4L, 5L)); // hết hàng -> loại
        soldUnits = Map.of(10L, 20L, 101L, 5L);

        List<RelatedProductItem> result = service.findRelated(1L, 4);

        assertThat(result).extracting(RelatedProductItem::productId)
                .containsExactly(47L, 10L, 101L);
        assertThat(result.get(0).relationType()).isEqualTo("CO_PURCHASE");
        assertThat(result.get(0).unit()).isEqualTo("túi");
        assertThat(result.get(1).relationType()).isEqualTo("SIMILAR");
        assertThat(result.get(1).reason()).isEqualTo("Cùng danh mục cho chó");
    }

    @Test
    void unknownOrPrescriptionAnchorReturnsEmpty() {
        catalogProducts.put(3L, new ProductInfo(3L, "Amoxicillin", ProductType.DRUG, true, true, null, 50_000L, true));

        assertThat(service.findRelated(999L, 4)).isEmpty();
        assertThat(service.findRelated(3L, 4)).isEmpty();
    }
}

