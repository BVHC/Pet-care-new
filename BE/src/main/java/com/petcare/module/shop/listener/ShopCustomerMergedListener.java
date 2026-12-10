package com.petcare.module.shop.listener;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import com.petcare.module.customer.api.CustomerMergedEvent;

/** Chuyển đơn online và gộp giỏ hàng sang hồ sơ đích khi gộp khách (UC27, BR-KH-12). */
@Component
public class ShopCustomerMergedListener {

    private static final int MAX_CART_LINES = 30;

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    public ShopCustomerMergedListener(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @EventListener
    public void on(CustomerMergedEvent event) {
        Timestamp now = Timestamp.from(clock.instant());
        Long sourceId = event.sourceId();
        Long targetId = event.targetId();

        jdbc.update("UPDATE online_orders SET customer_id = :targetId, updated_at = :now WHERE customer_id = :sourceId",
                new MapSqlParameterSource().addValue("sourceId", sourceId).addValue("targetId", targetId)
                        .addValue("now", now));

        mergeCart(sourceId, targetId, now);
    }

    private void mergeCart(Long sourceId, Long targetId, Timestamp now) {
        Long sourceCartId = null;
        Long targetCartId = null;
        var rows = jdbc.queryForList("""
                SELECT id, customer_id FROM carts
                WHERE customer_id IN (:ids)
                ORDER BY customer_id FOR NO KEY UPDATE
                """, new MapSqlParameterSource("ids", List.of(sourceId, targetId)));
        for (var row : rows) {
            long id = ((Number) row.get("id")).longValue();
            long customerId = ((Number) row.get("customer_id")).longValue();
            if (customerId == sourceId) {
                sourceCartId = id;
            } else if (customerId == targetId) {
                targetCartId = id;
            }
        }
        if (sourceCartId == null) {
            return;
        }
        if (targetCartId == null) {
            jdbc.update("UPDATE carts SET customer_id = :targetId, updated_at = :now WHERE id = :cartId",
                    new MapSqlParameterSource().addValue("targetId", targetId).addValue("now", now)
                            .addValue("cartId", sourceCartId));
            return;
        }

        MapSqlParameterSource mergeParams = new MapSqlParameterSource()
                .addValue("sourceCartId", sourceCartId)
                .addValue("targetCartId", targetCartId)
                .addValue("now", now);

        jdbc.update("""
                UPDATE cart_items t
                SET quantity = LEAST(99, t.quantity + s.quantity), updated_at = :now
                FROM cart_items s
                WHERE t.cart_id = :targetCartId AND s.cart_id = :sourceCartId AND t.product_id = s.product_id
                """, mergeParams);

        Integer targetCountObj = jdbc.queryForObject(
                "SELECT count(*) FROM cart_items WHERE cart_id = :targetCartId",
                new MapSqlParameterSource("targetCartId", targetCartId), Integer.class);
        int remaining = Math.max(0, MAX_CART_LINES - (targetCountObj == null ? 0 : targetCountObj));
        if (remaining > 0) {
            jdbc.update("""
                    INSERT INTO cart_items (cart_id, product_id, quantity, created_at, updated_at)
                    SELECT :targetCartId, s.product_id, s.quantity, s.created_at, :now
                    FROM cart_items s
                    WHERE s.cart_id = :sourceCartId
                      AND NOT EXISTS (
                          SELECT 1 FROM cart_items t
                          WHERE t.cart_id = :targetCartId AND t.product_id = s.product_id)
                    ORDER BY s.id
                    LIMIT :limit
                    """, mergeParams.addValue("limit", remaining));
        }

        jdbc.update("DELETE FROM cart_items WHERE cart_id = :sourceCartId",
                new MapSqlParameterSource("sourceCartId", sourceCartId));
        jdbc.update("DELETE FROM carts WHERE id = :sourceCartId",
                new MapSqlParameterSource("sourceCartId", sourceCartId));
    }
}

