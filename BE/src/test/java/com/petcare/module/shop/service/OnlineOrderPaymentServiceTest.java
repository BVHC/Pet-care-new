package com.petcare.module.shop.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.module.inventory.api.StockApi;
import com.petcare.module.inventory.api.StockApi.OrderRef;
import com.petcare.module.payment.api.PaymentTransactionApi;
import com.petcare.module.sales.api.OnlineSalesOrderApi;
import com.petcare.module.sales.api.OnlineSalesOrderApi.OnlineOrderLineInput;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;
import com.petcare.module.shop.api.OnlineOrderStatus;
import com.petcare.module.shop.entity.OnlineOrder;
import com.petcare.module.shop.fsm.OnlineOrderTransitionHandler;
import com.petcare.module.shop.repository.OnlineOrderRepository;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.metrics.BusinessMetrics;

/**
 * {@code OnlineOrderApi} thật (UC63, docs/adr/0159): thứ tự khóa của {@code markPaid} ({@code online_orders} →
 * {@code orders} → {@code payment_transactions} → {@code stock_reservations} / {@code stock_lots}) rồi mới ghi đơn,
 * outbox, audit; idempotent; nhánh lỗi không ghi gì.
 */
class OnlineOrderPaymentServiceTest {

    private static final long ONLINE_ID = 600L;
    private static final long ORDER_ID = 500L;
    private static final long CUSTOMER = 9L;
    private static final long ACCOUNT = 5L;
    private static final long BRANCH = 3L;
    private static final Instant NOW = Instant.parse("2026-11-28T03:00:00.123456789Z");
    private static final Instant NOW_MICROS = NOW.truncatedTo(ChronoUnit.MICROS);

    private final OnlineOrderRepository onlineOrders = mock(OnlineOrderRepository.class);
    private final OnlineSalesOrderApi sales = mock(OnlineSalesOrderApi.class);
    private final PaymentTransactionApi payments = mock(PaymentTransactionApi.class);
    private final StockApi stock = mock(StockApi.class);
    private final CustomerQueryApi customers = mock(CustomerQueryApi.class);
    private final OnlineOrderNotices notices = mock(OnlineOrderNotices.class);
    private final AuditRecorder audit = mock(AuditRecorder.class);
    private final BusinessMetrics metrics = mock(BusinessMetrics.class);
    private OnlineOrderPaymentService service;

