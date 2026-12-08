package com.petcare.module.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.dto.SepayWebhookAck;
import com.petcare.module.payment.dto.SepayWebhookPayload;
import com.petcare.module.payment.gateway.VietQrProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * Webhook nhận biến động số dư từ SePay (docs/adr/0175), chạy ngoài transaction như {@link PaymentCallbackFacade}:
 * xác thực {@code X-Sepay-Signature} HMAC-SHA256 (+ {@code X-Sepay-Timestamp}, chuỗi ký {@code "{timestamp}.{rawBody}"})
 * hoặc fallback {@code Authorization: Apikey <key>}, lọc tiền vào đúng tài khoản, tách mã {@code TT...} rồi chuyển cho
 * {@link PaymentCallbackService#handle} (khóa đơn, đối chiếu số tiền, idempotent).
 */
@Slf4j
@Component
public class SepayWebhookService {

    private static final Pattern TXN_CODE_PATTERN = Pattern.compile("(?i)(TT\\d{6,16})");
    private static final String API_KEY_PREFIX = "apikey ";
    private static final String SIGNATURE_PREFIX = "sha256=";
    private static final long MAX_TIMESTAMP_SKEW_SECONDS = 300;

    private final VietQrProperties props;
    private final PaymentCallbackService callbacks;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SepayWebhookService(VietQrProperties props, PaymentCallbackService callbacks, ObjectMapper objectMapper,
            Clock clock) {
        this.props = props;
        this.callbacks = callbacks;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public ResponseEntity<SepayWebhookAck> receive(String authorizationHeader, String signatureHeader,
            String timestampHeader, String rawBody) {
        String configuredKey = props.sepayApiKey();
        if (configuredKey == null || configuredKey.isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new SepayWebhookAck(false, "SePay webhook not configured"));
        }
        String key = configuredKey.strip();
        String body = rawBody == null ? "" : rawBody;
        if (hasText(signatureHeader) || hasText(timestampHeader)) {
            ResponseEntity<SepayWebhookAck> rejected = verifyHmac(key, signatureHeader, timestampHeader, body);
            if (rejected != null) {
                return rejected;
            }
        } else if (!matchesApiKey(key, authorizationHeader)) {
            log.warn("SEPAY_WEBHOOK_REJECTED reason=api_key");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new SepayWebhookAck(false, "Invalid API key"));
        }

        if (body.isBlank()) {
            return ResponseEntity.ok(new SepayWebhookAck(true, "Empty payload ignored"));
        }
        final SepayWebhookPayload payload;
        try {
            payload = objectMapper.readValue(body, SepayWebhookPayload.class);
        } catch (JsonProcessingException ex) {
            log.warn("SEPAY_WEBHOOK_REJECTED reason=invalid_json");
            return ResponseEntity.badRequest().body(new SepayWebhookAck(false, "Invalid payload"));
        }

        if (payload == null || !"in".equalsIgnoreCase(payload.transferType())
                || payload.transferAmount() == null || payload.transferAmount() <= 0) {
            return ResponseEntity.ok(new SepayWebhookAck(true, "Ignored non-incoming transfer"));
        }
        if (isOtherAccount(payload.accountNumber())) {
            return ResponseEntity.ok(new SepayWebhookAck(true, "Ignored other account"));
        }
        String txnCode = extractTxnCode(payload);
        if (txnCode == null) {
            return ResponseEntity.ok(new SepayWebhookAck(true, "No transaction code found"));
        }
        String gatewayTxnId = buildGatewayTxnId(payload, txnCode);
        try {
            PaymentCallbackService.Outcome outcome = callbacks.handle(
                    new GatewayTransaction(txnCode, gatewayTxnId, payload.transferAmount(), GatewayStatus.SUCCEEDED));
            log.info("SEPAY_WEBHOOK code={} amount={} outcome={}", txnCode, payload.transferAmount(), outcome);
            return ResponseEntity.ok(new SepayWebhookAck(true, outcome.name()));
        } catch (RuntimeException ex) {
            log.error("SEPAY_WEBHOOK_FAILED code={} ({})", txnCode, ex.toString(), ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new SepayWebhookAck(false, "Internal error"));
        }
    }

    private ResponseEntity<SepayWebhookAck> verifyHmac(String secret, String signatureHeader, String timestampHeader,
            String rawBody) {
        if (!hasText(signatureHeader) || !hasText(timestampHeader)) {
            log.warn("SEPAY_WEBHOOK_REJECTED reason=missing_hmac_header");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new SepayWebhookAck(false, "Missing signature headers"));
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(timestampHeader.strip());
        } catch (NumberFormatException ex) {
            log.warn("SEPAY_WEBHOOK_REJECTED reason=invalid_timestamp");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new SepayWebhookAck(false, "Invalid timestamp"));
        }
        if (Math.abs(clock.instant().getEpochSecond() - timestamp) > MAX_TIMESTAMP_SKEW_SECONDS) {
            log.warn("SEPAY_WEBHOOK_REJECTED reason=timestamp_expired");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new SepayWebhookAck(false, "Timestamp expired"));
        }
        String expected = SIGNATURE_PREFIX + hmacSha256Hex(secret, timestamp + "." + rawBody);
        String provided = signatureHeader.strip().toLowerCase(Locale.ROOT);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8))) {
            log.warn("SEPAY_WEBHOOK_REJECTED reason=hmac_mismatch");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new SepayWebhookAck(false, "Invalid signature"));
        }
        return null;
    }

    private static String hmacSha256Hex(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Cannot compute HMAC-SHA256", ex);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean matchesApiKey(String expected, String authorizationHeader) {
        if (authorizationHeader == null) {
            return false;
        }
        String trimmed = authorizationHeader.strip();
        if (trimmed.length() <= API_KEY_PREFIX.length()
                || !trimmed.regionMatches(true, 0, API_KEY_PREFIX, 0, API_KEY_PREFIX.length())) {
            return false;
        }
        String provided = trimmed.substring(API_KEY_PREFIX.length()).strip();
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isOtherAccount(String payloadAccount) {
        if (props.accountNo() == null || props.accountNo().isBlank()
                || payloadAccount == null || payloadAccount.isBlank()) {
            return false;
        }
        return !digitsOnly(props.accountNo()).equals(digitsOnly(payloadAccount));
    }

    private static String digitsOnly(String value) {
        return value.replaceAll("\\D", "");
    }

    private static String extractTxnCode(SepayWebhookPayload payload) {
        for (String candidate : new String[] {payload.code(), payload.content(), payload.description()}) {
            if (candidate == null || candidate.isBlank()) {
                continue;
            }
            Matcher matcher = TXN_CODE_PATTERN.matcher(candidate);
            if (matcher.find()) {
                return matcher.group(1).toUpperCase(Locale.ROOT);
            }
        }
        return null;
    }

    private static String buildGatewayTxnId(SepayWebhookPayload payload, String txnCode) {
        if (payload.id() != null) {
            return "SEPAY-" + payload.id();
        }
        if (payload.referenceCode() != null && !payload.referenceCode().isBlank()) {
            return "SEPAY-" + payload.referenceCode().strip();
        }
        return "SEPAY-" + txnCode;
    }
}
