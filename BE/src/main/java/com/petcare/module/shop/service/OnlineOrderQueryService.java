package com.petcare.module.shop.service;

import java.sql.Timestamp;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.petcare.module.shop.api.OnlineOrderQueryApi;
import com.petcare.module.shop.api.OnlineOrderStatus;

/**
 * Cài đặt chỉ đọc {@link OnlineOrderQueryApi} bằng JDBC.
 */
@Service
public class OnlineOrderQueryService implements OnlineOrderQueryApi {

    private final JdbcTemplate jdbc;

    public OnlineOrderQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<RecentOnlineOrder> findRecentByCustomer(Long customerId, int limit) {
        if (customerId == null) {
            return List.of();
        }
        int clamped = Math.max(1, limit);
        return jdbc.query("""
                SELECT oo.id, oo.code, oo.branch_id, oo.status, (o.total_amount + oo.shipping_fee) AS total_amount, oo.created_at
                FROM online_orders oo
                JOIN orders o ON o.id = oo.order_id
                WHERE oo.customer_id = ?
                ORDER BY oo.created_at DESC, oo.id DESC
                LIMIT ?
                """, (rs, n) -> {
            Timestamp ts = rs.getTimestamp("created_at");
            return new RecentOnlineOrder(
                    rs.getLong("id"),
                    rs.getString("code"),
                    rs.getLong("branch_id"),
                    OnlineOrderStatus.valueOf(rs.getString("status")),
                    rs.getLong("total_amount"),
                    ts != null ? ts.toInstant() : null);
        }, customerId, clamped);
    }

    @Override
    public long countUnfinishedByBranch(Long branchId) {
        if (branchId == null) {
            return 0;
        }
        Long count = jdbc.queryForObject(
                "SELECT count(*) FROM online_orders WHERE branch_id = ? AND status NOT IN ('COMPLETED', 'CANCELLED')",
                Long.class, branchId);
        return count == null ? 0 : count;
    }
}