    @BeforeEach
    void setUp() {
        when(onlineOrders.lockById(ONLINE_ID)).thenReturn(Optional.of(ONLINE_ID));
        when(sales.findLines(anyCollection())).thenReturn(Map.of(ORDER_ID, List.of(
                new OnlineOrderLineInput(12L, "Hạt cho chó", 2, 75_000), new OnlineOrderLineInput(13L, "Cát", 1, 10_000))));
        when(customers.findContact(CUSTOMER)).thenReturn(Optional.of(
                new CustomerContact(CUSTOMER, "An", "0901", "an@example.com", ACCOUNT, false)));
        when(onlineOrders.saveAndFlush(any(OnlineOrder.class))).thenAnswer(call -> call.getArgument(0));
        service = new OnlineOrderPaymentService(onlineOrders, sales, payments, stock, customers, notices,
                new OnlineOrderTransitionHandler(), audit, metrics, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private OnlineOrder order(OnlineOrderStatus status) {
        OnlineOrder order = OnlineOrder.place("DO-2611-00001", ORDER_ID, CUSTOMER, BRANCH, "An", "0901", "12 Lê Lợi",
                20_000, NOW.plusSeconds(3600));
        ReflectionTestUtils.setField(order, "id", ONLINE_ID);
        ReflectionTestUtils.setField(order, "status", status);
        when(onlineOrders.findById(ONLINE_ID)).thenReturn(Optional.of(order));
        return order;
    }

    // ================================================================ lockForPayment

    @Test
    void lockForPaymentLocksBeforeLoadingAndSumsSnapshotLinesPlusShipping() {
        order(OnlineOrderStatus.PENDING_PAYMENT);

        PaymentTarget target = service.lockForPayment(ONLINE_ID);

        InOrder inOrder = inOrder(onlineOrders);
        inOrder.verify(onlineOrders).lockById(ONLINE_ID);
        inOrder.verify(onlineOrders).findById(ONLINE_ID);
        // 2 × 75 000 + 1 × 10 000 + phí 20 000
        assertThat(target).isEqualTo(new PaymentTarget(ONLINE_ID, "DO-2611-00001", ORDER_ID, CUSTOMER, BRANCH,
                OnlineOrderStatus.PENDING_PAYMENT, 180_000, NOW.plusSeconds(3600)));
    }

    @Test
    void lockForPaymentOfAMissingOrderIs404() {
        when(onlineOrders.lockById(ONLINE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.lockForPayment(ONLINE_ID)).isInstanceOf(ResourceNotFoundException.class);
        verify(onlineOrders, never()).findById(anyLong());
    }

    // ================================================================ markPaid

    @Test
    void markPaidLocksOrderThenTransactionThenStockThenWritesOrderOutboxAndAudit() {
        OnlineOrder order = order(OnlineOrderStatus.PENDING_PAYMENT);

        service.markPaid(ONLINE_ID, "TT261100001", "14123456");

        InOrder inOrder = inOrder(onlineOrders, sales, payments, stock, notices, audit);
        inOrder.verify(onlineOrders).lockById(ONLINE_ID);
        inOrder.verify(sales).markPaid(ORDER_ID, NOW_MICROS);
        inOrder.verify(payments).markSucceeded("TT261100001", "14123456", NOW_MICROS);
        inOrder.verify(stock).consumeReservation(new OrderRef(ONLINE_ID, ORDER_ID), ACCOUNT);
        inOrder.verify(onlineOrders).saveAndFlush(order);
        inOrder.verify(notices).paid(order, 180_000);
        inOrder.verify(audit).record(any(AuditEntry.class));
        assertThat(order.getStatus()).isEqualTo(OnlineOrderStatus.PAID);
        assertThat(order.getPaidAt()).isEqualTo(NOW_MICROS);
        verify(metrics).increment(BusinessMetrics.ORDER_PAID, "branch", "3", "source", "ONLINE");
        verify(metrics).add(BusinessMetrics.ORDER_PAID_AMOUNT, 180_000, "branch", "3", "source", "ONLINE");
    }

    @Test
    void markPaidAuditsAsSystemWithTheTransactionAndAmount() {
        order(OnlineOrderStatus.PENDING_PAYMENT);

        service.markPaid(ONLINE_ID, "TT261100001", "14123456");

        ArgumentCaptor<AuditEntry> captor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(audit).record(captor.capture());
        AuditEntry entry = captor.getValue();
        assertThat(entry.action()).isEqualTo("ONLINE_ORDER_PAID");
        assertThat(entry.entityType()).isEqualTo("online_orders");
        assertThat(entry.entityId()).isEqualTo(ONLINE_ID);
        assertThat(entry.actorOverridden()).isTrue();
        assertThat(entry.actorAccountId()).isNull();
        assertThat(entry.actorEmail()).isNull();
        @SuppressWarnings("unchecked")
        Map<String, Object> after = (Map<String, Object>) entry.after();
        assertThat(after).containsEntry("status", "PAID").containsEntry("transactionCode", "TT261100001")
                .containsEntry("amount", 180_000L);
    }

    @Test
    void markPaidOnAnAlreadyPaidOrderChangesNothing() {
        order(OnlineOrderStatus.PAID);

        service.markPaid(ONLINE_ID, "TT261100001", "14123456");

        verifyNoInteractions(payments, stock, notices, audit, metrics);
        verify(sales, never()).markPaid(anyLong(), any());
        verify(onlineOrders, never()).saveAndFlush(any());
    }

    @Test
    void markPaidOnACancelledOrderIs409AndWritesNothing() {
        order(OnlineOrderStatus.CANCELLED);

        assertThatThrownBy(() -> service.markPaid(ONLINE_ID, "TT261100001", "14123456"))
                .isInstanceOf(InvalidStateTransitionException.class);
        verifyNoInteractions(payments, stock, notices, audit, metrics);
        verify(sales, never()).markPaid(anyLong(), any());
        verify(onlineOrders, never()).saveAndFlush(any());
    }

    @Test
    void markPaidStopsWhenTheTransactionIsNoLongerPending() {
        OnlineOrder order = order(OnlineOrderStatus.PENDING_PAYMENT);
        doThrow(new IllegalStateException("không còn PENDING")).when(payments)
                .markSucceeded(eq("TT261100001"), any(), any());

        assertThatThrownBy(() -> service.markPaid(ONLINE_ID, "TT261100001", "14123456"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(stock, notices, audit, metrics);
        verify(onlineOrders, never()).saveAndFlush(any());
        assertThat(order.getStatus()).isEqualTo(OnlineOrderStatus.PENDING_PAYMENT);
    }

    @Test
    void markPaidNeedsTheCustomerAccountForTheStockMovementActor() {
        order(OnlineOrderStatus.PENDING_PAYMENT);
        when(customers.findContact(CUSTOMER)).thenReturn(Optional.of(
                new CustomerContact(CUSTOMER, "An", "0901", null, null, false)));

        assertThatThrownBy(() -> service.markPaid(ONLINE_ID, "TT261100001", "14123456"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(payments, stock, notices, audit);
        verify(sales, never()).markPaid(anyLong(), any());
    }

    @Test
    void markPaidRequiresATransactionCode() {
        assertThatThrownBy(() -> service.markPaid(ONLINE_ID, " ", "x")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(onlineOrders, sales, payments, stock);
    }

    // ================================================================ markPaymentCancelled

    @Test
    void markPaymentCancelledOnlyNotifiesAndKeepsTheOrderWaiting() {
        OnlineOrder order = order(OnlineOrderStatus.PENDING_PAYMENT);

        service.markPaymentCancelled(ONLINE_ID);

        verify(notices).paymentFailed(order, 180_000);
        assertThat(order.getStatus()).isEqualTo(OnlineOrderStatus.PENDING_PAYMENT);
        verify(onlineOrders, never()).saveAndFlush(any());
        verifyNoInteractions(payments, stock, audit);
    }

    @Test
    void markPaymentCancelledOnACancelledOrderSendsNothing() {
        order(OnlineOrderStatus.CANCELLED);

        service.markPaymentCancelled(ONLINE_ID);

        verifyNoInteractions(notices, payments, stock, audit);
    }
}
