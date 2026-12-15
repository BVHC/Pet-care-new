package com.petcare.module.inventory.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.inventory.api.StockReportApi;
import com.petcare.module.inventory.dto.InventoryItemResponse;
import com.petcare.module.inventory.dto.StockLotResponse;

/**
 * Đường đọc của tồn kho (inventory-v1 #11–13; {@code StockQueryApi}; docs/adr/0042). <b>Lệch có chủ đích khỏi ranh
 * giới module:</b> JOIN thẳng bảng {@code products} của catalog (chỉ đọc, chỉ các cột {@code id, sku, name, unit,
 * product_type, tracks_expiry, is_active}) để lọc theo tên / SKU / loại và phân trang trong một câu SQL — cả hai module
 * cùng BE-2; đổi các cột đó ở catalog phải sửa lớp này ({@code InventoryViewIT} bắt). Truy vấn động chỉ ghép điều kiện
 * đã gửi (không {@code :x IS NULL OR …}, ADR-0038). Hết hạn = {@code expiry_date < :today}. Cờ {@code expiringSoon}
 * (docs/adr/0088) tính trong Java từ cột đã có so với {@code warnDate} = hôm nay + [CFG] ngày cảnh báo, do service đọc
 * một lần mỗi request; không thêm bind SQL.
 */
@Repository
public class InventoryQueryRepository {

    /** Điều kiện lọc danh sách; trường null = không gửi. */
    public record Filter(long branchId, LocalDate today, String q, ProductType productType, boolean belowMin,
            Integer expiringWithinDays) {
    }

    private static final String ITEM_SELECT = """
            SELECT p.id AS product_id, p.name, p.sku, p.unit, p.product_type, p.tracks_expiry,
                   COALESCE(i.min_quantity, 0) AS min_quantity,
                   COALESCE(t.total, 0) AS total, COALESCE(t.available, 0) AS available,
                   COALESCE(t.expired, 0) AS expired, t.nearest
            """;

