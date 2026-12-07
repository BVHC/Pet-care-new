package com.petcare.module.shop.fsm;

import static com.petcare.module.shop.api.OnlineOrderStatus.CANCELLED;
import static com.petcare.module.shop.api.OnlineOrderStatus.COMPLETED;
import static com.petcare.module.shop.api.OnlineOrderStatus.DELIVERED;
import static com.petcare.module.shop.api.OnlineOrderStatus.DELIVERY_FAILED;
import static com.petcare.module.shop.api.OnlineOrderStatus.PAID;
import static com.petcare.module.shop.api.OnlineOrderStatus.PENDING_PAYMENT;
import static com.petcare.module.shop.api.OnlineOrderStatus.PROCESSING;
import static com.petcare.module.shop.api.OnlineOrderStatus.SHIPPED;

import java.util.Map;
import java.util.Set;

import com.petcare.module.shop.api.OnlineOrderStatus;
import com.petcare.platform.fsm.FsmTransitionTestBase;
import com.petcare.platform.fsm.StateMachineBase;

/**
 * Bản sao độc lập của "Máy trạng thái #14 — Đơn hàng online" (docs/08-tang3-be2-spec.md §B): #1 — → PENDING_PAYMENT,
 * #2 PENDING_PAYMENT → PAID, #3, #4 PENDING_PAYMENT → CANCELLED, #5 PAID → PROCESSING, #6 PROCESSING → SHIPPED,
 * #7 SHIPPED → DELIVERED, #8 SHIPPED → DELIVERY_FAILED, #9 DELIVERY_FAILED → SHIPPED, #11, #12 DELIVERED → COMPLETED.
 * #10 và #13 (hủy đơn đã thanh toán) bỏ ở ADR-0156, nên PAID / PROCESSING / DELIVERY_FAILED → CANCELLED phải bị từ chối
 * (ADR-0163 D3). COMPLETED và CANCELLED là trạng thái cuối.
 */
class OnlineOrderTransitionHandlerTest extends FsmTransitionTestBase<OnlineOrderStatus> {

    @Override
    protected StateMachineBase<OnlineOrderStatus> handler() {
        return new OnlineOrderTransitionHandler();
    }

    @Override
    protected Class<OnlineOrderStatus> stateType() {
        return OnlineOrderStatus.class;
    }

    @Override
    protected Map<OnlineOrderStatus, Set<OnlineOrderStatus>> expectedTransitions() {
        return Map.of(
                PENDING_PAYMENT, Set.of(PAID, CANCELLED),
                PAID, Set.of(PROCESSING),
                PROCESSING, Set.of(SHIPPED, CANCELLED),
                SHIPPED, Set.of(DELIVERED, DELIVERY_FAILED),
                DELIVERY_FAILED, Set.of(SHIPPED),
                DELIVERED, Set.of(COMPLETED));
    }

    @Override
    protected Set<OnlineOrderStatus> expectedInitialStates() {
        return Set.of(PENDING_PAYMENT, PROCESSING);
    }
}
