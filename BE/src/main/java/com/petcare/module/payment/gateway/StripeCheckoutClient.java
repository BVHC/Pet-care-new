package com.petcare.module.payment.gateway;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.petcare.module.payment.api.PaymentGatewayClient.PaymentSession;
import com.petcare.module.payment.api.PaymentGatewayClient.SessionRequest;

/**
 * Bean tạo phiên Stripe Hosted Checkout chạy song song với {@code PaymentGatewayClient} (VNPay / FAKE),
 * dùng khi đơn hàng chọn {@code OnlinePaymentMethod.STRIPE}. Không chặn khởi động khi chưa đặt
 * {@code STRIPE_SECRET_KEY}; kiểm tra khóa sandbox và tạo phiên qua {@link StripeGatewayClient}.
 */
@Component
public class StripeCheckoutClient {

    private final StripeProperties stripe;
    private final PaymentProperties payment;
    private final Clock clock;

    public StripeCheckoutClient(StripeProperties stripe, PaymentProperties payment, Clock clock) {
        this.stripe = stripe;
        this.payment = payment;
        this.clock = clock;
    }

    public boolean isConfigured() {
        return stripe != null && StringUtils.hasText(stripe.secretKey());
    }

    public PaymentSession createSession(SessionRequest request) {
        return new StripeGatewayClient(stripe, payment, clock).createSession(request);
    }
}
