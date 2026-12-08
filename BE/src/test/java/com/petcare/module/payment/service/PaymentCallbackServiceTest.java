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

import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.api.PaymentTransactionApi;
import com.petcare.module.payment.dto.PaymentTransactionStatus;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.payment.service.PaymentCallbackService.Outcome;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;
import com.petcare.module.shop.api.OnlineOrderStatus;

/**
 * IPN (payment-v1 #3, docs/adr/0159): đọc giao dịch không khóa → khóa đơn → đọc lại dưới khóa → ghi; mọi kết quả
 * (00 / 01 / 02 / 04 / chưa có kết quả) và gọi lại lần hai không đổi gì.
 */
class PaymentCallbackServiceTest {

    private static final String CODE = "TT261100001";
    private static final long ONLINE_ID = 600L;
    private static final Instant NOW = Instant.parse("2026-11-28T03:05:00.123456789Z");
    private static final Instant NOW_MICROS = NOW.truncatedTo(ChronoUnit.MICROS);

    private final PaymentTransactionDao transactions = mock(PaymentTransactionDao.class);
    private final PaymentTransactionApi payments = mock(PaymentTransactionApi.class);
    private final OnlineOrderApi onlineOrders = mock(OnlineOrderApi.class);
    private PaymentCallbackService service;

    @BeforeEach
    void setUp() {
        service = new PaymentCallbackService(transactions, onlineOrders,
                new PaymentOutcomeApplier(transactions, payments, onlineOrders, Clock.fixed(NOW, ZoneOffset.UTC)));
    }

    private static TransactionRow row(PaymentTransactionStatus status) {
        return new TransactionRow(41L, CODE, ONLINE_ID, 180_000, status, null, NOW.plusSeconds(900), null, null, NOW);
    }

    private void given(PaymentTransactionStatus txnStatus, OnlineOrderStatus orderStatus) {
        when(transactions.findByCode(CODE)).thenReturn(Optional.of(row(txnStatus)));
        when(onlineOrders.lockForPayment(ONLINE_ID)).thenReturn(new PaymentTarget(ONLINE_ID, "DO-2611-00001", 500L, 9L,
                3L, orderStatus, 180_000, NOW.plusSeconds(3600)));
        when(transactions.markFailed(any(), any(), any(), any())).thenReturn(1);
    }

    private static GatewayTransaction reported(long amount, GatewayStatus status) {
        return new GatewayTransaction(CODE, "14123456", amount, status);
    }

    @Test
    void successOnAWaitingOrderLocksTheOrderBeforeReReadingAndMarksItPaid() {
        given(PaymentTransactionStatus.PENDING, OnlineOrderStatus.PENDING_PAYMENT);

        Outcome outcome = service.handle(reported(180_000, GatewayStatus.SUCCEEDED));

        assertThat(outcome).isEqualTo(Outcome.CONFIRMED);
        InOrder inOrder = inOrder(transactions, onlineOrders);
        inOrder.verify(transactions).findByCode(CODE);              // không khóa: chỉ để biết đơn nào
        inOrder.verify(onlineOrders).lockForPayment(ONLINE_ID);    // online_orders trước mọi khóa khác
        inOrder.verify(transactions).findByCode(CODE);              // đọc lại dưới khóa đơn
        inOrder.verify(onlineOrders).markPaid(ONLINE_ID, CODE, "14123456");
        verify(payments, never()).markSucceeded(any(), any(), any()); // markPaid tự ghi giao dịch sau khi khóa Order
    }

    @Test
    void unknownTransactionCodeIsOrderNotFoundAndLocksNothing() {
        when(transactions.findByCode(CODE)).thenReturn(Optional.empty());

        assertThat(service.handle(reported(180_000, GatewayStatus.SUCCEEDED))).isEqualTo(Outcome.ORDER_NOT_FOUND);
        verifyNoInteractions(onlineOrders, payments);
    }

    @Test
    void aSecondCallAfterTheTransactionWasRecordedChangesNothing() {
        given(PaymentTransactionStatus.SUCCEEDED, OnlineOrderStatus.PAID);

        assertThat(service.handle(reported(180_000, GatewayStatus.SUCCEEDED))).isEqualTo(Outcome.ALREADY_CONFIRMED);
        verify(onlineOrders, never()).markPaid(anyLong(), any(), any());
        verify(onlineOrders, never()).markPaymentCancelled(anyLong());
        verify(transactions, never()).markFailed(any(), any(), any(), any());
        verifyNoInteractions(payments);
    }

