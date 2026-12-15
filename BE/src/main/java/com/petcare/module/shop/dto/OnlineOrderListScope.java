package com.petcare.module.shop.dto;

/**
 * Nhóm trạng thái mặc định cho danh sách đơn online của chi nhánh khi không truyền {@code status}:
 * {@code TODO} (việc cần xử lý), {@code HISTORY} (đã giao / hoàn tất / đã hủy), {@code ALL} (mọi trạng thái).
 */
public enum OnlineOrderListScope {
    TODO,
    HISTORY,
    ALL
}

