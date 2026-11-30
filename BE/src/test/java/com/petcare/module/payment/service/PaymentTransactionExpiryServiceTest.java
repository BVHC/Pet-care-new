package com.petcare.module.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.petcare.module.payment.dto.PaymentTransactionStatus;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.payment.service.PaymentTransactionExpiryService.Result;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;
import com.petcare.module.shop.api.OnlineOrderStatus;

/**
 * ST11 (docs/adr/0161 D2): khóa đơn {@code SKIP LOCKED} trước, đọc lại giao dịch dưới khóa, guard {@code PENDING} + quá
 * hạn → {@code EXPIRED}; không đụng đơn, kho, thông báo; đơn đang bị khóa / giao dịch đã rời {@code PENDING} / chưa quá
 * hạn → không ghi gì.
 */
class PaymentTransactionExpiryServiceTest {

    private static final String CODE = "TT261100001";
    private static final long ONLINE_ID = 600L;
    private static final Instant NOW = Instant.parse("2026-11-29T16:00:00.123456789Z");
    private static final Instant CUTOFF = NOW.minusSeconds(600);
    private static final Instant EXPIRES = CUTOFF.minusSeconds(60);

    private final PaymentTransactionDao transactions = mock(PaymentTransactionDao.class);
    private final OnlineOrderApi onlineOrders = mock(OnlineOrderApi.class);
    private PaymentTransactionExpiryService service;

    @BeforeEach
    void setUp() {
        service = new PaymentTransactionExpiryService(transactions, onlineOrders, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static TransactionRow row(PaymentTransactionStatus status, Instant expiresAt) {
        return new TransactionRow(41L, CODE, ONLINE_ID, 175_000, status, null, expiresAt, null, null,
                expiresAt.minusSeconds(900));
    }

    private void lockedOrder() {
        when(onlineOrders.tryLockForPayment(ONLINE_ID)).thenReturn(Optional.of(new PaymentTarget(ONLINE_ID,
                "DO-2611-00001", 500L, 9L, 3L, OnlineOrderStatus.PENDING_PAYMENT, 175_000, NOW.plusSeconds(3600))));
    }

    @Test
    void anOverduePendingTransactionExpiresAfterLockingTheOrderAndReReading() {
        lockedOrder();
        when(transactions.findByCode(CODE)).thenReturn(Optional.of(row(PaymentTransactionStatus.PENDING, EXPIRES)));
        when(transactions.markExpired(CODE, NOW.truncatedTo(ChronoUnit.MICROS))).thenReturn(1);

        assertThat(service.expire(row(PaymentTransactionStatus.PENDING, EXPIRES), CUTOFF)).isEqualTo(Result.EXPIRED);

        InOrder order = inOrder(onlineOrders, transactions);
        order.verify(onlineOrders).tryLockForPayment(ONLINE_ID);
        order.verify(transactions).findByCode(CODE);
        order.verify(transactions).markExpired(CODE, NOW.truncatedTo(ChronoUnit.MICROS));
        verify(onlineOrders, never()).markPaid(anyLong(), any(), any());
        verify(onlineOrders, never()).markPaymentCancelled(anyLong());
    }

    @Test
    void aLockedOrderIsSkippedWithoutReadingOrWriting() {
        when(onlineOrders.tryLockForPayment(ONLINE_ID)).thenReturn(Optional.empty());

        assertThat(service.expire(row(PaymentTransactionStatus.PENDING, EXPIRES), CUTOFF)).isEqualTo(Result.SKIPPED);
        verifyNoInteractions(transactions);
    }

    @Test
    void aTransactionTheIpnAlreadyRecordedIsSkipped() {
        lockedOrder();
        when(transactions.findByCode(CODE)).thenReturn(Optional.of(row(PaymentTransactionStatus.SUCCEEDED, EXPIRES)));

        assertThat(service.expire(row(PaymentTransactionStatus.PENDING, EXPIRES), CUTOFF)).isEqualTo(Result.SKIPPED);
        verify(transactions, never()).markExpired(any(), any());
    }

    @Test
    void aTransactionNotYetPastTheGraceCutoffIsSkipped() {
        lockedOrder();
        Instant notYet = CUTOFF.plusSeconds(1);
        when(transactions.findByCode(CODE)).thenReturn(Optional.of(row(PaymentTransactionStatus.PENDING, notYet)));

        assertThat(service.expire(row(PaymentTransactionStatus.PENDING, notYet), CUTOFF)).isEqualTo(Result.SKIPPED);
        verify(transactions, never()).markExpired(any(), any());
    }

    @Test
    void expiringZeroRowsThrowsSoTheTransactionRollsBack() {
        lockedOrder();
        when(transactions.findByCode(CODE)).thenReturn(Optional.of(row(PaymentTransactionStatus.PENDING, EXPIRES)));
        when(transactions.markExpired(any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.expire(row(PaymentTransactionStatus.PENDING, EXPIRES), CUTOFF))
                .isInstanceOf(IllegalStateException.class);
    }
}