    private static final String ITEM_FROM = """
            FROM products p
            LEFT JOIN inventory_items i ON i.product_id = p.id AND i.branch_id = :branchId
            LEFT JOIN LATERAL (
                SELECT SUM(l.quantity) AS total,
                       GREATEST(0, COALESCE(SUM(l.quantity) FILTER (WHERE l.expiry_date IS NULL
                                                                     OR l.expiry_date >= :today), 0)
                                  - COALESCE((SELECT SUM(r.quantity) FROM stock_reservations r
                                              WHERE r.branch_id = :branchId AND r.product_id = p.id
                                                AND r.status = 'HELD'), 0)) AS available,
                       SUM(l.quantity) FILTER (WHERE l.expiry_date < :today) AS expired,
                       MIN(l.expiry_date) FILTER (WHERE l.quantity > 0 AND l.expiry_date >= :today) AS nearest
                FROM stock_lots l WHERE l.inventory_item_id = i.id) t ON true
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public InventoryQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- danh sách / chi tiết tồn

    public long count(Filter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        Long total = jdbc.queryForObject("SELECT count(*) " + ITEM_FROM + where(filter, params), params, Long.class);
        return total == null ? 0 : total;
    }

    public List<InventoryItemResponse> findPage(Filter filter, LocalDate warnDate, long offset, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = ITEM_SELECT + ITEM_FROM + where(filter, params)
                + " ORDER BY p.name, p.id LIMIT :limit OFFSET :offset";
        params.addValue("limit", limit).addValue("offset", offset);
        return jdbc.query(sql, params, (rs, rowNum) -> mapItem(rs, warnDate));
    }

    /** Một sản phẩm (kể cả ngừng kinh doanh); chưa có dòng tồn thì toàn 0. */
    public Optional<InventoryItemResponse> findItem(long branchId, long productId, LocalDate today,
            LocalDate warnDate) {
        return jdbc.query(ITEM_SELECT + ITEM_FROM + " WHERE p.id = :productId",
                new MapSqlParameterSource("branchId", branchId).addValue("today", today)
                        .addValue("productId", productId), (rs, rowNum) -> mapItem(rs, warnDate)).stream().findFirst();
    }

    /**
     * Sản phẩm đang kinh doanh, cộng sản phẩm đã ngừng nhưng chi nhánh còn số dư (quyết định T18): không để hàng còn tồn
     * biến mất khỏi màn hình kho.
     */
    private static String where(Filter filter, MapSqlParameterSource params) {
        StringBuilder sql = new StringBuilder(" WHERE (p.is_active OR COALESCE(t.total, 0) > 0)");
        params.addValue("branchId", filter.branchId()).addValue("today", filter.today());
        if (filter.q() != null) {
            sql.append(" AND (p.name ILIKE :q ESCAPE '!' OR p.sku ILIKE :q ESCAPE '!')");
            params.addValue("q", "%" + filter.q().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        if (filter.productType() != null) {
            sql.append(" AND p.product_type = :productType");
            params.addValue("productType", filter.productType().name());
        }
        if (filter.belowMin()) {
            sql.append(" AND COALESCE(t.available, 0) < COALESCE(i.min_quantity, 0)");
        }
        if (filter.expiringWithinDays() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM stock_lots x WHERE x.inventory_item_id = i.id AND x.quantity > 0"
                    + " AND x.expiry_date IS NOT NULL AND x.expiry_date <= :limitDate)");
            params.addValue("limitDate", filter.today().plusDays(filter.expiringWithinDays()));
        }
        return sql.toString();
    }

    // ---------------------------------------------------------------- lô

    /** Lô còn số dư của (chi nhánh, sản phẩm), thứ tự FEFO: hạn tăng dần, lô mặc định (không hạn) sau cùng. */
    public List<StockLotResponse> findLots(long branchId, long productId, LocalDate today, LocalDate warnDate) {
        return jdbc.query("""
                SELECT l.id, l.lot_number, l.expiry_date, l.quantity, l.is_default,
                       (l.expiry_date IS NOT NULL AND l.expiry_date < :today) AS expired
                FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                WHERE i.branch_id = :branchId AND i.product_id = :productId AND l.quantity > 0
                ORDER BY l.expiry_date ASC NULLS LAST, l.id
                """, new MapSqlParameterSource("branchId", branchId).addValue("productId", productId)
                .addValue("today", today), (rs, rowNum) -> mapLot(rs, warnDate));
    }

    // ---------------------------------------------------------------- StockQueryApi

    /** Tồn khả dụng: tổng lô chưa hết hạn (BR-KO-01) trừ phần HELD (BR-BH-09), tối thiểu 0. */
    public int availableQuantity(long branchId, long productId, LocalDate today) {
        Long total = jdbc.queryForObject("""
                SELECT GREATEST(0, COALESCE(SUM(l.quantity), 0)
                       - COALESCE((SELECT SUM(r.quantity) FROM stock_reservations r
                                   WHERE r.branch_id = :branchId AND r.product_id = :productId
                                     AND r.status = 'HELD'), 0))
                FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                WHERE i.branch_id = :branchId AND i.product_id = :productId
                  AND (l.expiry_date IS NULL OR l.expiry_date >= :today)
                """, new MapSqlParameterSource("branchId", branchId).addValue("productId", productId)
                .addValue("today", today), Long.class);
        return total == null ? 0 : Math.toIntExact(Math.min(total, Integer.MAX_VALUE));
    }

    /** Như {@link #availableQuantity} cho nhiều sản phẩm bằng một câu; sản phẩm không có lô có giá trị 0. */
    public Map<Long, Integer> availableQuantities(long branchId, Collection<Long> productIds, LocalDate today) {
        Map<Long, Integer> result = new LinkedHashMap<>();
        if (productIds.isEmpty()) {
            return result;
        }
        productIds.forEach(id -> result.put(id, 0));
        jdbc.query("""
                SELECT i.product_id AS product_id,
                       GREATEST(0, COALESCE(SUM(l.quantity), 0)
                       - COALESCE((SELECT SUM(r.quantity) FROM stock_reservations r
                                   WHERE r.branch_id = :branchId AND r.product_id = i.product_id
                                     AND r.status = 'HELD'), 0)) AS total
                FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                WHERE i.branch_id = :branchId AND i.product_id IN (:productIds)
                  AND (l.expiry_date IS NULL OR l.expiry_date >= :today)
                GROUP BY i.product_id
                """, new MapSqlParameterSource("branchId", branchId).addValue("productIds", productIds)
                .addValue("today", today), rs -> {
                    result.put(rs.getLong("product_id"), Math.toIntExact(Math.min(rs.getLong("total"),
                            Integer.MAX_VALUE)));
                });
        return result;
    }

    /**
     * Tồn khả dụng toàn chuỗi của nhiều sản phẩm bằng một câu: Σ lô chưa hết hạn (mọi chi nhánh) − Σ {@code HELD}, tối thiểu 0;
     * sản phẩm không có lô có giá trị 0.
     */
    public Map<Long, Long> chainAvailableQuantities(Collection<Long> productIds, LocalDate today) {
        Map<Long, Long> result = new LinkedHashMap<>();
        if (productIds.isEmpty()) {
            return result;
        }
        productIds.forEach(id -> result.put(id, 0L));
        jdbc.query("""
                SELECT t.product_id AS product_id, SUM(t.qty) AS total
                FROM (SELECT i.product_id, SUM(l.quantity) AS qty
                      FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                      WHERE i.product_id IN (:productIds) AND (l.expiry_date IS NULL OR l.expiry_date >= :today)
                      GROUP BY i.product_id
                      UNION ALL
                      SELECT r.product_id, -SUM(r.quantity)
                      FROM stock_reservations r
                      WHERE r.product_id IN (:productIds) AND r.status = 'HELD'
                      GROUP BY r.product_id) t
                GROUP BY t.product_id
                """, new MapSqlParameterSource("productIds", productIds).addValue("today", today),
                rs -> {
                    result.put(rs.getLong("product_id"), Math.max(0L, rs.getLong("total")));
                });
        return result;
    }

    public List<Long> branchIdsWithAvailableStock(long productId, LocalDate today) {
        return jdbc.queryForList("""
                SELECT t.branch_id
                FROM (SELECT i.branch_id, i.product_id, SUM(l.quantity) AS qty
                      FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                      WHERE i.product_id = :productId AND l.quantity > 0
                        AND (l.expiry_date IS NULL OR l.expiry_date >= :today)
                      GROUP BY i.branch_id, i.product_id) t
                WHERE t.qty - COALESCE((SELECT SUM(r.quantity) FROM stock_reservations r
                                        WHERE r.branch_id = t.branch_id AND r.product_id = t.product_id
                                          AND r.status = 'HELD'), 0) > 0
                ORDER BY t.branch_id
                """, new MapSqlParameterSource("productId", productId).addValue("today", today), Long.class);
    }

    /** Như {@link #branchIdsWithAvailableStock(long, LocalDate)} cho nhiều sản phẩm một câu SQL; key đủ mọi id. */
    public Map<Long, List<Long>> branchIdsWithAvailableStock(Collection<Long> productIds, LocalDate today) {
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        if (productIds.isEmpty()) {
            return result;
        }
        productIds.forEach(id -> result.put(id, new ArrayList<>()));
        jdbc.query("""
                SELECT t.product_id AS product_id, t.branch_id AS branch_id
                FROM (SELECT i.product_id, i.branch_id, SUM(l.quantity) AS qty
                      FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                      WHERE i.product_id IN (:productIds) AND l.quantity > 0
                        AND (l.expiry_date IS NULL OR l.expiry_date >= :today)
                      GROUP BY i.product_id, i.branch_id) t
                WHERE t.qty - COALESCE((SELECT SUM(r.quantity) FROM stock_reservations r
                                        WHERE r.branch_id = t.branch_id AND r.product_id = t.product_id
                                          AND r.status = 'HELD'), 0) > 0
                ORDER BY t.product_id, t.branch_id
                """, new MapSqlParameterSource("productIds", productIds).addValue("today", today),
                rs -> {
                    result.get(rs.getLong("product_id")).add(rs.getLong("branch_id"));
                });
        return result;
    }

    /** Sản phẩm còn tồn khả dụng tại một chi nhánh. */
    public Set<Long> productIdsWithAvailableStock(long branchId, LocalDate today) {
        return new LinkedHashSet<>(jdbc.queryForList("""
                SELECT t.product_id
                FROM (SELECT i.product_id, SUM(l.quantity) AS qty
                      FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                      WHERE i.branch_id = :branchId AND l.quantity > 0
                        AND (l.expiry_date IS NULL OR l.expiry_date >= :today)
                      GROUP BY i.product_id) t
                WHERE t.qty - COALESCE((SELECT SUM(r.quantity) FROM stock_reservations r
                                        WHERE r.branch_id = :branchId AND r.product_id = t.product_id
                                          AND r.status = 'HELD'), 0) > 0
                ORDER BY t.product_id
                """, new MapSqlParameterSource("branchId", branchId).addValue("today", today), Long.class));
    }

    /**
     * I-5 (07 §11): trong các sản phẩm đã cho, những sản phẩm có tồn khả dụng &gt; 0 ở ít nhất một chi nhánh. Tồn của một
     * chi nhánh = lô chưa hết hạn (BR-KO-01) trừ phần đang giữ {@code HELD} (BR-BH-09, 08 §G); không lọc trạng thái chi nhánh.
     */
    public Set<Long> productIdsInStockAnywhere(Collection<Long> productIds, LocalDate today) {
        if (productIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        return new LinkedHashSet<>(jdbc.queryForList("""
                SELECT DISTINCT t.product_id
                FROM (SELECT i.branch_id, i.product_id, SUM(l.quantity) AS qty
                      FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                      WHERE i.product_id IN (:productIds) AND (l.expiry_date IS NULL OR l.expiry_date >= :today)
                      GROUP BY i.branch_id, i.product_id) t
                WHERE t.qty - COALESCE((SELECT SUM(r.quantity) FROM stock_reservations r
                                        WHERE r.branch_id = t.branch_id AND r.product_id = t.product_id
                                          AND r.status = 'HELD'), 0) > 0
                ORDER BY t.product_id
                """, new MapSqlParameterSource("productIds", productIds).addValue("today", today), Long.class));
    }

    /** Mọi biến động của một lô theo thứ tự thời gian tăng dần (BR-KO-13). */
    public List<com.petcare.module.inventory.api.StockQueryApi.LotMovement> findMovementsOfLot(long lotId) {
        return jdbc.query("""
                SELECT id, movement_type, quantity_delta, balance_after, source_type, source_id, created_by, created_at
                FROM stock_movements
                WHERE stock_lot_id = :lotId
                ORDER BY created_at ASC, id ASC
                """, new MapSqlParameterSource("lotId", lotId), (rs, i) -> new com.petcare.module.inventory.api.StockQueryApi.LotMovement(
                rs.getLong("id"),
                rs.getString("movement_type"),
                rs.getInt("quantity_delta"),
                rs.getInt("balance_after"),
                rs.getString("source_type"),
                rs.getLong("source_id"),
                rs.getLong("created_by"),
                rs.getTimestamp("created_at").toInstant()));
    }

    /** Còn số dư ở bất kỳ chi nhánh nào, kể cả lô đã hết hạn (BR-SP-05: vẫn phải xử lý lô đó). */
    public boolean hasStockAnywhere(long productId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                               WHERE i.product_id = :productId AND l.quantity > 0)
                """, new MapSqlParameterSource("productId", productId), Boolean.class));
    }

    // ---------------------------------------------------------------- tồn tối thiểu

    /** Đặt tồn tối thiểu (BR-KO-07); tạo dòng tồn nếu chưa có. */
    public void setMinQuantity(long branchId, long productId, int minQuantity, Instant now) {
        jdbc.update("""
                INSERT INTO inventory_items (branch_id, product_id, min_quantity) VALUES (:branchId, :productId, :min)
                ON CONFLICT (branch_id, product_id) DO UPDATE
                SET min_quantity = EXCLUDED.min_quantity, updated_at = :now
                """, new MapSqlParameterSource("branchId", branchId).addValue("productId", productId)
                .addValue("min", minQuantity).addValue("now", Timestamp.from(now)));
    }

    // ---------------------------------------------------------------- StockReportApi (BR-KO-07, docs/adr/0087)

    /**
     * Sản phẩm đang kinh doanh có tồn tối thiểu &gt; 0 mà tồn khả dụng (lô chưa hết hạn, BR-KO-01) thấp hơn; không có lô nào
     * thì khả dụng 0. {@code branchId} null = toàn chuỗi.
     */
    public List<StockReportApi.LowStockRow> lowStock(Long branchId, LocalDate today) {
        MapSqlParameterSource params = new MapSqlParameterSource("today", today);
        String branch = "";
        if (branchId != null) {
            branch = " AND i.branch_id = :branchId";
            params.addValue("branchId", branchId);
        }
        return jdbc.query("""
                SELECT i.branch_id, i.product_id, COALESCE(t.available, 0) AS available, i.min_quantity
                FROM inventory_items i
                JOIN products p ON p.id = i.product_id AND p.is_active
                LEFT JOIN LATERAL (
                    SELECT sum(l.quantity) AS available FROM stock_lots l
                    WHERE l.inventory_item_id = i.id AND (l.expiry_date IS NULL OR l.expiry_date >= :today)) t ON true
                WHERE i.min_quantity > 0 AND COALESCE(t.available, 0) < i.min_quantity""" + branch + """
                 ORDER BY i.branch_id, i.product_id
                """, params, (rs, i) -> new StockReportApi.LowStockRow(rs.getLong("branch_id"),
                rs.getLong("product_id"), Math.toIntExact(Math.min(rs.getLong("available"), Integer.MAX_VALUE)),
                rs.getInt("min_quantity")));
    }

    /** Lô còn tồn có hạn dùng không muộn hơn {@code limitDate}, gồm lô đã hết hạn; theo hạn tăng dần. */
    public List<StockReportApi.ExpiringLotRow> expiringLots(Long branchId, LocalDate limitDate) {
        MapSqlParameterSource params = new MapSqlParameterSource("limitDate", limitDate);
        String branch = "";
        if (branchId != null) {
            branch = " AND i.branch_id = :branchId";
            params.addValue("branchId", branchId);
        }
        return jdbc.query("""
                SELECT i.branch_id, i.product_id, l.id, l.lot_number, l.expiry_date, l.quantity
                FROM stock_lots l JOIN inventory_items i ON i.id = l.inventory_item_id
                WHERE l.quantity > 0 AND l.expiry_date IS NOT NULL AND l.expiry_date <= :limitDate""" + branch + """
                 ORDER BY i.branch_id, l.expiry_date, l.id
                """, params, (rs, i) -> new StockReportApi.ExpiringLotRow(rs.getLong("branch_id"),
                rs.getLong("product_id"), rs.getLong("id"), rs.getString("lot_number"),
                rs.getDate("expiry_date").toLocalDate(), rs.getInt("quantity")));
    }

    static InventoryItemResponse mapItem(ResultSet rs, LocalDate warnDate) throws SQLException {
        int total = rs.getInt("total");
        int available = rs.getInt("available");
        int min = rs.getInt("min_quantity");
        int expired = rs.getInt("expired");
        java.sql.Date nearestDate = rs.getDate("nearest");
        LocalDate nearest = nearestDate == null ? null : nearestDate.toLocalDate();
        return new InventoryItemResponse(rs.getLong("product_id"), rs.getString("name"), rs.getString("sku"),
                rs.getString("unit"), ProductType.valueOf(rs.getString("product_type")),
                rs.getBoolean("tracks_expiry"), total, available, min, available < min, nearest, expired,
                itemExpiringSoon(expired, nearest, warnDate));
    }

    static StockLotResponse mapLot(ResultSet rs, LocalDate warnDate) throws SQLException {
        java.sql.Date expiryDate = rs.getDate("expiry_date");
        LocalDate expiry = expiryDate == null ? null : expiryDate.toLocalDate();
        return new StockLotResponse(rs.getLong("id"), rs.getString("lot_number"), expiry, rs.getInt("quantity"),
                rs.getBoolean("is_default"), rs.getBoolean("expired"), lotExpiringSoon(expiry, warnDate));
    }

    /**
     * Cùng vị từ với bộ lọc {@code expiringWithinDays}: có lô còn tồn mà hạn &le; {@code warnDate}, gồm lô đã hết hạn.
     * {@code expiredQty} = số còn ở lô hết hạn (SUM &gt; 0 &hArr; có lô hết hạn còn tồn, vì {@code quantity >= 0});
     * {@code nearest} = hạn nhỏ nhất của lô còn tồn chưa hết hạn (null nếu không có).
     */
    static boolean itemExpiringSoon(long expiredQty, LocalDate nearest, LocalDate warnDate) {
        return expiredQty > 0 || lotExpiringSoon(nearest, warnDate);
    }

    /** Lô có hạn không muộn hơn {@code warnDate} (gồm đã hết hạn); lô không hạn (mặc định) thì không. */
    static boolean lotExpiringSoon(LocalDate expiry, LocalDate warnDate) {
        return expiry != null && !expiry.isAfter(warnDate);
    }

    /** Tổng số mặt hàng còn tồn > 0 và tổng số lượng mọi lô (kể cả lô hết hạn) tại chi nhánh (BR-CN-07, BR-CN-08). */
    public com.petcare.module.inventory.api.StockQueryApi.StockTotals sumQuantityByBranch(long branchId) {
        return jdbc.queryForObject("""
                SELECT COUNT(DISTINCT i.product_id) AS product_count, COALESCE(SUM(l.quantity), 0) AS total_quantity
                FROM stock_lots l
                JOIN inventory_items i ON i.id = l.inventory_item_id
                WHERE i.branch_id = :branchId AND l.quantity > 0
                """, new MapSqlParameterSource("branchId", branchId),
                (rs, rowNum) -> new com.petcare.module.inventory.api.StockQueryApi.StockTotals(
                        rs.getLong("product_count"), rs.getLong("total_quantity")));
    }

    /** Số phiếu chuyển kho {@code IN_TRANSIT} liên quan tới chi nhánh (nguồn hoặc đích). */
    public long countInTransitTransfersByBranch(long branchId) {
        Long count = jdbc.queryForObject("""
                SELECT count(*) FROM stock_transfers
                WHERE status = 'IN_TRANSIT' AND (source_branch_id = :branchId OR dest_branch_id = :branchId)
                """, new MapSqlParameterSource("branchId", branchId), Long.class);
        return count == null ? 0 : count;
    }

    /** Số phiên kiểm kê {@code OPEN} của chi nhánh. */
    public long countOpenStockCountsByBranch(long branchId) {
        Long count = jdbc.queryForObject("""
                SELECT count(*) FROM stock_counts WHERE branch_id = :branchId AND status = 'OPEN'
                """, new MapSqlParameterSource("branchId", branchId), Long.class);
        return count == null ? 0 : count;
    }
}
