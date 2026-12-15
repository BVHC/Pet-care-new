package com.petcare.module.appointment.listener;

import java.sql.Timestamp;
import java.time.Clock;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import com.petcare.module.customer.api.CustomerMergedEvent;

/** Chuyển lịch hẹn và lịch sử hạn chế đặt lịch khi gộp hồ sơ khách (UC27, BR-KH-12). */
@Component
public class AppointmentCustomerMergedListener {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    public AppointmentCustomerMergedListener(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @EventListener
    public void on(CustomerMergedEvent event) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("sourceId", event.sourceId())
                .addValue("targetId", event.targetId())
                .addValue("now", Timestamp.from(clock.instant()));
        jdbc.update("UPDATE appointments SET customer_id = :targetId, updated_at = :now WHERE customer_id = :sourceId",
                params);
        jdbc.update(
                "UPDATE booking_restrictions SET customer_id = :targetId, updated_at = :now WHERE customer_id = :sourceId",
                params);
    }
}

