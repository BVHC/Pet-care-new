package com.petcare.module.payment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.payment.api.PaymentGatewayClient;
import com.petcare.module.payment.api.PaymentGatewayClient.PaymentSession;
import com.petcare.module.payment.api.PaymentGatewayClient.SessionRequest;
import com.petcare.module.payment.dto.PaymentSessionResponse;
import com.petcare.module.payment.dto.PaymentTransactionResponse;
import com.petcare.module.payment.gateway.PaymentProperties;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderApi.PaymentTarget;
import com.petcare.module.shop.api.OnlineOrderStatus;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.sequence.DocumentCodeGenerator;

/**
 * payment-v1 #1 (bắt đầu thanh toán, Giao dịch#1) và #2 (trạng thái giao dịch của tôi) — UC63, BR-TG-06, docs/adr/0159
 * (BE-1 viết cho BE-2, chờ BE-2 xác nhận). Chỉ CUSTOMER, chỉ đơn của mình: đơn / giao dịch không có hoặc của khách khác
 * là 404 (ADR-0006).
 * <p>
 * #1 trong một transaction, thứ tự (ADR-0145): chủ đơn đọc không khóa (404 trước mọi khóa) → khóa {@code online_orders}
 * ({@link OnlineOrderApi#lockForPayment}) → guard dưới khóa: 409 trạng thái → 409 đã có giao dịch {@code PENDING} → 400
 * {@code BR-TG-06} quá hạn thanh toán (D4) → {@code document_counters} (mã {@code TT…}, khóa cuối) → INSERT giao dịch →
 * ký URL ({@code createSession} chỉ tính HMAC, không gọi mạng, nên được chạy trong transaction — D3) → lưu
 * {@code redirect_url}.
 */
@Service
public class OnlinePaymentService {

    static final String DOC_TYPE = "PAYMENT_TXN";
    static final String PREFIX = "TT";

    private final OnlineOrderApi onlineOrders;
    private final PaymentTransactionDao transactions;
    private final PaymentGatewayClient gateway;
    private final PaymentProperties props;
    private final DocumentCodeGenerator codes;
    private final SystemConfigApi config;
    private final CustomerQueryApi customers;
    private final BranchScope scope;
    private final Clock clock;

    public OnlinePaymentService(OnlineOrderApi onlineOrders, PaymentTransactionDao transactions,
            PaymentGatewayClient gateway, PaymentProperties props, DocumentCodeGenerator codes, SystemConfigApi config,
            CustomerQueryApi customers, BranchScope scope, Clock clock) {
        this.onlineOrders = onlineOrders;
        this.transactions = transactions;
        this.gateway = gateway;
        this.props = props;
        this.codes = codes;
        this.config = config;
        this.customers = customers;
        this.scope = scope;
        this.clock = clock;
    }

    /** payment-v1 #1 {@code payOnlineOrder}. */
    @Transactional
    public PaymentSessionResponse startPayment(Long onlineOrderId, String clientIp) {
        Long customerId = ownCustomerId();
        Long owner = onlineOrders.findCustomerId(onlineOrderId).orElseThrow(() -> orderNotFound(onlineOrderId));
        if (!owner.equals(customerId)) {
            throw orderNotFound(onlineOrderId);
        }
        PaymentTarget order = onlineOrders.lockForPayment(onlineOrderId);

        if (order.status() != OnlineOrderStatus.PENDING_PAYMENT) {
            throw new InvalidStateTransitionException("đơn hàng online (thanh toán)", order.status().name(),
                    OnlineOrderStatus.PAID.name());
        }
        if (transactions.existsPending(order.onlineOrderId())) {
            throw new InvalidStateTransitionException("đơn hàng online (đang có giao dịch chờ thanh toán)",
                    order.status().name(), OnlineOrderStatus.PAID.name());
        }
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (!now.isBefore(order.paymentDueAt())) {
            throw new BusinessRuleViolationException("BR-TG-06",
                    "Đơn hàng " + order.code() + " đã quá hạn thanh toán");
        }

        String code = codes.next(DOC_TYPE, PREFIX, LocalDate.ofInstant(now, TimeConfig.BUSINESS_ZONE)).replace("-", "");
        Instant expiresAt = now.plus(Duration.ofMinutes(config.getInt(ConfigKey.PAYMENT_TXN_TTL_MINUTES)));
        long id = transactions.insertPending(code, order.onlineOrderId(), props.gateway(), order.amount(), expiresAt, now);
        PaymentSession session = gateway.createSession(new SessionRequest(code, order.amount(),
                "Thanh toan don hang " + order.code(), expiresAt, clientIp, now));
        transactions.setRedirectUrl(id, session.redirectUrl());
        return new PaymentSessionResponse(id, code, order.amount(), session.redirectUrl(), expiresAt);
    }

    /** payment-v1 #2 {@code getMyPaymentTransaction}: chỉ đọc. */
    @Transactional(readOnly = true)
    public PaymentTransactionResponse getMine(Long transactionId) {
        Long customerId = ownCustomerId();
        return transactions.findForCustomer(transactionId, customerId)
                .map(PaymentTransactionDao.TransactionRow::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("giao dịch thanh toán", transactionId));
    }

    /** BR-KH-01: tài khoản khách luôn có hồ sơ; không có là dữ liệu hỏng (500), như shop. */
    private Long ownCustomerId() {
        Long accountId = scope.current().accountId();
        return customers.findCustomerIdByAccountId(accountId).orElseThrow(
                () -> new IllegalStateException("Tài khoản khách #" + accountId + " không có hồ sơ khách"));
    }

    private static ResourceNotFoundException orderNotFound(Long onlineOrderId) {
        return new ResourceNotFoundException("đơn hàng online", onlineOrderId);
    }
}
