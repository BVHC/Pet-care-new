package com.petcare.module.inventory.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.petcare.module.catalog.api.ProductType;

/**
 * Đường đọc phục vụ truy vết lô (stockops-v1 #12–13, BR-KO-13). Tách riêng khỏi {@link InventoryQueryRepository} để
 * không trộn lọc tồn khả dụng với tìm kiếm cả lô đã hết hàng.
 */
@Repository
public class LotTraceQueryRepository {

    public record LotRow(Long lotId, Long productId, String productName, ProductType productType, String lotNumber,
                         LocalDate expiryDate, Long branchId, int quantity) {
    }

    public record OrderTraceRef(String code, Long customerId, Long petId) {
    }

    private static final String LOT_SELECT = """
            SELECT l.id AS lot_id, p.id AS product_id, p.name AS product_name, p.product_type,
                   l.lot_number, l.expiry_date, i.branch_id, l.quantity
            FROM stock_lots l
            JOIN inventory_items i ON i.id = l.inventory_item_id
            JOIN products p ON p.id = i.product_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public LotTraceQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long countLots(long branchId, String lotNumberNeedle, Long productId, boolean medicalOnly) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        Long total = jdbc.queryForObject(
                "SELECT count(*) FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id "
                        + "JOIN products p ON p.id = i.product_id"
                        + whereClause(branchId, lotNumberNeedle, productId, medicalOnly, params),
                params, Long.class);
        return total == null ? 0 : total;
    }

    public List<LotRow> findLotsPage(long branchId, String lotNumberNeedle, Long productId, boolean medicalOnly,
            long offset, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = LOT_SELECT + whereClause(branchId, lotNumberNeedle, productId, medicalOnly, params)
                + " ORDER BY l.id DESC LIMIT :limit OFFSET :offset";
        params.addValue("limit", limit).addValue("offset", offset);
        return jdbc.query(sql, params, (rs, rowNum) -> mapLotRow(rs));
    }

    public Optional<LotRow> findLotById(long lotId) {
        return jdbc.query(LOT_SELECT + " WHERE l.id = :lotId",
                new MapSqlParameterSource("lotId", lotId),
                (rs, rowNum) -> mapLotRow(rs)).stream().findFirst();
    }

    public Map<Long, String> findReceiptCodes(Collection<Long> ids) {
        return findCodeMap("stock_receipts", ids);
    }

    public Map<Long, String> findAdjustmentCodes(Collection<Long> ids) {
        return findCodeMap("stock_adjustments", ids);
    }

    public Map<Long, String> findTransferCodes(Collection<Long> ids) {
        return findCodeMap("stock_transfers", ids);
    }

    public Map<Long, String> findVisitCodes(Collection<Long> ids) {
        return findCodeMap("visits", ids);
    }

    public Map<Long, OrderTraceRef> findOrderRefs(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, OrderTraceRef> result = new LinkedHashMap<>();
        jdbc.query("""
                SELECT o.id, o.code, o.customer_id, v.pet_id
                FROM orders o
                LEFT JOIN visits v ON v.id = o.visit_id
                WHERE o.id IN (:ids)
                """, new MapSqlParameterSource("ids", ids), rs -> {
            result.put(rs.getLong("id"), new OrderTraceRef(
                    rs.getString("code"),
                    rs.getObject("customer_id", Long.class),
                    rs.getObject("pet_id", Long.class)));
        });
        return result;
    }

    private Map<Long, String> findCodeMap(String table, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> result = new LinkedHashMap<>();
        jdbc.query("SELECT id, code FROM " + table + " WHERE id IN (:ids)",
                new MapSqlParameterSource("ids", ids), rs -> {
                    result.put(rs.getLong("id"), rs.getString("code"));
                });
        return result;
    }

    private static String whereClause(long branchId, String lotNumberNeedle, Long productId, boolean medicalOnly,
            MapSqlParameterSource params) {
        StringBuilder sql = new StringBuilder(" WHERE i.branch_id = :branchId");
        params.addValue("branchId", branchId);
        if (medicalOnly) {
            sql.append(" AND p.product_type IN ('DRUG', 'VACCINE')");
        }
        if (productId != null) {
            sql.append(" AND i.product_id = :productId");
            params.addValue("productId", productId);
        }
        if (lotNumberNeedle != null) {
            sql.append(" AND l.lot_number ILIKE :lotNumber ESCAPE '!'");
            String escaped = lotNumberNeedle.replace("!", "!!").replace("%", "!%").replace("_", "!_");
            params.addValue("lotNumber", "%" + escaped + "%");
        }
        return sql.toString();
    }

    private static LotRow mapLotRow(ResultSet rs) throws SQLException {
        java.sql.Date expiry = rs.getDate("expiry_date");
        return new LotRow(
                rs.getLong("lot_id"),
                rs.getLong("product_id"),
                rs.getString("product_name"),
                ProductType.valueOf(rs.getString("product_type")),
                rs.getString("lot_number"),
                expiry == null ? null : expiry.toLocalDate(),
                rs.getLong("branch_id"),
                rs.getInt("quantity"));
    }
}

