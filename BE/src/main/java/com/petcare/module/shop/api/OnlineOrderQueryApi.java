package com.petcare.module.shop.api;

import java.time.Instant;
import java.util.List;

/**
 * Owner: shop (BH online). Giao diện chỉ đọc đơn hàng online gần đây của khách cho trợ lý AI.
 */
public interface OnlineOrderQueryApi {

    record RecentOnlineOrder(Long onlineOrderId, String code, Long branchId, OnlineOrderStatus status,
                             long totalAmount, Instant createdAt) {}

    List<RecentOnlineOrder> findRecentByCustomer(Long customerId, int limit);
}

