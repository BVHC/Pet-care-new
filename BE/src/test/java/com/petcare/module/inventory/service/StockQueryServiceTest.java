package com.petcare.module.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.inventory.repository.InventoryQueryRepository;
import com.petcare.platform.config.TimeConfig;

/**
 * Đọc tồn khả dụng cho trang công khai (BR-CK-03, BR-KO-01). Lô hết hạn khi {@code expiry_date < hôm nay}; "hôm nay" là
 * ngày lịch giờ Việt Nam, không phải ngày UTC — sai ngày thì lô hết hạn hôm qua vẫn bị tính là còn hàng.
 */
class StockQueryServiceTest {

    /** 20/12 17:30 UTC = 21/12 00:30 giờ Việt Nam. */
    private static final Instant JUST_AFTER_VN_MIDNIGHT = Instant.parse("2026-12-20T17:30:00Z");
    private static final LocalDate VN_TODAY = LocalDate.of(2026, 12, 21);

    private final InventoryQueryRepository inventory = mock(InventoryQueryRepository.class);
    private final StockQueryService service = new StockQueryService(inventory,
            Clock.fixed(JUST_AFTER_VN_MIDNIGHT, TimeConfig.BUSINESS_ZONE));

    @Test
    @DisplayName("BR-CK-03: chi nhánh còn hàng tính theo ngày Việt Nam (00:30 ngày 21 giờ VN vẫn là 20/12 UTC)")
    void branchesInStockUseTheVietnamDate() {
        when(inventory.branchIdsWithAvailableStock(List.of(30L), VN_TODAY)).thenReturn(Map.of(30L, List.of(1L)));

        assertThat(service.branchIdsWithAvailableStock(List.of(30L))).containsEntry(30L, List.of(1L));
        verify(inventory).branchIdsWithAvailableStock(List.of(30L), VN_TODAY);
    }

    @Test
    @DisplayName("BR-CK-03: sản phẩm còn hàng ở một chi nhánh (lọc trang công khai) dùng cùng ngày Việt Nam")
    void productsInStockAtABranchUseTheVietnamDate() {
        when(inventory.productIdsWithAvailableStock(1L, VN_TODAY)).thenReturn(Set.of(30L));

        assertThat(service.productIdsWithAvailableStock(1L)).containsExactly(30L);
    }

    @Test
    @DisplayName("BR-KO-01: tồn khả dụng một sản phẩm / nhiều sản phẩm dùng ngày Việt Nam")
    void availableQuantityUsesTheVietnamDate() {
        when(inventory.availableQuantity(1L, 30L, VN_TODAY)).thenReturn(4);
        when(inventory.availableQuantities(1L, List.of(30L), VN_TODAY)).thenReturn(Map.of(30L, 4));

        assertThat(service.availableQuantity(1L, 30L)).isEqualTo(4);
        assertThat(service.findAvailableQuantity(1L, List.of(30L))).containsEntry(30L, 4);
    }

    @Test
    @DisplayName("BR-CK-03: API chi nhánh còn hàng chỉ trả id chi nhánh, không trả số lượng")
    void branchesInStockApiCarriesNoQuantity() throws NoSuchMethodException {
        Method many = StockQueryApi.class.getMethod("branchIdsWithAvailableStock", java.util.Collection.class);
        Method one = StockQueryApi.class.getMethod("branchIdsWithAvailableStock", Long.class);

        ParameterizedType map = (ParameterizedType) many.getGenericReturnType();
        assertThat(map.getActualTypeArguments()[1].getTypeName()).isEqualTo("java.util.List<java.lang.Long>");
        assertThat(one.getGenericReturnType().getTypeName()).isEqualTo("java.util.List<java.lang.Long>");
    }
}
