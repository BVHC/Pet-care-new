package com.petcare.module.shop.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.module.inventory.api.StockApi;
import com.petcare.module.inventory.api.StockApi.OrderRef;
import com.petcare.module.payment.api.PaymentTransactionApi;
import com.petcare.module.sales.api.OnlineSalesOrderApi;
import com.petcare.module.sales.api.OnlineSalesOrderApi.OnlineOrderLineInput;
import com.petcare.module.shop.api.OnlineOrderApi;
import com.petcare.module.shop.api.OnlineOrderStatus;
import com.petcare.module.shop.entity.OnlineOrder;
import com.petcare.module.shop.fsm.OnlineOrderTransitionHandler;
import com.petcare.module.shop.repository.OnlineOrderRepository;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.metrics.BusinessMetrics;

/**
 * {@link OnlineOrderApi} thật (UC63, docs/adr/0159; BE-1 viết cho BE-2, chờ BE-2 xác nhận; thay
 * {@code OnlineOrderApiPlaceholder} của T55c). Chạy trong transaction của payment ({@code MANDATORY}), không catch.
 * <p>
 * Thứ tự khóa (ADR-0145): {@link #lockForPayment} khóa {@code online_orders} trước; {@link #markPaid} khóa tiếp
 * {@code orders} ({@link OnlineSalesOrderApi#markPaid}) → {@code payment_transactions}
 * ({@link PaymentTransactionApi#markSucceeded}) → {@code stock_reservations} → {@code stock_lots}
 * ({@link StockApi#consumeReservation}), rồi mới ghi dòng đơn, outbox và audit.
 */
@Service
public class OnlineOrderPaymentService implements OnlineOrderApi {

    static final String AUDIT_ACTION = "ONLINE_ORDER_PAID";

    private final OnlineOrderRepository onlineOrders;
    private final OnlineSalesOrderApi sales;
    private final PaymentTransactionApi payments;
    private final StockApi stock;
    private final CustomerQueryApi customers;
    private final OnlineOrderNotices notices;
    private final OnlineOrderTransitionHandler fsm;
    private final AuditRecorder audit;
    private final BusinessMetrics metrics;
    private final Clock clock;

