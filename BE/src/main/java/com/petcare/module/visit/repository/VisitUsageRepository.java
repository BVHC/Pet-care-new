package com.petcare.module.visit.repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Lượt khám đã hoàn tất và hẹn tái khám chờ nhắc, cho I-6 / I-14 (07 §11). Chỉ đọc; dịch vụ của lượt nằm ở Order nên do sales trả (VisitOrderApi). */
@Repository
public class VisitUsageRepository {

    public record CompletedVisit(Long visitId, Long petId, Instant completedAt) {}

    public record FollowUpCandidate(long visitId, LocalDate followUpDate, Instant checkedInAt) {}

    public record NewerVisit(long visitId, Instant checkedInAt) {}

    private final NamedParameterJdbcTemplate jdbc;

    public VisitUsageRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Visit {@code COMPLETED} của một thú. */
    public List<CompletedVisit> completedOfPet(Long petId) {
        return jdbc.query("""
                SELECT id, pet_id, completed_at FROM visits
                WHERE pet_id = :petId AND status = 'COMPLETED' AND completed_at IS NOT NULL
                """, new MapSqlParameterSource("petId", petId), (rs, n) -> row(rs));
    }

    /** Visit {@code COMPLETED} có {@code completed_at >= from}, toàn chuỗi. */
    public List<CompletedVisit> completedSince(Instant from) {
        return jdbc.query("""
                SELECT id, pet_id, completed_at FROM visits
                WHERE status = 'COMPLETED' AND completed_at >= :from
                """, new MapSqlParameterSource("from", Timestamp.from(from)), (rs, n) -> row(rs));
    }

    /** Bệnh án đã khóa, chưa hủy nhắc và hẹn tái khám trong {@code [fromDate, toDate]} (I-14, docs/adr/0168). */
    public List<FollowUpCandidate> findDueFollowUpCandidates(long petId, LocalDate fromDate, LocalDate toDate) {
        return jdbc.query("""
                SELECT m.visit_id, m.follow_up_date, v.checked_in_at
                FROM medical_records m
                JOIN visits v ON v.id = m.visit_id
                WHERE v.pet_id = :petId
                  AND v.status = 'COMPLETED'
                  AND m.locked_at IS NOT NULL
                  AND m.follow_up_cancelled_at IS NULL
                  AND m.follow_up_date BETWEEN :fromDate AND :toDate
                ORDER BY m.follow_up_date ASC, m.visit_id ASC
                """, new MapSqlParameterSource()
                .addValue("petId", petId)
                .addValue("fromDate", Date.valueOf(fromDate))
                .addValue("toDate", Date.valueOf(toDate)), (rs, n) -> new FollowUpCandidate(
                rs.getLong("visit_id"),
                rs.getDate("follow_up_date").toLocalDate(),
                rs.getObject("checked_in_at", OffsetDateTime.class).toInstant()));
    }

    /** Các Visit không hủy từ thời điểm {@code minAt} trở đi để kiểm tra đã đi tái khám chưa (I-14). */
    public List<NewerVisit> findNonCancelledVisitsAfter(long petId, Instant minAt) {
        return jdbc.query("""
                SELECT id, checked_in_at FROM visits
                WHERE pet_id = :petId
                  AND status <> 'CANCELLED'
                  AND checked_in_at >= :minAt
                """, new MapSqlParameterSource()
                .addValue("petId", petId)
                .addValue("minAt", Timestamp.from(minAt)), (rs, n) -> new NewerVisit(
                rs.getLong("id"),
                rs.getObject("checked_in_at", OffsetDateTime.class).toInstant()));
    }

    private static CompletedVisit row(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new CompletedVisit(rs.getLong("id"), rs.getLong("pet_id"),
                rs.getObject("completed_at", OffsetDateTime.class).toInstant());
    }
}
