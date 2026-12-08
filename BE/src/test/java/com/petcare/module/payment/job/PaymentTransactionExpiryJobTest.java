package com.petcare.module.payment.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import com.petcare.module.payment.dto.PaymentTransactionStatus;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.payment.service.PaymentTransactionExpiryService;
import com.petcare.module.payment.service.PaymentTransactionExpiryService.Result;
import com.petcare.platform.metrics.JobMetrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * ST11 job (docs/adr/0161): cutoff = now − grace (P1) cho cả câu quét và guard; một giao dịch lỗi không chặn cả lô; đọc
 * lô kế theo khóa keyset; hết ngân sách thì dừng.
 */
class PaymentTransactionExpiryJobTest {

    private static final Instant NOW = Instant.parse("2026-11-29T16:00:00Z");
    private static final Duration GRACE = Duration.ofMinutes(10);
    private static final Instant CUTOFF = NOW.minus(GRACE);

    private final PaymentTransactionExpiryService expiry = mock(PaymentTransactionExpiryService.class);
    private final AtomicLong ticks = new AtomicLong();

    private PaymentTransactionExpiryJob job(int batch, Duration budget) {
        return new PaymentTransactionExpiryJob(expiry, new PaymentTransactionExpiryProperties("-", batch, budget, GRACE),
                Clock.fixed(NOW, ZoneOffset.UTC), ticks::get);
    }

    private static TransactionRow row(long id) {
        return new TransactionRow(id, "TT" + id, 600L + id, 175_000, PaymentTransactionStatus.PENDING, null,
                NOW.minusSeconds(3600).plusSeconds(id), null, null, NOW.minusSeconds(4500));
    }

    @Test
    void scansAndGuardsWithNowMinusGrace() {
        TransactionRow one = row(1);
        when(expiry.findDue(eq(CUTOFF), isNull(), eq(0L), eq(50))).thenReturn(List.of(one));
        when(expiry.expire(one, CUTOFF)).thenReturn(Result.EXPIRED);

        job(50, Duration.ofSeconds(60)).run();

        verify(expiry).expire(one, CUTOFF);
    }

    @Test
    void aFailureOnOneTransactionDoesNotStopTheBatch() {
        List<TransactionRow> rows = List.of(row(1), row(2));
        when(expiry.findDue(any(), any(), anyLong(), anyInt())).thenReturn(rows);
        doThrow(new IllegalStateException("db")).when(expiry).expire(rows.get(0), CUTOFF);
        when(expiry.expire(rows.get(1), CUTOFF)).thenReturn(Result.EXPIRED);

        job(50, Duration.ofSeconds(60)).run();

        verify(expiry).expire(rows.get(1), CUTOFF);
    }

    @Test
    void aFailedScanIsSwallowedAndRecordedAsAFailedRun() {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        PaymentTransactionExpiryJob job = job(50, Duration.ofSeconds(60));
        job.setJobMetrics(new JobMetrics(meters));
        doThrow(new IllegalStateException("db down")).when(expiry).findDue(any(), any(), anyLong(), anyInt());

        assertThatCode(job::run).doesNotThrowAnyException();

        verify(expiry, never()).expire(any(), any());
        assertThat(meters.get(JobMetrics.RUNS).tags("job", "payment_txn_expiry", "outcome", "failed").counter()
                .count()).isEqualTo(1.0);
        assertThat(meters.find(JobMetrics.RUNS).tag("outcome", "ok").counter()).isNull();
    }

    @Test
    void aRunCountsExpiredSkippedAndFailedTransactions() {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        List<TransactionRow> rows = List.of(row(1), row(2), row(3));
        when(expiry.findDue(any(), any(), anyLong(), anyInt())).thenReturn(rows);
        when(expiry.expire(rows.get(0), CUTOFF)).thenReturn(Result.EXPIRED);
        when(expiry.expire(rows.get(1), CUTOFF)).thenReturn(Result.SKIPPED);
        doThrow(new IllegalStateException("row")).when(expiry).expire(rows.get(2), CUTOFF);
        PaymentTransactionExpiryJob job = job(50, Duration.ofSeconds(60));
        job.setJobMetrics(new JobMetrics(meters));

        job.run();

        assertThat(meters.get(JobMetrics.RUNS).tags("job", "payment_txn_expiry", "outcome", "ok").counter().count())
                .isEqualTo(1.0);
        for (String result : List.of("expired", "skipped", "failed")) {
            assertThat(meters.get(JobMetrics.ITEMS).tags("job", "payment_txn_expiry", "result", result).counter()
                    .count()).as(result).isEqualTo(1.0);
        }
    }

    @Test
    void readsTheNextBatchAfterTheLastKeyAndStopsOnTheBudget() {
        TransactionRow one = row(1);
        TransactionRow two = row(2);
        TransactionRow three = row(3);
        when(expiry.findDue(any(), isNull(), eq(0L), eq(1))).thenReturn(List.of(one));
        when(expiry.findDue(any(), eq(one.expiresAt()), eq(1L), eq(1))).thenReturn(List.of(two));
        when(expiry.findDue(any(), eq(two.expiresAt()), eq(2L), eq(1))).thenReturn(List.of(three));
        when(expiry.expire(any(), any())).thenAnswer(call -> {
            ticks.addAndGet(Duration.ofSeconds(40).toNanos());
            return Result.EXPIRED;
        });

        job(1, Duration.ofSeconds(60)).run();

        verify(expiry).expire(one, CUTOFF);
        verify(expiry).expire(two, CUTOFF);
        verify(expiry, never()).expire(three, CUTOFF); // hết ngân sách 60 s trước giao dịch thứ ba
    }
}
