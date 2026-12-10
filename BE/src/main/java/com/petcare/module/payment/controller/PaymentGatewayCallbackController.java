package com.petcare.module.payment.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.payment.dto.SepayWebhookAck;
import com.petcare.module.payment.dto.StripeWebhookAck;
import com.petcare.module.payment.dto.VnpayIpnAck;
import com.petcare.module.payment.service.PaymentCallbackFacade;
import com.petcare.module.payment.service.SepayWebhookService;
import com.petcare.module.payment.service.StripeWebhookService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;

/**
 * IPN của VNPay (payment-v1 #3; BR-TG-07, 08; docs/adr/0159). Công khai: {@code /api/public/**} nằm trong
 * {@code SecurityConfig.PUBLIC_PATHS} nên luôn ẩn danh (ADR-0005). Luôn HTTP 200 với {@code {RspCode, Message}} của
 * VNPay, không bọc {@code ApiResponse} và không đi qua {@code GlobalExceptionHandler} (VNPay gọi lại khi không nhận
 * {@code 00} / {@code 02}). Tin cậy chỉ bằng chữ ký HMAC-SHA512 + {@code vnp_TmnCode} + số tiền khớp + idempotent theo
 * {@code vnp_TxnRef} (ADR-0137 D4).
 */
@RestController
@RequestMapping("/api/public/payment-gateway")
public class PaymentGatewayCallbackController {

    private final PaymentCallbackFacade callbacks;
    private final SepayWebhookService sepay;
    private final StripeWebhookService stripe;

    public PaymentGatewayCallbackController(PaymentCallbackFacade callbacks, SepayWebhookService sepay,
            StripeWebhookService stripe) {
        this.callbacks = callbacks;
        this.sepay = sepay;
        this.stripe = stripe;
    }

    @Operation(operationId = "receiveStripeWebhook", tags = "Gateway callback",
            summary = "Nhận kết quả thanh toán Stripe Checkout",
            description = "Public. Kiểm chữ ký Stripe-Signature trên nội dung gốc trước khi xử lý giao dịch.")
    @PostMapping("/stripe-webhook")
    public ResponseEntity<StripeWebhookAck> receiveStripeWebhook(
            @RequestHeader(value = "Stripe-Signature", required = false) String signature,
            @RequestBody(required = false) String rawBody) {
        return stripe.receive(signature, rawBody);
    }

    @Operation(operationId = "receiveSepayWebhook", tags = "Gateway callback",
            summary = "Nhận webhook biến động số dư SePay (VietQR)",
            description = "ADR-0175 · BR-TG-07, 08. Actor: S02. Quyền: Public, kiểm `X-Sepay-Signature` (HMAC-SHA256) "
                    + "hoặc `Authorization: Apikey`. Tách mã giao dịch `TT...` từ nội dung chuyển khoản vào và chuyển trạng thái `PENDING → SUCCEEDED`.")
    @PostMapping("/sepay-webhook")
    public ResponseEntity<SepayWebhookAck> receiveSepayWebhook(
            @Parameter(description = "Header xác thực dạng `Apikey <SEPAY_WEBHOOK_API_KEY>` (fallback)")
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Parameter(description = "Chữ ký HMAC-SHA256 dạng `sha256=<hex>` của `{X-Sepay-Timestamp}.{rawBody}`")
            @RequestHeader(value = "X-Sepay-Signature", required = false) String signature,
            @Parameter(description = "Unix timestamp (giây) từ header `X-Sepay-Timestamp`")
            @RequestHeader(value = "X-Sepay-Timestamp", required = false) String timestamp,
            @RequestBody(required = false) String rawBody) {
        return sepay.receive(authorization, signature, timestamp, rawBody);
    }

    @Operation(operationId = "receivePaymentGatewayCallback", tags = "Gateway callback",
            summary = "Nhận kết quả thanh toán từ cổng",
            description = "UC63 · BR-TG-07, 08, 09. Actor: S02. Quyền: Public, kiểm chữ ký. "
                    + "Chuyển trạng thái: PENDING → SUCCEEDED / FAILED (Giao dịch#2, #3). IPN của VNPay: GET với các "
                    + "tham số `vnp_*`, luôn HTTP 200 kèm `RspCode` (00 ghi nhận · 01 không thấy giao dịch · 02 đã xử "
                    + "lý · 04 sai số tiền · 97 sai chữ ký · 99 lỗi khác, VNPay gọi lại). Idempotent theo mã tham chiếu.")
    @GetMapping("/callback")
    public VnpayIpnAck receivePaymentGatewayCallback(
            @Parameter(description = "Toàn bộ tham số `vnp_*` VNPay gửi, kể cả `vnp_SecureHash`")
            @RequestParam Map<String, String> parameters) {
        return callbacks.receive(parameters);
    }
}
