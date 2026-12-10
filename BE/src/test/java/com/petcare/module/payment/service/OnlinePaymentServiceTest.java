package com.petcare.module.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.payment.api.PaymentGatewayClient;
import com.petcare.module.payment.api.PaymentGatewayClient.PaymentSession;
import com.petcare.module.payment.api.PaymentGatewayClient.SessionRequest;
import com.petcare.module.payment.dto.PaymentSessionResponse;
import com.petcare.module.payment.dto.PaymentTransactionResponse;
import com.petcare.module.payment.dto.PaymentTransactionResponse.VietQrInfo;
import com.petcare.module.payment.dto.PaymentTransactionStatus;
import com.petcare.module.payment.gateway.PaymentProperties;
import com.petcare.module.payment.gateway.StripeCheckoutClient;
import com.petcare.module.payment.gateway.VietQrProperties;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;
import com.petcare.module.shop.api.OnlineOrderStatus;
import com.petcare.module.shop.api.OnlinePaymentMethod;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;
import com.petcare.platform.sequence.DocumentCodeGenerator;

/**
 * payment-v1 #1, #2 (UC63, docs/adr/0159): 404 trước mọi khóa; thứ tự lỗi D4 (409 trạng thái → 409 giao dịch chờ → 400
 * BR-TG-06); thứ tự khóa đơn → guard → {@code document_counters} → INSERT → ký URL; nhánh lỗi không ghi gì; giờ tạo
 * giao dịch truyền đúng vào phiên cổng.
 */
class OnlinePaymentServiceTest {

    private static final long ACCOUNT = 5L;
    private static final long CUSTOMER = 9L;
    private static final long ONLINE_ID = 600L;
    private static final Instant NOW = Instant.parse("2026-11-30T17:00:00.123456789Z"); // 00:00 01/12 giờ VN
    private static final Instant NOW_MICROS = NOW.truncatedTo(ChronoUnit.MICROS);

