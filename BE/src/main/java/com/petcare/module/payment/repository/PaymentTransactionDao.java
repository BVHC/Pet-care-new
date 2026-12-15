package com.petcare.module.payment.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import com.petcare.module.payment.dto.PaymentTransactionResponse;
import com.petcare.module.payment.dto.PaymentTransactionStatus;

/**
 * {@code payment_transactions} (V45): task 125 chỉ cần hủy giao dịch {@code PENDING} và hỏi có giao dịch
 * {@code SUCCEEDED} không; thực thể đầy đủ thuộc task thanh toán (127). Không tự mở transaction.
 */
@Repository
public class PaymentTransactionDao {

    private final NamedParameterJdbcTemplate jdbc;

    public PaymentTransactionDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Giao dịch#5: {@code PENDING} → {@code CANCELLED} (điều kiện trạng thái nằm trong UPDATE nên lặp lại không đổi gì). */
    public int cancelPending(long onlineOrderId, Instant now) {
        return jdbc.update("""
                UPDATE payment_transactions SET status = 'CANCELLED', updated_at = :now
                WHERE online_order_id = :order AND status = 'PENDING'
                """, new MapSqlParameterSource("order", onlineOrderId).addValue("now", Timestamp.from(now)));
    }

    /** Một dòng {@code payment_transactions} như UC63 cần (docs/adr/0159). */
    public record TransactionRow(long id, String code, long onlineOrderId, String gateway, long amount,
            PaymentTransactionStatus status, String gatewayTxnId, Instant expiresAt, Instant paidAt,
            String failureReason, Instant createdAt) {

        public TransactionRow(long id, String code, long onlineOrderId, long amount, PaymentTransactionStatus status,
                String gatewayTxnId, Instant expiresAt, Instant paidAt, String failureReason, Instant createdAt) {
            this(id, code, onlineOrderId, "VNPAY", amount, status, gatewayTxnId, expiresAt, paidAt, failureReason,
                    createdAt);
        }

        public PaymentTransactionResponse toResponse() {
            return new PaymentTransactionResponse(id, onlineOrderId, status, amount, expiresAt, paidAt, failureReason);
        }
    }

    private static final String SELECT_ROW = """
            SELECT id, code, online_order_id, gateway, amount, status, gateway_txn_id, expires_at, paid_at,
                   failure_reason, created_at
            FROM payment_transactions
            """;

    private static final RowMapper<TransactionRow> ROW = (rs, n) -> new TransactionRow(rs.getLong("id"),
            rs.getString("code"), rs.getLong("online_order_id"), rs.getString("gateway"), rs.getLong("amount"),
            PaymentTransactionStatus.valueOf(rs.getString("status")), rs.getString("gateway_txn_id"),
            instant(rs.getTimestamp("expires_at")), instant(rs.getTimestamp("paid_at")), rs.getString("failure_reason"),
            instant(rs.getTimestamp("created_at")));

