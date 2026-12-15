package com.petcare.module.customer.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Đếm dữ liệu của hồ sơ nguồn trên các module phục vụ {@code merge-preview} và log {@code customer_merges}. */
@Repository
public class CustomerMergeQueryRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public CustomerMergeQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int countOpenVisits(long customerId) {
        return count("SELECT count(*) FROM visits WHERE customer_id = :id AND status IN ('WAITING', 'IN_PROGRESS')",
                customerId);
    }

    public int countActiveBoardings(long customerId) {
        return count(
                "SELECT count(*) FROM boarding_bookings WHERE customer_id = :id AND status IN ('CHECKED_IN', 'OVERDUE')",
                customerId);
    }

    public int countOpenOrders(long customerId) {
        return count("SELECT count(*) FROM orders WHERE customer_id = :id AND status IN ('OPEN', 'PENDING')",
                customerId);
    }

    public int countAppointments(long customerId) {
        return count("SELECT count(*) FROM appointments WHERE customer_id = :id", customerId);
    }

    public int countBoardings(long customerId) {
        return count("SELECT count(*) FROM boarding_bookings WHERE customer_id = :id", customerId);
    }

    public int countOrders(long customerId) {
        return count("SELECT count(*) FROM orders WHERE customer_id = :id", customerId);
    }

    public int countOnlineOrders(long customerId) {
        return count("SELECT count(*) FROM online_orders WHERE customer_id = :id", customerId);
    }

    public int countFeedbacks(long customerId) {
        return count("SELECT count(*) FROM feedbacks WHERE customer_id = :id", customerId);
    }

    public int countCareTasks(long customerId) {
        return count("SELECT count(*) FROM care_tasks WHERE customer_id = :id", customerId);
    }

    private int count(String sql, long customerId) {
        Long value = jdbc.queryForObject(sql, new MapSqlParameterSource("id", customerId), Long.class);
        return value == null ? 0 : Math.toIntExact(Math.min(value, Integer.MAX_VALUE));
    }
}

