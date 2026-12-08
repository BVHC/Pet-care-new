package com.petcare.module.payment.gateway;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.petcare.module.payment.api.PaymentGatewayClient;

/**
 * {@link PaymentGatewayClient} nói chuyện với VNPay (task 127, BR-TG-11), chọn bằng {@code PAYMENT_GATEWAY=VNPAY}.
 * Tạo địa chỉ thanh toán ký HMAC-SHA512 ({@link VnpayProtocol}) và xác thực callback / IPN. Không gọi API merchant của
 * VNPay: {@code querydr} bỏ cùng ST14 (docs/adr/0162), kết quả thanh toán chỉ tin từ IPN. Khóa chỉ dùng để ký, không vào
 * log hay thông báo lỗi.
 * <p>
 * Giả định VNPay (task 127; tạo phiên và IPN đã chạy với sandbox 29–30/11/2026):
 * <ul>
 *   <li>Địa chỉ thanh toán: {@code vnp_Version=2.1.0}, {@code vnp_Command=pay}, {@code vnp_CurrCode=VND},
 *       {@code vnp_OrderType=other}, {@code vnp_Locale=vn}, {@code vnp_OrderInfo} chỉ ASCII; {@code vnp_IpnUrl} không gửi
 *       (IPN đăng ký ở trang quản trị merchant).</li>
 *   <li>{@code vnp_TransactionNo} rỗng / {@code 0} (khách hủy) là không có mã ({@link VnpayProtocol#gatewayTxnId}).</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(prefix = "app.payment", name = "gateway", havingValue = "VNPAY")
public class VnpayGatewayClient implements PaymentGatewayClient {

    static final String SANDBOX_PAY_URL = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
    private static final String VERSION = "2.1.0";
    private static final String DEFAULT_IP = "127.0.0.1";

    private final PaymentProperties props;
    private final Clock clock;

    public VnpayGatewayClient(PaymentProperties props, Clock clock) {
        if (isBlank(props.merchantCode()) || isBlank(props.secret())) {
            throw new IllegalStateException("PAYMENT_GATEWAY=VNPAY cần PAYMENT_MERCHANT_CODE và PAYMENT_SECRET");
        }
        if (isBlank(props.returnUrl())) {
            throw new IllegalStateException("PAYMENT_GATEWAY=VNPAY cần PAYMENT_RETURN_URL");
        }
        this.props = props;
        this.clock = clock;
    }

    @Override
    public PaymentSession createSession(SessionRequest request) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_Version", VERSION);
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", props.merchantCode());
        params.put("vnp_Amount", String.valueOf(Math.multiplyExact(request.amount(), 100L)));
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", request.txnCode());
        params.put("vnp_OrderInfo", ascii(request.orderInfo()));
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", props.returnUrl());
        params.put("vnp_IpAddr", orDefault(request.clientIp(), DEFAULT_IP));
        // Giờ Việt Nam (VnpayProtocol.formatDate); đúng created_at của giao dịch (ADR-0159)
        params.put("vnp_CreateDate", VnpayProtocol.formatDate(
                request.createdAt() == null ? Instant.now(clock) : request.createdAt()));
        params.put("vnp_ExpireDate", VnpayProtocol.formatDate(request.expiresAt()));
        String base = isBlank(props.baseUrl()) ? SANDBOX_PAY_URL : props.baseUrl();
        return new PaymentSession(VnpayProtocol.signedUrl(base, params, props.secret()));
    }

    @Override
    public Optional<GatewayTransaction> verifyCallback(Map<String, String> parameters) {
        // Một merchant cho cả chuỗi: callback của website khác (vnp_TmnCode lệch) không được tin dù chữ ký đúng (ADR-0159)
        if (parameters == null || !props.merchantCode().equals(parameters.get("vnp_TmnCode"))) {
            return Optional.empty();
        }
        return VnpayProtocol.parseCallback(parameters, props.secret());
    }

    /** {@code vnp_OrderInfo} chỉ ASCII: bỏ dấu, {@code đ} thành {@code d}, ký tự lạ thành khoảng trắng. */
    static String ascii(String text) {
        if (text == null) {
            return "";
        }
        String plain = Normalizer.normalize(text.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return plain.replaceAll("[^A-Za-z0-9 .,:_-]", " ").replaceAll(" +", " ").trim();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String orDefault(String s, String fallback) {
        return isBlank(s) ? fallback : s;
    }
}
