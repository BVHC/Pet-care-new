package com.petcare.module.payment.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.payment.service.PaymentTransactionExpiryService;
import com.petcare.module.payment.service.PaymentTransactionExpiryService.Result;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.config.TraceContext;
import com.petcare.platform.metrics.JobMetrics;

import lombok.extern.slf4j.Slf4j;

/**
 * ST11 — giao dịch thanh toán {@code PENDING} quá {@code expires_at + grace} → {@code EXPIRED} (docs/adr/0161). Không
 * {@code @Transactional}: đọc keyset → mỗi giao dịch một transaction ở {@link PaymentTransactionExpiryService}. Một giao
 * dịch lỗi được log {@code PAYMENT_TXN_EXPIRY_FAILED} rồi bỏ qua; hết {@code timeBudget} thì dừng, lượt sau làm tiếp.
 */
@Slf4j
@Component
@EnableConfigurationProperties(PaymentTransactionExpiryProperties.class)
public class PaymentTransactionExpiryJob {

    static final String JOB = "payment_txn_expiry";

    private final PaymentTransactionExpiryService expiry;
    private final PaymentTransactionExpiryProperties properties;
    private final Clock clock;
    private final LongSupplier ticker;
    private JobMetrics jobMetrics = JobMetrics.NOOP;

    @Autowired
    public PaymentTransactionExpiryJob(PaymentTransactionExpiryService expiry,
            PaymentTransactionExpiryProperties properties, Clock clock) {
        this(expiry, properties, clock, System::nanoTime);
    }

    PaymentTransactionExpiryJob(PaymentTransactionExpiryService expiry, PaymentTransactionExpiryProperties properties,
            Clock clock, LongSupplier ticker) {
        this.expiry = expiry;
        this.properties = properties;
        this.clock = clock;
        this.ticker = ticker;
    }

    /** Kết quả từng lượt chạy cho Prometheus (docs/adr/0155); job dựng tay trong test giữ {@link JobMetrics#NOOP}. */
    @Autowired
    void setJobMetrics(JobMetrics jobMetrics) {
        this.jobMetrics = jobMetrics;
    }

    @Scheduled(cron = "${app.jobs.payment-txn-expiry.cron}", zone = TimeConfig.BUSINESS_ZONE_ID)
    public void run() {
        MDC.put(TraceContext.MDC_KEY, "job-" + UUID.randomUUID());
        long started = ticker.getAsLong();
        int expired = 0;
        int skipped = 0;
        int failed = 0;
        boolean stoppedByBudget = false;
        Instant now = null;
        try {
            now = Instant.now(clock);
            Instant cutoff = now.minus(properties.grace());
            Instant afterExpires = null;
            long afterId = 0;
            List<TransactionRow> rows;
            batches:
            do {
                rows = expiry.findDue(cutoff, afterExpires, afterId, properties.batchSize());
                for (TransactionRow row : rows) {
                    if (ticker.getAsLong() - started >= properties.timeBudget().toNanos()) {
                        stoppedByBudget = true;
                        break batches;
                    }
                    try {
                        if (expiry.expire(row, cutoff) == Result.EXPIRED) {
                            expired++;
                        } else {
                            skipped++;
                        }
                    } catch (RuntimeException e) {
                        failed++;
                        log.error("PAYMENT_TXN_EXPIRY_FAILED code={} exception={}", row.code(),
                                e.getClass().getSimpleName(), e);
                    }
                    afterExpires = row.expiresAt();
                    afterId = row.id();
                }
            } while (rows.size() == properties.batchSize());
            log.info("PAYMENT_TXN_EXPIRY expired={} skipped={} failed={} stoppedByBudget={} now={} durationMs={}",
                    expired, skipped, failed, stoppedByBudget, now, elapsedMs(started));
            jobMetrics.record(JOB, JobMetrics.Outcome.finished(stoppedByBudget),
                    Map.of("expired", expired, "skipped", skipped, "failed", failed));
        } catch (RuntimeException e) {
            log.error("PAYMENT_TXN_EXPIRY_FAILED expiredSoFar={} now={} durationMs={}", expired, now,
                    elapsedMs(started), e);
            jobMetrics.record(JOB, JobMetrics.Outcome.FAILED,
                    Map.of("expired", expired, "skipped", skipped, "failed", failed));
        } finally {
            MDC.remove(TraceContext.MDC_KEY);
        }
    }

    private long elapsedMs(long started) {
        return Duration.ofNanos(ticker.getAsLong() - started).toMillis();
    }
}
