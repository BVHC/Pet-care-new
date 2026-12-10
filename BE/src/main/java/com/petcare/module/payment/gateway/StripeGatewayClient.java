package com.petcare.module.payment.gateway;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

import com.petcare.module.payment.api.PaymentGatewayClient;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;

@Component
@ConditionalOnProperty(prefix = "app.payment", name = "gateway", havingValue = "STRIPE")
public class StripeGatewayClient implements PaymentGatewayClient {

    private final String apiKey;
    private final String currency;
    private final String successUrl;
    private final String cancelUrl;
    private final Clock clock;

    public StripeGatewayClient(StripeProperties stripe, PaymentProperties payment, Clock clock) {
        this.apiKey = required(stripe.secretKey(), "STRIPE_SECRET_KEY");
        if (stripe.sandboxOnly() && !apiKey.startsWith("sk_test_") && !apiKey.startsWith("rk_test_")) {
            throw new IllegalStateException("Stripe sandbox requires an sk_test_ or rk_test_ key");
        }
        this.currency = required(stripe.currency(), "STRIPE_CURRENCY").toLowerCase(Locale.ROOT);
        this.successUrl = required(StringUtils.hasText(stripe.successUrl()) ? stripe.successUrl()
                : payment.returnUrl(), "STRIPE_SUCCESS_URL or PAYMENT_RETURN_URL");
        this.cancelUrl = StringUtils.hasText(stripe.cancelUrl()) ? stripe.cancelUrl().strip()
                : required(StringUtils.hasText(payment.returnUrl()) ? payment.returnUrl() : successUrl, "STRIPE_CANCEL_URL");
        this.clock = clock;
    }

    @Override
    public PaymentSession createSession(SessionRequest request) {
        String name = StringUtils.hasText(request.orderInfo()) ? request.orderInfo()
                : "Thanh toan don hang " + request.txnCode();
        var price = SessionCreateParams.LineItem.PriceData.builder()
                .setCurrency(currency)
                .setUnitAmount(request.amount())
                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder().setName(name).build())
                .build();
        long expiresAt = checkoutExpiry(request.expiresAt()).getEpochSecond();
        var params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setClientReferenceId(request.txnCode())
                .putMetadata("txnCode", request.txnCode())
                .setExpiresAt(expiresAt)
                .setSuccessUrl(returnUrl(successUrl, request.transactionId(), "session_id", "{CHECKOUT_SESSION_ID}"))
                .setCancelUrl(returnUrl(cancelUrl, request.transactionId(), "cancelled", "true"))
                .addLineItem(SessionCreateParams.LineItem.builder().setQuantity(1L).setPriceData(price).build());
        if (request.transactionId() != null) {
            params.putMetadata("transactionId", request.transactionId().toString());
        }
        var options = RequestOptions.builder()
                .setApiKey(apiKey)
                .setIdempotencyKey("petcare-checkout-" + request.txnCode())
                .build();
        try {
            Session session = createStripeSession(params.build(), options);
            if (!StringUtils.hasText(session.getUrl())) {
                throw new IllegalStateException("Stripe Checkout did not return a redirect URL");
            }
            return new PaymentSession(session.getUrl(), Instant.ofEpochSecond(expiresAt));
        } catch (StripeException ex) {
            // Provider errors can contain request details. Keep credentials out of logs.
            throw new IllegalStateException("Stripe Checkout session creation failed (HTTP " + ex.getStatusCode() + ")");
        }
    }

    protected Session createStripeSession(SessionCreateParams params, RequestOptions options) throws StripeException {
        return Session.create(params, options);
    }

    @Override
    public Optional<GatewayTransaction> verifyCallback(Map<String, String> parameters) {
        return Optional.empty();
    }

    private Instant checkoutExpiry(Instant expiresAt) {
        Instant now = clock.instant();
        Instant minimum = now.plus(31, ChronoUnit.MINUTES);
        Instant maximum = now.plus(1435, ChronoUnit.MINUTES);
        if (expiresAt.isBefore(minimum)) {
            return minimum;
        }
        return expiresAt.isAfter(maximum) ? maximum : expiresAt;
    }

    private static String returnUrl(String baseUrl, Long id, String key, String value) {
        var builder = UriComponentsBuilder.fromUriString(baseUrl);
        if (id != null) {
            builder.replaceQueryParam("transactionId", id);
        }
        // Stripe replaces the literal Checkout Session placeholder on redirect.
        return builder.replaceQueryParam(key, value).build().toUriString();
    }

    private static String required(String value, String setting) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException("Stripe Checkout requires " + setting);
        }
        return value.strip();
    }
}