    @Test
    void successOnATransactionAlreadyClosedByST11OrST10ChangesNothing() {
        // 08 §C: giao dịch FINAL giữ nguyên, chỉ log (docs/adr/0161 D5); ST14 sẽ báo lệch
        for (PaymentTransactionStatus closed : new PaymentTransactionStatus[] {
                PaymentTransactionStatus.EXPIRED, PaymentTransactionStatus.CANCELLED, PaymentTransactionStatus.FAILED}) {
            given(closed, OnlineOrderStatus.PENDING_PAYMENT);

            assertThat(service.handle(reported(180_000, GatewayStatus.SUCCEEDED)))
                    .isEqualTo(Outcome.ALREADY_CONFIRMED);
        }
        verify(onlineOrders, never()).markPaid(anyLong(), any(), any());
        verify(transactions, never()).markFailed(any(), any(), any(), any());
        verifyNoInteractions(payments);
    }

    @Test
    void amountMismatchFailsTheTransactionAndNeverMarksTheOrderPaid() {
        given(PaymentTransactionStatus.PENDING, OnlineOrderStatus.PENDING_PAYMENT);

        assertThat(service.handle(reported(170_000, GatewayStatus.SUCCEEDED))).isEqualTo(Outcome.INVALID_AMOUNT);
        verify(transactions).markFailed(CODE, "14123456", "AMOUNT_MISMATCH", NOW_MICROS);
        verify(onlineOrders, never()).markPaid(anyLong(), any(), any());
        verifyNoInteractions(payments);
    }

    @Test
    void gatewayFailureFailsTheTransactionAndOnlyRemindsTheCustomer() {
        given(PaymentTransactionStatus.PENDING, OnlineOrderStatus.PENDING_PAYMENT);

        assertThat(service.handle(reported(180_000, GatewayStatus.FAILED))).isEqualTo(Outcome.CONFIRMED);
        InOrder inOrder = inOrder(onlineOrders, transactions);
        inOrder.verify(onlineOrders).lockForPayment(ONLINE_ID);
        inOrder.verify(transactions).markFailed(CODE, "14123456", "GATEWAY_FAILED", NOW_MICROS);
        inOrder.verify(onlineOrders).markPaymentCancelled(ONLINE_ID);
        verify(onlineOrders, never()).markPaid(anyLong(), any(), any());
    }

    @Test
    void successAfterTheOrderWasCancelledRecordsTheMoneyButLeavesTheOrderAlone() {
        given(PaymentTransactionStatus.PENDING, OnlineOrderStatus.CANCELLED);

        assertThat(service.handle(reported(180_000, GatewayStatus.SUCCEEDED))).isEqualTo(Outcome.CONFIRMED);
        verify(payments).markSucceeded(CODE, "14123456", NOW_MICROS);
        verify(onlineOrders, never()).markPaid(anyLong(), any(), any());
        verify(onlineOrders, never()).markPaymentCancelled(anyLong());
    }

    @Test
    void aStillPendingReportWritesNothing() {
        given(PaymentTransactionStatus.PENDING, OnlineOrderStatus.PENDING_PAYMENT);

        assertThat(service.handle(reported(180_000, GatewayStatus.PENDING))).isEqualTo(Outcome.NOT_FINAL);
        verify(transactions, never()).markFailed(any(), any(), any(), any());
        verify(onlineOrders, never()).markPaid(anyLong(), any(), any());
        verifyNoInteractions(payments);
    }

    @Test
    void failingToFailTheTransactionThrowsSoTheWholeCallbackRollsBack() {
        given(PaymentTransactionStatus.PENDING, OnlineOrderStatus.PENDING_PAYMENT);
        when(transactions.markFailed(any(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.handle(reported(180_000, GatewayStatus.FAILED)))
                .isInstanceOf(IllegalStateException.class);
        verify(onlineOrders, never()).markPaymentCancelled(anyLong());
    }
}
