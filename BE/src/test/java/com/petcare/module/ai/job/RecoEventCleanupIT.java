package com.petcare.module.ai.job;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.ai.service.RecoEventCleanupService;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.identity.service.SystemConfigService;
import com.petcare.support.MutableClock;

/**
 * ST25 — xóa {@code ai_reco_events} quá [CFG] {@code ai.reco.event_retention_days} (BR-AI-38, docs/adr/0167).
 * Era <b>năm 1977</b>.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RecoEventCleanupIT.TestBeans.class})
class RecoEventCleanupIT {

    private static final Instant T0 = Instant.parse("1977-06-15T04:10:43Z");
    private static final String TAG = "RecoEventCleanupIT";

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(T0);
        }
    }

    @Autowired
    private RecoEventCleanupService cleanup;
    @Autowired
    private RecoEventCleanupProperties properties;
    @Autowired
    private SystemConfigApi config;
    @Autowired
    private SystemConfigService configService;
    @Autowired
    private MutableClock clock;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        clock.set(T0);
        jdbc.update("DELETE FROM ai_reco_events WHERE algorithm_version = ?", TAG);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("UPDATE system_configs SET value = '365' WHERE key = 'ai.reco.event_retention_days'");
        configService.reload();
        jdbc.update("DELETE FROM ai_reco_events WHERE algorithm_version = ?", TAG);
    }

    @Test
    void deletesOnlyEventsOlderThanRetentionAndKeepsExactBoundary() {
        Instant cutoff = T0.minus(Duration.ofDays(365));
        long old = insert(T0.minus(Duration.ofDays(366)));
        long justOlder = insert(cutoff.minusSeconds(1));
        long exact = insert(cutoff);
        long fresh = insert(T0);

        new RecoEventCleanupJob(cleanup, properties, config, clock).run();

        List<Long> kept = jdbc.queryForList(
                "SELECT id FROM ai_reco_events WHERE algorithm_version = ? ORDER BY id", Long.class, TAG);
        assertThat(kept).containsExactly(exact, fresh).doesNotContain(old, justOlder);
    }

    private long insert(Instant createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO ai_reco_events (customer_id, pet_id, reco_group, item_type, item_id, event_type,
                                            event_date, score, algorithm_version, created_at)
                VALUES (1, 1, 'PRODUCT', 'PRODUCT', 1, 'CLICKED', ?, 80.0, ?, ?) RETURNING id""",
                Long.class, Date.valueOf(LocalDate.of(1977, 6, 1)), TAG, Timestamp.from(createdAt));
    }
}

