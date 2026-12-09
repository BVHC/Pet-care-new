package com.petcare.module.ai.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.ai.dto.ItemType;
import com.petcare.module.ai.dto.RecoEventType;
import com.petcare.module.ai.dto.RecoGroup;

/**
 * Truy cập bảng {@code ai_reco_events} (V70, docs/adr/0167, BR-AI-38): chèn khử trùng {@code SHOWN} theo ngày, đọc mục bị
 * ẩn còn hạn, tổng hợp thống kê và xóa theo lô cho ST25.
 */
@Repository
public class AiRecoEventRepository {

    public record RawStatsRow(RecoGroup group, String algorithmVersion, long shown, long clicked, long dismissed,
            long addedToCart) {
    }

    private final JdbcTemplate jdbc;

    public AiRecoEventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void insertEvent(long customerId, long petId, RecoGroup group, ItemType itemType, long itemId,
            RecoEventType eventType, LocalDate eventDate, BigDecimal score, String reasonCodesJson,
            String algorithmVersion, String weightsJson, Instant createdAt) {
        String conflictClause = eventType == RecoEventType.SHOWN
                ? " ON CONFLICT (pet_id, item_type, item_id, event_date) WHERE event_type = 'SHOWN' DO NOTHING"
                : "";
        jdbc.update("""
                INSERT INTO ai_reco_events (customer_id, pet_id, reco_group, item_type, item_id, event_type,
                                            event_date, score, reason_codes, algorithm_version, weights, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, CAST(? AS jsonb), ?)""" + conflictClause,
                customerId, petId, group.name(), itemType.name(), itemId, eventType.name(), Date.valueOf(eventDate),
                score, reasonCodesJson, algorithmVersion, weightsJson, Timestamp.from(createdAt));
    }

    public Set<String> findDismissedKeys(long petId, Instant since) {
        List<String> keys = jdbc.query("""
                SELECT DISTINCT item_type || ':' || item_id AS item_key
                FROM ai_reco_events
                WHERE pet_id = ? AND event_type = 'DISMISSED' AND created_at >= ?""",
                (rs, rowNum) -> rs.getString("item_key"), petId, Timestamp.from(since));
        return new HashSet<>(keys);
    }

    public Map<String, Integer> findEngagedBonusPoints(long petId, Instant since) {
        Map<String, Integer> bonusByKey = new HashMap<>();
        jdbc.query("""
                SELECT item_type || ':' || item_id AS item_key,
                       MAX(CASE WHEN event_type = 'ADDED_TO_CART' THEN 4 ELSE 2 END) AS bonus
                FROM ai_reco_events
                WHERE pet_id = ? AND event_type IN ('CLICKED', 'ADDED_TO_CART') AND created_at >= ?
                GROUP BY item_type, item_id""",
                rs -> {
                    bonusByKey.put(rs.getString("item_key"), rs.getInt("bonus"));
                },
                petId, Timestamp.from(since));
        return bonusByKey;
    }

    public List<RawStatsRow> aggregateStats(Instant from, Instant to) {
        return jdbc.query("""
                SELECT reco_group, algorithm_version,
                       COUNT(*) FILTER (WHERE event_type = 'SHOWN') AS shown_cnt,
                       COUNT(*) FILTER (WHERE event_type = 'CLICKED') AS clicked_cnt,
                       COUNT(*) FILTER (WHERE event_type = 'DISMISSED') AS dismissed_cnt,
                       COUNT(*) FILTER (WHERE event_type = 'ADDED_TO_CART') AS cart_cnt
                FROM ai_reco_events
                WHERE created_at >= ? AND created_at <= ?
                GROUP BY reco_group, algorithm_version
                ORDER BY algorithm_version DESC, reco_group ASC""",
                (rs, rowNum) -> new RawStatsRow(
                        RecoGroup.valueOf(rs.getString("reco_group")),
                        rs.getString("algorithm_version"),
                        rs.getLong("shown_cnt"),
                        rs.getLong("clicked_cnt"),
                        rs.getLong("dismissed_cnt"),
                        rs.getLong("cart_cnt")),
                Timestamp.from(from), Timestamp.from(to));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public int deleteExpiredBefore(Instant cutoff, int limit) {
        return jdbc.update("""
                DELETE FROM ai_reco_events WHERE id IN (
                    SELECT id FROM ai_reco_events WHERE created_at < ? ORDER BY created_at, id LIMIT ?)""",
                Timestamp.from(cutoff), limit);
    }
}

