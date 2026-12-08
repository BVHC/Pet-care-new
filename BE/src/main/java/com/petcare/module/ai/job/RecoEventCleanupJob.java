package com.petcare.module.ai.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.petcare.module.ai.service.RecoEventCleanupService;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.config.TraceContext;
import com.petcare.platform.metrics.JobMetrics;

import lombok.extern.slf4j.Slf4j;

/**
 * ST25 — xóa sự kiện gợi ý quá [CFG] {@code ai.reco.event_retention_days} ngày theo lô (BR-AI-38, docs/adr/0167;
 * theo mẫu {@link ChatLogCleanupJob}).
 */
@Slf4j
@Component
@EnableConfigurationProperties(RecoEventCleanupProperties.class)
public class RecoEventCleanupJob {

    private final RecoEventCleanupService cleanup;
    private final RecoEventCleanupProperties properties;
    private final SystemConfigApi config;
    private final Clock clock;
    private final LongSupplier ticker;
    private JobMetrics jobMetrics = JobMetrics.NOOP;

    @Autowired
    public RecoEventCleanupJob(RecoEventCleanupService cleanup, RecoEventCleanupProperties properties,
            SystemConfigApi config, Clock clock) {
        this(cleanup, properties, config, clock, System::nanoTime);
    }

    RecoEventCleanupJob(RecoEventCleanupService cleanup, RecoEventCleanupProperties properties,
            SystemConfigApi config, Clock clock, LongSupplier ticker) {
        this.cleanup = cleanup;
        this.properties = properties;
        this.config = config;
        this.clock = clock;
        this.ticker = ticker;
    }

    @Autowired
    void setJobMetrics(JobMetrics jobMetrics) {
        this.jobMetrics = jobMetrics;
    }

    @Scheduled(cron = "${app.jobs.reco-event-cleanup.cron}", zone = TimeConfig.BUSINESS_ZONE_ID)
    public void run() {
        MDC.put(TraceContext.MDC_KEY, "job-" + UUID.randomUUID());
        long started = ticker.getAsLong();
        long deleted = 0;
        Instant cutoff = null;
        boolean budgetHit = false;
        try {
            cutoff = Instant.now(clock).minus(Duration.ofDays(config.getInt(ConfigKey.AI_RECO_EVENT_RETENTION_DAYS)));
            int batch;
            do {
                if (ticker.getAsLong() - started >= properties.timeBudget().toNanos()) {
                    budgetHit = true;
                    break;
                }
                batch = cleanup.deleteExpiredBatch(cutoff, properties.batchSize());
                deleted += batch;
            } while (batch == properties.batchSize());
            log.info("RECO_EVENT_CLEANUP deleted={} cutoff={} budgetHit={} durationMs={}", deleted, cutoff, budgetHit,
                    elapsedMs(started));
            jobMetrics.record("reco_event_cleanup", JobMetrics.Outcome.finished(budgetHit),
                    Map.of("deleted", deleted));
        } catch (RuntimeException e) {
            log.error("RECO_EVENT_CLEANUP_FAILED deletedSoFar={} cutoff={} durationMs={}", deleted, cutoff,
                    elapsedMs(started), e);
            jobMetrics.record("reco_event_cleanup", JobMetrics.Outcome.FAILED, Map.of("deleted", deleted));
        } finally {
            MDC.remove(TraceContext.MDC_KEY);
        }
    }

    private long elapsedMs(long started) {
        return Duration.ofNanos(ticker.getAsLong() - started).toMillis();
    }
}

