package com.petcare.module.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.dto.SepayWebhookAck;
import com.petcare.module.payment.gateway.VietQrProperties;
import com.petcare.module.payment.service.PaymentCallbackService.Outcome;

class SepayWebhookServiceTest {

    private static final String API_KEY = "sepay-secret-key";
    private static final Instant NOW = Instant.ofEpochSecond(1796640691L);

    private final PaymentCallbackService callbacks = mock(PaymentCallbackService.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private SepayWebhookService service;

    @BeforeEach
    void setUp() {
        service = new SepayWebhookService(
                new VietQrProperties("970422", "MB Bank", "0123456789", "PET CARE", "compact2", API_KEY),
                callbacks, mapper, clock);
    }

    private static String json(String content, String transferType, Long amount, String accountNo) {
        return """
                {"id":92704,"gateway":"MBBank","transactionDate":"2026-12-07 16:30:00",\
                "accountNumber":"%s","code":null,"content":"%s",\
                "transferType":"%s","transferAmount":%d,"referenceCode":"FT26341","description":"%s"}
                """.formatted(accountNo, content, transferType, amount, content).strip();
    }

    private static String hmacSig(String secret, long timestamp, String rawBody) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((timestamp + "." + rawBody).getBytes(StandardCharsets.UTF_8));
        return "sha256=" + HexFormat.of().formatHex(digest);
    }

    @Test
    void missingConfiguredApiKeyReturns503() {
        SepayWebhookService unconfigured = new SepayWebhookService(
                new VietQrProperties("970422", "MB Bank", "0123456789", "PET CARE", "compact2", ""),
                callbacks, mapper, clock);

        ResponseEntity<SepayWebhookAck> res = unconfigured.receive("Apikey " + API_KEY, null, null,
                json("TT261200001", "in", 180_000L, "0123456789"));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        verifyNoInteractions(callbacks);
    }

    @Test
    void invalidOrMissingApiKeyReturns401WithoutCallingCallbacks() {
        String body = json("TT261200001", "in", 180_000L, "0123456789");
        ResponseEntity<SepayWebhookAck> missing = service.receive(null, null, null, body);
        ResponseEntity<SepayWebhookAck> wrong = service.receive("Apikey wrong", null, null, body);

        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(wrong.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(callbacks);
    }

    @Test
    void validHmacSignatureWithEscapedSlashesConfirmsPayment() throws Exception {
        when(callbacks.handle(any())).thenReturn(Outcome.CONFIRMED);
        String rawBody = "{\"gateway\":\"MBBank\",\"transactionDate\":\"2026-12-07 17:49:00\",\"accountNumber\":\"0123456789\",\"subAccount\":null,\"code\":null,\"content\":\"TT261200006- Ma GD ACSP\\/ ai205345\",\"transferType\":\"in\",\"description\":\"BankAPINotify TT261200006- Ma GD ACSP\\/ ai205345\",\"transferAmount\":25000,\"referenceCode\":\"FT26341283031996\",\"accumulated\":0,\"id\":105650527}";
        long ts = NOW.getEpochSecond();
        String sig = hmacSig(API_KEY, ts, rawBody);

        ResponseEntity<SepayWebhookAck> res = service.receive(null, sig, String.valueOf(ts), rawBody);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).isEqualTo(new SepayWebhookAck(true, "CONFIRMED"));
        verify(callbacks).handle(new GatewayTransaction("TT261200006", "SEPAY-105650527", 25_000L,
                GatewayStatus.SUCCEEDED));
    }

    @Test
    void invalidHmacOrExpiredTimestampReturns401WithoutCallingCallbacks() throws Exception {
        String rawBody = json("TT261200001", "in", 180_000L, "0123456789");
        long ts = NOW.getEpochSecond();
        String sig = hmacSig(API_KEY, ts, rawBody);

        ResponseEntity<SepayWebhookAck> tamperedBody = service.receive(null, sig, String.valueOf(ts),
                json("TT261200001", "in", 999_999L, "0123456789"));
        long oldTs = ts - 301;
        ResponseEntity<SepayWebhookAck> expiredTs = service.receive(null, hmacSig(API_KEY, oldTs, rawBody),
                String.valueOf(oldTs), rawBody);
        ResponseEntity<SepayWebhookAck> missingTs = service.receive(null, sig, null, rawBody);

        assertThat(tamperedBody.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(expiredTs.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(missingTs.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(callbacks);
    }

    @Test
    void outgoingTransferIsIgnoredWith200() {
        ResponseEntity<SepayWebhookAck> res = service.receive("Apikey " + API_KEY, null, null,
                json("TT261200001", "out", 180_000L, "0123456789"));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).isNotNull();
        assertThat(res.getBody().success()).isTrue();
        verifyNoInteractions(callbacks);
    }

    @Test
    void personalTransferWithoutTransactionCodeIsIgnoredWith200() {
        ResponseEntity<SepayWebhookAck> res = service.receive("Apikey " + API_KEY, null, null,
                json("Chuyen tien an trua", "in", 50_000L, "0123456789"));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        verifyNoInteractions(callbacks);
    }

    @Test
    void transferToAnotherAccountIsIgnoredWith200() {
        ResponseEntity<SepayWebhookAck> res = service.receive("Apikey " + API_KEY, null, null,
                json("TT261200001", "in", 180_000L, "9999999999"));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        verifyNoInteractions(callbacks);
    }

    @Test
    void validIncomingTransferExtractsUppercasedCodeAndCallsCallbackService() {
        when(callbacks.handle(any())).thenReturn(Outcome.CONFIRMED);

        ResponseEntity<SepayWebhookAck> res = service.receive("Apikey " + API_KEY, null, null,
                json("MBVCB.12345 tt261200001 CT tu VCB", "in", 180_000L, "0123456789"));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).isEqualTo(new SepayWebhookAck(true, "CONFIRMED"));
        verify(callbacks).handle(new GatewayTransaction("TT261200001", "SEPAY-92704", 180_000L, GatewayStatus.SUCCEEDED));
    }

    @Test
    void outcomeMismatchOrAlreadyConfirmedStillReturns200Ack() {
        for (Outcome outcome : new Outcome[] {Outcome.INVALID_AMOUNT, Outcome.ALREADY_CONFIRMED, Outcome.ORDER_NOT_FOUND}) {
            when(callbacks.handle(any())).thenReturn(outcome);
            ResponseEntity<SepayWebhookAck> res = service.receive("Apikey " + API_KEY, null, null,
                    json("TT261200001", "in", 100_000L, "0123456789"));
            assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(res.getBody()).isEqualTo(new SepayWebhookAck(true, outcome.name()));
        }
    }

    @Test
    void callbackRuntimeExceptionReturns500ForRetry() {
        when(callbacks.handle(any())).thenThrow(new IllegalStateException("db timeout"));

        ResponseEntity<SepayWebhookAck> res = service.receive("Apikey " + API_KEY, null, null,
                json("TT261200001", "in", 180_000L, "0123456789"));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(res.getBody()).isEqualTo(new SepayWebhookAck(false, "Internal error"));
    }
}
