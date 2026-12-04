package com.petcare.module.ai.job;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * {@code app.jobs.reco-event-cleanup} (ST25, BR-AI-38, docs/adr/0167). Hạn lưu là [CFG]
 * {@code ai.reco.event_retention_days}.
 */
@Validated
@ConfigurationProperties("app.jobs.reco-event-cleanup")
public record RecoEventCleanupProperties(
        @NotBlank String cron,
        @Positive int batchSize,
        @NotNull @DurationMin(millis = 1) Duration timeBudget) {
}