    public OnlineOrderPaymentService(OnlineOrderRepository onlineOrders, OnlineSalesOrderApi sales,
            PaymentTransactionApi payments, StockApi stock, CustomerQueryApi customers, OnlineOrderNotices notices,
            OnlineOrderTransitionHandler fsm, AuditRecorder audit, BusinessMetrics metrics, Clock clock) {
        this.onlineOrders = onlineOrders;
        this.sales = sales;
        this.payments = payments;
        this.stock = stock;
        this.customers = customers;
        this.notices = notices;
        this.fsm = fsm;
        this.audit = audit;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Long> findCustomerId(Long onlineOrderId) {
        return onlineOrderId == null ? Optional.empty() : onlineOrders.findCustomerIdById(onlineOrderId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PaymentTarget lockForPayment(Long onlineOrderId) {
        OnlineOrder order = lock(onlineOrderId);
        return new PaymentTarget(order.getId(), order.getCode(), order.getOrderId(), order.getCustomerId(),
                order.getBranchId(), order.getStatus(), amountOf(order), order.getPaymentDueAt(),
                order.getPaymentMethod());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PaymentTarget> tryLockForPayment(Long onlineOrderId) {
        if (onlineOrderId == null) {
            throw new IllegalArgumentException("onlineOrderId là bắt buộc");
        }
        if (onlineOrders.lockByIdSkipLocked(onlineOrderId).isEmpty()) {
            if (onlineOrders.findCustomerIdById(onlineOrderId).isEmpty()) {
                throw notFound(onlineOrderId);
            }
            return Optional.empty(); // đang bị khóa
        }
        OnlineOrder order = onlineOrders.findById(onlineOrderId).orElseThrow(() -> notFound(onlineOrderId));
        return Optional.of(new PaymentTarget(order.getId(), order.getCode(), order.getOrderId(), order.getCustomerId(),
                order.getBranchId(), order.getStatus(), amountOf(order), order.getPaymentDueAt(),
                order.getPaymentMethod()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markPaid(Long onlineOrderId, String transactionCode, String gatewayTxnId) {
        if (transactionCode == null || transactionCode.isBlank()) {
            throw new IllegalArgumentException("transactionCode là bắt buộc");
        }
        // Khóa lại là no-op khi bên gọi đã giữ khóa; nạp entity sau khóa (không findById trước khóa)
        OnlineOrder order = lock(onlineOrderId);
        if (order.getStatus() == OnlineOrderStatus.PAID) {
            return; // idempotent
        }
        fsm.validateTransition(order.getStatus(), OnlineOrderStatus.PAID); // trạng thái khác → 409
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        long amount = amountOf(order);
        Long actorAccountId = customerAccountId(order);

        sales.markPaid(order.getOrderId(), now);                                    // orders
        payments.markSucceeded(transactionCode, gatewayTxnId, now);                 // payment_transactions
        stock.consumeReservation(new OrderRef(order.getId(), order.getOrderId()),   // stock_reservations → stock_lots
                actorAccountId);
        order.markPaid(now);
        onlineOrders.saveAndFlush(order);

        notices.paid(order, amount);
        audit.record(AuditEntry.of(AUDIT_ACTION).entity("online_orders", order.getId())
                .before(Map.of("status", OnlineOrderStatus.PENDING_PAYMENT.name()))
                .after(auditAfter(order, transactionCode, gatewayTxnId, amount))
                .actor(null, null)); // hệ thống: callback của cổng, không có phiên đăng nhập
        String[] tags = {"branch", order.getBranchId().toString(), "source", "ONLINE"};
        metrics.increment(BusinessMetrics.ORDER_PAID, tags);
        metrics.add(BusinessMetrics.ORDER_PAID_AMOUNT, amount, tags);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markPaymentCancelled(Long onlineOrderId) {
        OnlineOrder order = lock(onlineOrderId);
        if (order.getStatus() != OnlineOrderStatus.PENDING_PAYMENT) {
            return; // đơn đã hủy / đã trả: không còn gì để nhắc khách thanh toán lại
        }
        notices.paymentFailed(order, amountOf(order));
    }

    private OnlineOrder lock(Long onlineOrderId) {
        if (onlineOrderId == null) {
            throw new IllegalArgumentException("onlineOrderId là bắt buộc");
        }
        onlineOrders.lockById(onlineOrderId).orElseThrow(() -> notFound(onlineOrderId));
        return onlineOrders.findById(onlineOrderId).orElseThrow(() -> notFound(onlineOrderId));
    }

    /** Tiền hàng đã chụp lúc đặt (BR-BH-03) + phí vận chuyển của đơn: cùng công thức tổng của {@code OnlineOrderService.place}. */
    private long amountOf(OnlineOrder order) {
        List<OnlineOrderLineInput> lines = sales.findLines(List.of(order.getOrderId()))
                .getOrDefault(order.getOrderId(), List.of());
        if (lines.isEmpty()) {
            throw new IllegalStateException("Order #" + order.getOrderId() + " của đơn online " + order.getCode()
                    + " không có dòng hàng");
        }
        long subtotal = 0;
        for (OnlineOrderLineInput line : lines) {
            subtotal = Math.addExact(subtotal, Math.multiplyExact(line.unitPrice(), (long) line.quantity()));
        }
        return Math.addExact(subtotal, order.getShippingFee());
    }

    /** D10 (ADR-0159): xuất kho ghi tên tài khoản của khách đặt đơn; đơn online luôn có tài khoản (BR-BH-07). */
    private Long customerAccountId(OnlineOrder order) {
        return customers.findContact(order.getCustomerId()).map(CustomerContact::accountId)
                .orElseThrow(() -> new IllegalStateException("Đơn online " + order.getCode()
                        + " có hồ sơ khách không gắn tài khoản: " + order.getCustomerId()));
    }

    private static Map<String, Object> auditAfter(OnlineOrder order, String transactionCode, String gatewayTxnId,
            long amount) {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", OnlineOrderStatus.PAID.name());
        after.put("orderId", order.getOrderId());
        after.put("transactionCode", transactionCode);
        after.put("gatewayTxnId", gatewayTxnId);
        after.put("amount", amount);
        return after;
    }

    private static ResourceNotFoundException notFound(Long onlineOrderId) {
        return new ResourceNotFoundException("đơn hàng online", onlineOrderId);
    }
}
