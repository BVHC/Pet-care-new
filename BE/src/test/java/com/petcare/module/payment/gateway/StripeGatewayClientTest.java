package com.petcare.module.payment.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.petcare.module.payment.api.PaymentGatewayClient.SessionRequest;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;

class StripeGatewayClientTest {

    private static final Instant NOW = Instant.parse("2026-12-01T01:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String RETURN_URL = "https://petcare.example/checkout/result?source=shop#result";
    private static final PaymentProperties PAYMENT = new PaymentProperties("STRIPE", null, null, null,
            RETURN_URL, null);

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "sk_live_example", "rk_live_example", "pk_test_example"})
    void rejectsMissingOrNonSandboxSecretKeys(String key) {
        assertThatIllegalStateException().isThrownBy(() -> new CapturingClient(key));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sk_test_example", "rk_test_example"})
    void buildsHostedCheckoutWithVndAndReturnCorrelation(String key) {
        var client = new CapturingClient(key);
        var request = new SessionRequest("TT123", 230_000L, "Pet Care order", NOW.plusSeconds(900),
                "127.0.0.1", NOW, 42L);

        var result = client.createSession(request);

        assertThat(result.redirectUrl()).isEqualTo("https://checkout.stripe.example/session");
        assertThat(result.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(31)));
        assertThat(client.params.getMode()).isEqualTo(SessionCreateParams.Mode.PAYMENT);
        assertThat(client.params.getClientReferenceId()).isEqualTo("TT123");
        assertThat(client.params.getMetadata()).containsEntry("txnCode", "TT123").containsEntry("transactionId", "42");
        assertThat(client.options.getApiKey()).isEqualTo(key);
        assertThat(client.options.getIdempotencyKey()).isEqualTo("petcare-checkout-TT123");
        assertThat(client.params.getExpiresAt()).isEqualTo(result.expiresAt().getEpochSecond());
        var item = client.params.getLineItems().getFirst();
        assertThat(item.getQuantity()).isEqualTo(1L);
        assertThat(item.getPriceData().getCurrency()).isEqualTo("vnd");
        assertThat(item.getPriceData().getUnitAmount()).isEqualTo(230_000L);
        assertThat(item.getPriceData().getProductData().getName()).isEqualTo("Pet Care order");
        assertThat(client.params.getSuccessUrl()).isEqualTo(
                "https://petcare.example/checkout/result?source=shop&transactionId=42&session_id={CHECKOUT_SESSION_ID}#result");
        assertThat(client.params.getCancelUrl()).isEqualTo(
                "https://petcare.example/checkout/result?source=shop&transactionId=42&cancelled=true#result");
        assertThat(client.verifyCallback(Map.of())).isEmpty();
    }

    @Test
    void clampsLongExpiryAndSupportsLegacyRequestWithoutId() {
        var client = new CapturingClient("sk_test_example");
        var request = new SessionRequest("TT123", 230_000L, null, NOW.plus(Duration.ofDays(2)), "127.0.0.1");

        var result = client.createSession(request);

        assertThat(result.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)).minus(Duration.ofMinutes(5)));
        assertThat(client.params.getMetadata()).containsOnlyKeys("txnCode");
        assertThat(client.params.getSuccessUrl()).doesNotContain("transactionId=");
        assertThat(client.params.getLineItems().getFirst().getPriceData().getProductData().getName())
                .isEqualTo("Thanh toan don hang TT123");
    }

    private static class CapturingClient extends StripeGatewayClient {
        private SessionCreateParams params;
        private RequestOptions options;

        CapturingClient(String key) {
            super(new StripeProperties(key, null, null, " VND ", null, null, true), PAYMENT, CLOCK);
        }

        @Override
        protected Session createStripeSession(SessionCreateParams params, RequestOptions options) {
            this.params = params;
            this.options = options;
            var session = new Session();
            session.setUrl("https://checkout.stripe.example/session");
            return session;
        }
    }
}