    private final OnlineOrderApi onlineOrders = mock(OnlineOrderApi.class);
    private final PaymentTransactionDao transactions = mock(PaymentTransactionDao.class);
    private final PaymentGatewayClient gateway = mock(PaymentGatewayClient.class);
    private final DocumentCodeGenerator codes = mock(DocumentCodeGenerator.class);
    private final SystemConfigApi config = mock(SystemConfigApi.class);
    private final CustomerQueryApi customers = mock(CustomerQueryApi.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);
    private VietQrProperties vietQrProps;
    private OnlinePaymentService service;

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.accountId()).thenReturn(ACCOUNT);
        when(customers.findCustomerIdByAccountId(ACCOUNT)).thenReturn(Optional.of(CUSTOMER));
        when(onlineOrders.findCustomerId(ONLINE_ID)).thenReturn(Optional.of(CUSTOMER));
        when(config.getInt(ConfigKey.PAYMENT_TXN_TTL_MINUTES)).thenReturn(15);
        when(codes.next(any(), any(), any())).thenReturn("TT-2612-00007");
        when(transactions.insertPending(anyString(), anyLong(), anyString(), anyLong(), any(), any())).thenReturn(41L);
        when(gateway.createSession(any())).thenReturn(new PaymentSession("https://sandbox.vnpayment.vn/pay?x=1"));
        vietQrProps = new VietQrProperties("970422", "MB Bank", "0123456789", "PET CARE", "compact2", "secret-key");
        service = new OnlinePaymentService(onlineOrders, transactions, gateway,
                new PaymentProperties("VNPAY", "TESTCODE", "secret", null, "http://localhost/return", null),
                vietQrProps, codes, config, customers, scope, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void target(OnlineOrderStatus status, Instant dueAt) {
        target(status, dueAt, OnlinePaymentMethod.ONLINE);
    }

    private void target(OnlineOrderStatus status, Instant dueAt, OnlinePaymentMethod method) {
        when(onlineOrders.lockForPayment(ONLINE_ID)).thenReturn(new PaymentTarget(ONLINE_ID, "DO-2611-00001", 500L,
                CUSTOMER, 3L, status, 180_000, dueAt, method));
    }

    // ================================================================ #1 thành công

    @Test
    void startPaymentLocksTheOrderBeforeGuardsThenCountsThenInsertsThenSigns() {
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600));

        PaymentSessionResponse session = service.startPayment(ONLINE_ID, "203.0.113.7");

        InOrder inOrder = inOrder(onlineOrders, transactions, codes, gateway);
        inOrder.verify(onlineOrders).findCustomerId(ONLINE_ID);
        inOrder.verify(onlineOrders).lockForPayment(ONLINE_ID);
        inOrder.verify(transactions).existsPending(ONLINE_ID);
        inOrder.verify(codes).next("PAYMENT_TXN", "TT", LocalDate.parse("2026-12-01"));
        inOrder.verify(transactions).insertPending("TT261200007", ONLINE_ID, "VNPAY", 180_000,
                NOW_MICROS.plusSeconds(15 * 60), NOW_MICROS);
        inOrder.verify(gateway).createSession(any());
        inOrder.verify(transactions).setRedirectUrl(41L, "https://sandbox.vnpayment.vn/pay?x=1");
        assertThat(session).isEqualTo(new PaymentSessionResponse(41L, "TT261200007", 180_000,
                "https://sandbox.vnpayment.vn/pay?x=1", NOW_MICROS.plusSeconds(15 * 60)));
    }

    @Test
    void startPaymentSignsWithTheExactCreatedAtExpiryAmountAndClientIp() {
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600));

        service.startPayment(ONLINE_ID, "203.0.113.7");

        ArgumentCaptor<SessionRequest> captor = ArgumentCaptor.forClass(SessionRequest.class);
        verify(gateway).createSession(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new SessionRequest("TT261200007", 180_000,
                "Thanh toan don hang DO-2611-00001", NOW_MICROS.plusSeconds(15 * 60), "203.0.113.7", NOW_MICROS, 41L));
    }

    @Test
    void persistsAndReturnsAdjustedProviderExpiry() {
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600));
        Instant providerExpiry = NOW_MICROS.plusSeconds(31 * 60);
        String redirect = "https://checkout.stripe.example/session";
        when(gateway.createSession(any())).thenReturn(new PaymentSession(redirect, providerExpiry));

        var session = service.startPayment(ONLINE_ID, "203.0.113.7");

        verify(transactions).setRedirectUrlAndExpiry(41L, redirect, providerExpiry);
        assertThat(session.expiresAt()).isEqualTo(providerExpiry);
    }

    // ================================================================ #1 lỗi (thứ tự D4)

    @Test
    void anotherCustomersOrderIs404BeforeAnyLock() {
        when(onlineOrders.findCustomerId(ONLINE_ID)).thenReturn(Optional.of(77L));

        assertThatThrownBy(() -> service.startPayment(ONLINE_ID, null)).isInstanceOf(ResourceNotFoundException.class);
        verify(onlineOrders, never()).lockForPayment(anyLong());
        verifyNoInteractions(transactions, codes, gateway);
    }

    @Test
    void aMissingOrderIs404BeforeAnyLock() {
        when(onlineOrders.findCustomerId(ONLINE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.startPayment(ONLINE_ID, null)).isInstanceOf(ResourceNotFoundException.class);
        verify(onlineOrders, never()).lockForPayment(anyLong());
        verifyNoInteractions(transactions, codes, gateway);
    }

    @Test
    void anOrderNotWaitingForPaymentIs409EvenWhenAlsoOverdue() {
        target(OnlineOrderStatus.CANCELLED, NOW.minusSeconds(60));

        assertThatThrownBy(() -> service.startPayment(ONLINE_ID, null))
                .isInstanceOf(InvalidStateTransitionException.class);
        verifyNoInteractions(codes, gateway);
        verify(transactions, never()).insertPending(any(), anyLong(), any(), anyLong(), any(), any());
    }

    @Test
    void aPendingTransactionIs409BeforeTheOverdueCheck() {
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.minusSeconds(60));
        when(transactions.existsPending(ONLINE_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.startPayment(ONLINE_ID, null))
                .isInstanceOf(InvalidStateTransitionException.class);
        verifyNoInteractions(codes, gateway);
        verify(transactions, never()).insertPending(any(), anyLong(), any(), anyLong(), any(), any());
    }

    @Test
    void anOverdueOrderIs400BrTg06AndWritesNothing() {
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW_MICROS); // đúng hạn = đã quá hạn

        assertThatThrownBy(() -> service.startPayment(ONLINE_ID, null))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("BR-TG-06");
        verifyNoInteractions(codes, gateway);
        verify(transactions, never()).insertPending(any(), anyLong(), any(), anyLong(), any(), any());
    }

    // ================================================================ #2

    @Test
    void getMineReturnsOnlyTheCallersTransaction() {
        TransactionRow row = new TransactionRow(41L, "TT261200007", ONLINE_ID, 180_000, PaymentTransactionStatus.SUCCEEDED,
                "14123456", NOW.plusSeconds(900), NOW, null, NOW);
        when(transactions.findForCustomer(41L, CUSTOMER)).thenReturn(Optional.of(row));

        PaymentTransactionResponse response = service.getMine(41L);

        assertThat(response).isEqualTo(new PaymentTransactionResponse(41L, ONLINE_ID, PaymentTransactionStatus.SUCCEEDED,
                180_000, NOW.plusSeconds(900), NOW, null));
    }

    @Test
    void getMineOfSomeoneElsesTransactionIs404() {
        when(transactions.findForCustomer(41L, CUSTOMER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMine(41L)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ================================================================ VietQR

    @Test
    void startPaymentVietQrCreatesPendingAndReturnsInternalQrRoute() {
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600), OnlinePaymentMethod.VIETQR);
        when(transactions.findPendingByOnlineOrderId(ONLINE_ID)).thenReturn(Optional.empty());

        PaymentSessionResponse session = service.startPayment(ONLINE_ID, null);

        verifyNoInteractions(gateway);
        verify(transactions).insertPending("TT261200007", ONLINE_ID, "VIETQR", 180_000,
                NOW_MICROS.plusSeconds(15 * 60), NOW_MICROS);
        verify(transactions).setRedirectUrl(41L, "/payment/vietqr?transactionId=41");
        assertThat(session.redirectUrl()).isEqualTo("/payment/vietqr?transactionId=41");
    }

    @Test
    void startPaymentVietQrResumesExistingUnexpiredPendingSession() {
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600), OnlinePaymentMethod.VIETQR);
        TransactionRow pending = new TransactionRow(41L, "TT261200007", ONLINE_ID, "VIETQR", 180_000,
                PaymentTransactionStatus.PENDING, null, NOW_MICROS.plusSeconds(300), null, null, NOW_MICROS);
        when(transactions.findPendingByOnlineOrderId(ONLINE_ID)).thenReturn(Optional.of(pending));

        PaymentSessionResponse session = service.startPayment(ONLINE_ID, null);

        verifyNoInteractions(codes, gateway);
        verify(transactions, never()).insertPending(any(), anyLong(), any(), anyLong(), any(), any());
        assertThat(session.transactionId()).isEqualTo(41L);
        assertThat(session.redirectUrl()).isEqualTo("/payment/vietqr?transactionId=41");
    }

    @Test
    void startPaymentVietQrThrowsBrTg11WhenNotConfigured() {
        service = new OnlinePaymentService(onlineOrders, transactions, gateway,
                new PaymentProperties("VNPAY", "TESTCODE", "secret", null, "http://localhost/return", null),
                new VietQrProperties("", "", "", "", "", ""), codes, config, customers, scope,
                Clock.fixed(NOW, ZoneOffset.UTC));
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600), OnlinePaymentMethod.VIETQR);

        assertThatThrownBy(() -> service.startPayment(ONLINE_ID, null))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-TG-11"));
        verifyNoInteractions(codes, transactions, gateway);
    }

    @Test
    void getMineAttachesVietQrInfoForVietQrTransaction() {
        TransactionRow row = new TransactionRow(41L, "TT261200007", ONLINE_ID, "VIETQR", 180_000,
                PaymentTransactionStatus.PENDING, null, NOW_MICROS.plusSeconds(900), null, null, NOW_MICROS);
        when(transactions.findForCustomer(41L, CUSTOMER)).thenReturn(Optional.of(row));

        PaymentTransactionResponse response = service.getMine(41L);

        assertThat(response.vietQr()).isEqualTo(new VietQrInfo(
                "https://img.vietqr.io/image/970422-0123456789-compact2.png?amount=180000&addInfo=TT261200007&accountName=PET%20CARE",
                "970422", "MB Bank", "0123456789", "PET CARE", "TT261200007"));
    }

    @Test
    void startPaymentStripeUsesStripeCheckoutAlongsideVnpayGateway() {
        StripeCheckoutClient stripeCheckout = mock(StripeCheckoutClient.class);
        when(stripeCheckout.isConfigured()).thenReturn(true);
        Instant stripeExpiry = NOW_MICROS.plusSeconds(31 * 60);
        when(stripeCheckout.createSession(any()))
                .thenReturn(new PaymentSession("https://checkout.stripe.com/c/pay/cs_test_123", stripeExpiry));
        service = new OnlinePaymentService(onlineOrders, transactions, gateway,
                new PaymentProperties("VNPAY", "TESTCODE", "secret", null, "http://localhost/return", null),
                vietQrProps, stripeCheckout, codes, config, customers, scope, Clock.fixed(NOW, ZoneOffset.UTC));
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600), OnlinePaymentMethod.STRIPE);

        PaymentSessionResponse session = service.startPayment(ONLINE_ID, "127.0.0.1");

        verifyNoInteractions(gateway);
        verify(transactions).insertPending("TT261200007", ONLINE_ID, "STRIPE", 180_000,
                NOW_MICROS.plusSeconds(15 * 60), NOW_MICROS);
        verify(transactions).setRedirectUrlAndExpiry(41L, "https://checkout.stripe.com/c/pay/cs_test_123",
                stripeExpiry);
        assertThat(session.redirectUrl()).isEqualTo("https://checkout.stripe.com/c/pay/cs_test_123");
        assertThat(session.expiresAt()).isEqualTo(stripeExpiry);
    }

    @Test
    void startPaymentStripeThrowsBrTg11WhenNotConfigured() {
        StripeCheckoutClient stripeCheckout = mock(StripeCheckoutClient.class);
        when(stripeCheckout.isConfigured()).thenReturn(false);
        service = new OnlinePaymentService(onlineOrders, transactions, gateway,
                new PaymentProperties("VNPAY", "TESTCODE", "secret", null, "http://localhost/return", null),
                vietQrProps, stripeCheckout, codes, config, customers, scope, Clock.fixed(NOW, ZoneOffset.UTC));
        target(OnlineOrderStatus.PENDING_PAYMENT, NOW.plusSeconds(3600), OnlinePaymentMethod.STRIPE);

        assertThatThrownBy(() -> service.startPayment(ONLINE_ID, null))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-TG-11"));
        verifyNoInteractions(codes, transactions, gateway);
    }
}
