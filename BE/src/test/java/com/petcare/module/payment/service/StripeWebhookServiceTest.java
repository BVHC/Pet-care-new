package com.petcare.module.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;

import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.dto.PaymentTransactionStatus;
import com.petcare.module.payment.dto.StripeWebhookAck;
import com.petcare.module.payment.gateway.StripeProperties;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.petcare.module.payment.repository.PaymentTransactionDao.TransactionRow;
import com.petcare.module.payment.service.PaymentCallbackService.Outcome;
import com.stripe.Stripe;

class StripeWebhookServiceTest {

    private static final String SECRET = "webhook-signing-secret-for-unit-tests";
    private static final Instant NOW = Instant.now();
    private static final String CODE = "TT123";
    private static final long AMOUNT = 230_000L;

    private final PaymentTransactionDao transactions = mock(PaymentTransactionDao.class);
    private final PaymentCallbackService callbacks = mock(PaymentCallbackService.class);
    private final StripeWebhookService service = service(SECRET);

    @Test
    void returnsUnavailableWithoutWebhookSecret() {
        var response = service(" ").receive(null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).isEqualTo(new StripeWebhookAck(false, "Stripe webhook not configured"));
        verifyNoInteractions(transactions, callbacks);
    }

    @Test
    void rejectsMissingInvalidAndTamperedSignatures() throws Exception {
        String body = event("checkout.session.completed", "paid", "vnd", "230000");

        assertThat(service.receive(null, body).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.receive("bad-signature", body).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.receive("t=invalid,v1=bad-signature", body).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.receive("t", body).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.receive(sign(body), "").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.receive(sign(body), body.replace("230000", "230001")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.receive(sign("{invalid"), "{invalid").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(transactions, callbacks);
    }

    @ParameterizedTest
    @CsvSource({
        "checkout.session.completed, paid, 230000, SUCCEEDED",
        "checkout.session.async_payment_succeeded, paid, 230000, SUCCEEDED",
        "checkout.session.async_payment_failed, unpaid, null, FAILED",
        "checkout.session.expired, unpaid, null, FAILED"
    })
    void appliesSignedCheckoutOutcomes(String event, String paymentStatus, String amount, GatewayStatus status)
            throws Exception {
        stripeTransaction("STRIPE");
        var transaction = new GatewayTransaction(CODE, "pi_checkout_test", AMOUNT, status);
        when(callbacks.handle(transaction)).thenReturn(Outcome.CONFIRMED);
        String body = event(event, paymentStatus, "vnd", amount);

        var response = service.receive(sign(body), body);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new StripeWebhookAck(true, "CONFIRMED"));
        verify(callbacks).handle(transaction);
    }

    @ParameterizedTest
    @CsvSource({
        "checkout.session.completed, unpaid, IGNORED_UNPAID",
        "payment_intent.created, paid, IGNORED"
    })
    void acknowledgesEventsThatNeedNoUpdate(String event, String paymentStatus, String outcome) throws Exception {
        String body = event(event, paymentStatus, "vnd", "230000");

        assertThat(service.receive(sign(body), body).getBody()).isEqualTo(new StripeWebhookAck(true, outcome));
        verifyNoInteractions(transactions, callbacks);
    }

    @Test
    void doesNotApplyStripeEventToVnpayTransaction() throws Exception {
        stripeTransaction("VNPAY");
        String body = event("checkout.session.completed", "paid", "vnd", "230000");

        assertThat(service.receive(sign(body), body).getBody())
                .isEqualTo(new StripeWebhookAck(true, "IGNORED_WRONG_GATEWAY"));
        verifyNoInteractions(callbacks);
    }

    @Test
    void doesNotApplySuccessWithWrongCurrency() throws Exception {
        stripeTransaction("STRIPE");
        String body = event("checkout.session.completed", "paid", "usd", "230000");

        assertThat(service.receive(sign(body), body).getBody())
                .isEqualTo(new StripeWebhookAck(true, "IGNORED_CURRENCY_MISMATCH"));
        verifyNoInteractions(callbacks);
    }

    @Test
    void rejectsMalformedSignedCheckoutSession() throws Exception {
        String body = event("checkout.session.completed", "paid", "vnd", "230000")
                .replace("\"object\": \"checkout.session\",", "");

        assertThat(service.receive(sign(body), body).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(transactions, callbacks);
    }

    @Test
    void ignoresEventWithMismatchedInternalId() throws Exception {
        stripeTransaction("STRIPE");
        String body = event("checkout.session.completed", "paid", "vnd", "230000")
                .replace("\"transactionId\": \"42\"", "\"transactionId\": \"99\"");

        assertThat(service.receive(sign(body), body).getBody())
                .isEqualTo(new StripeWebhookAck(true, "IGNORED_TRANSACTION_MISMATCH"));
        verifyNoInteractions(callbacks);
    }

    @Test
    void supportsVersionMismatchAndMetadataFallback() throws Exception {
        stripeTransaction("STRIPE");
        var transaction = new GatewayTransaction(CODE, "cs_checkout_test", AMOUNT, GatewayStatus.SUCCEEDED);
        when(callbacks.handle(transaction)).thenReturn(Outcome.CONFIRMED);
        String body = event("checkout.session.completed", "paid", "vnd", "230000")
                .replace(Stripe.API_VERSION, "2020-08-27")
                .replace("\"client_reference_id\": \"TT123\"", "\"client_reference_id\": null")
                .replace("\"payment_intent\": \"pi_checkout_test\"", "\"payment_intent\": null");

        assertThat(service.receive(sign(body), body).getBody()).isEqualTo(new StripeWebhookAck(true, "CONFIRMED"));
    }

    @Test
    void returnsRetryableStatusWhenPaymentApplicationFails() throws Exception {
        stripeTransaction("STRIPE");
        when(callbacks.handle(new GatewayTransaction(CODE, "pi_checkout_test", AMOUNT, GatewayStatus.SUCCEEDED)))
                .thenThrow(new IllegalStateException("database write failed"));
        String body = event("checkout.session.completed", "paid", "vnd", "230000");

        assertThat(service.receive(sign(body), body).getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private StripeWebhookService service(String secret) {
        return new StripeWebhookService(new StripeProperties(null, secret, null, "vnd", null, null, true),
                transactions, callbacks);
    }

    private void stripeTransaction(String gateway) {
        when(transactions.findByCode(CODE)).thenReturn(Optional.of(new TransactionRow(42L, CODE, 23L, gateway, AMOUNT,
                PaymentTransactionStatus.PENDING, null, NOW.plusSeconds(1860), null, null, NOW)));
    }

    private static String event(String type, String paymentStatus, String currency, String amount) {
        return """
                {
                  "id": "evt_checkout_test",
                  "object": "event",
                  "api_version": "%s",
                  "type": "%s",
                  "livemode": false,
                  "data": {
                    "object": {
                      "id": "cs_checkout_test",
                      "object": "checkout.session",
                      "client_reference_id": "TT123",
                      "metadata": {"txnCode": "TT123", "transactionId": "42"},
                      "currency": "%s",
                      "amount_total": %s,
                      "payment_intent": "pi_checkout_test",
                      "payment_status": "%s"
                    }
                  }
                }
                """.formatted(Stripe.API_VERSION, type, currency, amount, paymentStatus);
    }

    private static String sign(String body) throws Exception {
        long timestamp = Instant.now().getEpochSecond();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] hash = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
        return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(hash);
    }
}