    private static Instant instant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    /** BR-TG-06: đơn đã có giao dịch {@code PENDING}. Gọi dưới khóa {@code online_orders}. */
    public boolean existsPending(long onlineOrderId) {
        Boolean found = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM payment_transactions WHERE online_order_id = :order AND status = 'PENDING')
                """, new MapSqlParameterSource("order", onlineOrderId), Boolean.class);
        return Boolean.TRUE.equals(found);
    }

    /**
     * Giao dịch#1: dòng {@code PENDING} mới. {@code created_at} / {@code updated_at} từ {@code Clock} của bên gọi
     * (ADR-0015), vì {@code vnp_CreateDate} phải bằng đúng {@code created_at}. Index {@code uq_payment_transactions_order_pending}
     * chặn dòng {@code PENDING} thứ hai ({@code DataIntegrityViolationException} → 409).
     */
    public long insertPending(String code, long onlineOrderId, String gateway, long amount, Instant expiresAt,
            Instant now) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update("""
                INSERT INTO payment_transactions (code, online_order_id, gateway, amount, status, expires_at, created_at,
                                                  updated_at)
                VALUES (:code, :order, :gateway, :amount, 'PENDING', :expires, :now, :now)
                """, new MapSqlParameterSource("code", code).addValue("order", onlineOrderId)
                .addValue("gateway", gateway).addValue("amount", amount)
                .addValue("expires", Timestamp.from(expiresAt)).addValue("now", Timestamp.from(now)),
                keys, new String[] {"id"});
        Number id = keys.getKey();
        if (id == null) {
            throw new IllegalStateException("INSERT payment_transactions không trả id");
        }
        return id.longValue();
    }

    public void setRedirectUrl(long id, String redirectUrl) {
        int rows = jdbc.update("UPDATE payment_transactions SET redirect_url = :url WHERE id = :id",
                new MapSqlParameterSource("url", redirectUrl).addValue("id", id));
        requireOne(rows, "redirect_url", id);
    }

    public void setRedirectUrlAndExpiry(long id, String redirectUrl, Instant expiresAt) {
        int rows = jdbc.update(
                "UPDATE payment_transactions SET redirect_url = :url, expires_at = :expires WHERE id = :id",
                new MapSqlParameterSource("url", redirectUrl)
                        .addValue("expires", Timestamp.from(expiresAt)).addValue("id", id));
        requireOne(rows, "redirect_url and expires_at", id);
    }

    /** Callback: tìm theo mã tham chiếu, không khóa (chỉ để biết đơn nào cần khóa trước). */
    public Optional<TransactionRow> findByCode(String code) {
        return jdbc.query(SELECT_ROW + " WHERE code = :code", new MapSqlParameterSource("code", code), ROW)
                .stream().findFirst();
    }

    /** Giao dịch {@code PENDING} hiện tại của một đơn (nếu có); chỉ gọi dưới khóa {@code online_orders}. */
    public Optional<TransactionRow> findPendingByOnlineOrderId(long onlineOrderId) {
        return jdbc.query(SELECT_ROW + " WHERE online_order_id = :order AND status = 'PENDING'",
                new MapSqlParameterSource("order", onlineOrderId), ROW).stream().findFirst();
    }

    /** #2: giao dịch thuộc một đơn của khách {@code customerId}; của khách khác thì rỗng (404, ADR-0006). */
    public Optional<TransactionRow> findForCustomer(long id, long customerId) {
        return jdbc.query(SELECT_ROW + """
                 WHERE id = :id
                   AND EXISTS (SELECT 1 FROM online_orders o WHERE o.id = online_order_id AND o.customer_id = :customer)
                """, new MapSqlParameterSource("id", id).addValue("customer", customerId), ROW).stream().findFirst();
    }

    /** Giao dịch#2: chỉ đổi dòng còn {@code PENDING}; trả số dòng đã đổi (bên gọi đòi đúng 1). */
    public int markSucceeded(String code, String gatewayTxnId, Instant paidAt) {
        return jdbc.update("""
                UPDATE payment_transactions
                SET status = 'SUCCEEDED', paid_at = :paid, gateway_txn_id = :gatewayTxn, updated_at = :paid
                WHERE code = :code AND status = 'PENDING'
                """, new MapSqlParameterSource("code", code).addValue("gatewayTxn", gatewayTxnId)
                .addValue("paid", Timestamp.from(paidAt)));
    }

    /** Giao dịch#3: {@code PENDING} → {@code FAILED} kèm lý do; trả số dòng đã đổi (bên gọi đòi đúng 1). */
    public int markFailed(String code, String gatewayTxnId, String reason, Instant now) {
        return jdbc.update("""
                UPDATE payment_transactions
                SET status = 'FAILED', gateway_txn_id = :gatewayTxn, failure_reason = :reason, updated_at = :now
                WHERE code = :code AND status = 'PENDING'
                """, new MapSqlParameterSource("code", code).addValue("gatewayTxn", gatewayTxnId)
                .addValue("reason", reason).addValue("now", Timestamp.from(now)));
    }

    /** Giao dịch#4 (ST11): {@code PENDING} → {@code EXPIRED}; trả số dòng đã đổi (bên gọi đòi đúng 1). */
    public int markExpired(String code, Instant now) {
        return jdbc.update("""
                UPDATE payment_transactions SET status = 'EXPIRED', updated_at = :now
                WHERE code = :code AND status = 'PENDING'
                """, new MapSqlParameterSource("code", code).addValue("now", Timestamp.from(now)));
    }

    /**
     * ST11: tối đa {@code limit} giao dịch {@code PENDING} có {@code expires_at <= cutoff}, keyset theo
     * {@code (expires_at, id)} (index {@code ix_payment_transactions_pending_expires}, V45). Không khóa.
     */
    public java.util.List<TransactionRow> findExpiredPending(Instant cutoff, Instant afterExpiresAt, long afterId,
            int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource("cutoff", Timestamp.from(cutoff))
                .addValue("limit", limit);
        StringBuilder sql = new StringBuilder(SELECT_ROW)
                .append(" WHERE status = 'PENDING' AND expires_at <= :cutoff");
        if (afterExpiresAt != null) {
            sql.append(" AND (expires_at, id) > (:afterExpires, :afterId)");
            params.addValue("afterExpires", Timestamp.from(afterExpiresAt)).addValue("afterId", afterId);
        }
        sql.append(" ORDER BY expires_at, id LIMIT :limit");
        return jdbc.query(sql.toString(), params, ROW);
    }

    private static void requireOne(int rows, String what, long id) {
        if (rows != 1) {
            throw new IllegalStateException("Cập nhật " + what + " của giao dịch #" + id + " trúng " + rows + " dòng");
        }
    }

    public boolean existsSucceeded(long onlineOrderId) {
        Boolean found = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM payment_transactions WHERE online_order_id = :order AND status = 'SUCCEEDED')
                """, new MapSqlParameterSource("order", onlineOrderId), Boolean.class);
        return Boolean.TRUE.equals(found);
    }
}
