package com.petcare.module.payment.service;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.google.gson.JsonParseException;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.dto.StripeWebhookAck;
import com.petcare.module.payment.gateway.StripeProperties;
import com.petcare.module.payment.repository.PaymentTransactionDao;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class StripeWebhookService {

    private final StripeProperties properties;
    private final PaymentTransactionDao transactions;
    private final PaymentCallbackService callbacks;

    public StripeWebhookService(StripeProperties properties, PaymentTransactionDao transactions,
            PaymentCallbackService callbacks) {
        this.properties = properties;
        this.transactions = transactions;
        this.callbacks = callbacks;
    }

    public ResponseEntity<StripeWebhookAck> receive(String signature, String rawBody) {
        if (!StringUtils.hasText(properties.webhookSecret())) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, "Stripe webhook not configured");
        }
        if (!StringUtils.hasText(signature) || !StringUtils.hasText(rawBody)) {
            return error(HttpStatus.BAD_REQUEST, "Missing Stripe signature or body");
        }

        try {
            Event event = verifyEvent(signature, rawBody);
            if (event == null || !StringUtils.hasText(event.getType())) {
                return error(HttpStatus.BAD_REQUEST, "Invalid Stripe event");
            }
            if (properties.sandboxOnly() && Boolean.TRUE.equals(event.getLivemode())) {
                return ack("IGNORED_LIVE_EVENT");
            }
            return handleEvent(event);
        } catch (SignatureVerificationException | EventDataObjectDeserializationException | JsonParseException ex) {
            log.warn("STRIPE_WEBHOOK_REJECTED errorType={}", ex.getClass().getSimpleName());
            return error(HttpStatus.BAD_REQUEST, "Invalid Stripe event or signature");
        } catch (RuntimeException ex) {
            log.error("STRIPE_WEBHOOK_FAILED errorType={}", ex.getClass().getSimpleName());
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");
        }
    }

    private Event verifyEvent(String signature, String rawBody) throws SignatureVerificationException {
        try {
            return Webhook.constructEvent(rawBody, signature.strip(), properties.webhookSecret().strip());
        } catch (NumberFormatException | IndexOutOfBoundsException ex) {
            // Stripe's SDK can throw these for malformed signature header fields.
            throw new JsonParseException("Invalid Stripe signature header", ex);
        }
    }

    private ResponseEntity<StripeWebhookAck> handleEvent(Event event) throws EventDataObjectDeserializationException {
        GatewayStatus status = switch (event.getType()) {
            case "checkout.session.completed", "checkout.session.async_payment_succeeded" -> GatewayStatus.SUCCEEDED;
            case "checkout.session.async_payment_failed", "checkout.session.expired" -> GatewayStatus.FAILED;
            default -> null;
        };
        if (status == null) {
            return ack("IGNORED");
        }
        if (event.getData() == null) {
            return error(HttpStatus.BAD_REQUEST, "Invalid Stripe Checkout Session");
        }
        StripeObject object = readDataObject(event);
        if (!(object instanceof Session session)) {
            return error(HttpStatus.BAD_REQUEST, "Invalid Stripe Checkout Session");
        }
        if ("checkout.session.completed".equals(event.getType()) && !"paid".equalsIgnoreCase(session.getPaymentStatus())) {
            return ack("IGNORED_UNPAID");
        }
        return apply(session, status);
    }

    private static StripeObject readDataObject(Event event) throws EventDataObjectDeserializationException {
        var deserializer = event.getDataObjectDeserializer();
        try {
            StripeObject object = StringUtils.hasText(event.getApiVersion())
                    ? deserializer.getObject().orElse(null) : null;
            // A verified snapshot may use a different API version from the SDK.
            return object == null ? deserializer.deserializeUnsafe() : object;
        } catch (NullPointerException | IllegalStateException | UnsupportedOperationException ex) {
            // The SDK expects data.object and its type discriminator to exist.
            throw new JsonParseException("Invalid Stripe Checkout Session", ex);
        }
    }

    private ResponseEntity<StripeWebhookAck> apply(Session session, GatewayStatus status) {
        var metadata = session.getMetadata();
        String code = session.getClientReferenceId();
        if (!StringUtils.hasText(code) && metadata != null) {
            code = metadata.get("txnCode");
        }
        if (!StringUtils.hasText(code)) {
            return ack("IGNORED_NO_TXN_CODE");
        }
        var row = transactions.findByCode(code).orElse(null);
        if (row == null) {
            return ack("ORDER_NOT_FOUND");
        }
        if (!"STRIPE".equalsIgnoreCase(row.gateway())) {
            log.warn("STRIPE_WEBHOOK_REJECTED reason=wrong_gateway transactionId={}", row.id());
            return ack("IGNORED_WRONG_GATEWAY");
        }
        String transactionId = metadata == null ? null : metadata.get("transactionId");
        if (StringUtils.hasText(transactionId) && !Long.toString(row.id()).equals(transactionId)) {
            log.warn("STRIPE_WEBHOOK_REJECTED reason=transaction_id_mismatch transactionId={}", row.id());
            return ack("IGNORED_TRANSACTION_MISMATCH");
        }
        if (status == GatewayStatus.SUCCEEDED && !properties.currency().strip().equalsIgnoreCase(session.getCurrency())) {
            log.warn("STRIPE_WEBHOOK_REJECTED reason=currency_mismatch transactionId={}", row.id());
            return ack("IGNORED_CURRENCY_MISMATCH");
        }

        Long amount = session.getAmountTotal();
        String gatewayTxnId = StringUtils.hasText(session.getPaymentIntent()) ? session.getPaymentIntent() : session.getId();
        if (!StringUtils.hasText(gatewayTxnId) || status == GatewayStatus.SUCCEEDED && (amount == null || amount <= 0)) {
            return error(HttpStatus.BAD_REQUEST, "Missing or invalid Stripe Checkout Session fields");
        }
        var outcome = callbacks.handle(new GatewayTransaction(code, gatewayTxnId,
                amount == null ? row.amount() : amount, status));
        return ack(outcome.name());
    }

    private static ResponseEntity<StripeWebhookAck> ack(String status) {
        return ResponseEntity.ok(new StripeWebhookAck(true, status));
    }

    private static ResponseEntity<StripeWebhookAck> error(HttpStatus httpStatus, String status) {
        return ResponseEntity.status(httpStatus).body(new StripeWebhookAck(false, status));
    }
}
