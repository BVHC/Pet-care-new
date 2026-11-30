package com.petcare.module;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.boarding.api.BoardingQueryApi;
import com.petcare.module.inventory.api.StockApi;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.sales.api.CashierShiftQueryApi;
import com.petcare.module.sales.api.OrderQueryApi;
import com.petcare.module.shop.api.OnlineOrderApi;

/**
 * Nối dây các interface chéo tầng 3 của BE-2 trong Spring thật (T55c, docs/adr/0117): mỗi interface có đúng một bean (không
 * mơ hồ khi tiêm) và method mới mà bản thật chưa ghi đè ném {@link UnsupportedOperationException} chứ không trả giá trị giả.
 * Với interface đã có bản thật (inventory, sales, customer, catalog, branch, boarding) bean là lớp thật kế thừa thân
 * {@code default}; {@code OnlineOrderApi} của shop có bản thật từ UC63 (docs/adr/0159), cổng thanh toán từ task 127. Gọi trong transaction vì bản
 * thật của method ghi chạy {@code MANDATORY} (06 §1).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class Tier3Be2ContractWiringIT {

    @Autowired private TransactionTemplate tx;
    @Autowired private StockApi stock;
    @Autowired private StockQueryApi stockQuery;
    @Autowired private OrderQueryApi orders;
    @Autowired private CashierShiftQueryApi shiftQuery;
    @Autowired private BoardingQueryApi boarding;
    @Autowired private OnlineOrderApi onlineOrders;

    @Test
    void existingRealBeansInheritThePlaceholderDefaults() {
        StockApi.OrderRef ref = new StockApi.OrderRef(1L, 2L);

        assertPlaceholder(() -> stock.transferOut(1L, 2L, List.of(), 3L));
        assertPlaceholder(() -> stockQuery.sumQuantityByBranch(1L));
        assertPlaceholder(() -> orders.countOpenByBranch(1L));
        assertPlaceholder(() -> shiftQuery.hasOpenShift(1L));
        assertPlaceholder(() -> boarding.countActiveStaysByBranch(1L));
    }

    @Test
    void onlineOrderApiIsBackedByItsRealBean() {
        // UC63 (docs/adr/0159): bản thật thay OnlineOrderApiPlaceholder; đúng một bean (tiêm không mơ hồ)
        assertThat(AopUtils.getTargetClass(onlineOrders).getSimpleName()).isEqualTo("OnlineOrderPaymentService");
    }

    private void assertPlaceholder(Runnable call) {
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> call.run()))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("placeholder T55c");
    }
}
