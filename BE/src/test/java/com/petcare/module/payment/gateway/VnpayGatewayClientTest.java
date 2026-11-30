package com.petcare.module.payment.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.SessionRequest;

/**
 * {@link VnpayGatewayClient} (task 127) không gọi sandbox: địa chỉ thanh toán được dựng và ký đúng, callback chỉ tin khi
 * đúng chữ ký và đúng mã website. Không còn {@code querydr} (bỏ cùng ST14, docs/adr/0162).
 */
class VnpayGatewayClientTest {

    private static final String SECRET = "SECRETKEY123";
    private static final Instant NOW = Instant.parse("2026-11-17T03:00:00Z");

    private final VnpayGatewayClient client = new VnpayGatewayClient(new PaymentProperties("VNPAY", "TESTCODE", SECRET,
            null, "http://localhost:5173/checkout/result", null), Clock.fixed(NOW, ZoneOffset.UTC));

    private static Map<String, String> query(String url) {
        Map<String, String> out = new LinkedHashMap<>();
        Arrays.stream(URI.create(url).getRawQuery().split("&")).forEach(kv -> {
            String[] p = kv.split("=", 2);
            out.put(URLDecoder.decode(p[0], StandardCharsets.UTF_8), URLDecoder.decode(p[1], StandardCharsets.UTF_8));
        });
        return out;
    }

    // ---------------------------------------------------------------- createSession

    @Test
    void createSessionBuildsASignedVnpayUrlWithAmountTimes100AndGmtPlus7Dates() {
        String url = client.createSession(new SessionRequest("GD-2611-00001", 150_000L,
                "Thanh toán đơn hàng DH-2611-00001", Instant.parse("2026-11-17T03:15:00Z"), "203.0.113.7")).redirectUrl();

        assertThat(url).startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?");
        Map<String, String> p = query(url);
        assertThat(p).containsEntry("vnp_Version", "2.1.0").containsEntry("vnp_Command", "pay")
                .containsEntry("vnp_TmnCode", "TESTCODE").containsEntry("vnp_Amount", "15000000")
                .containsEntry("vnp_CurrCode", "VND").containsEntry("vnp_TxnRef", "GD-2611-00001")
                .containsEntry("vnp_OrderInfo", "Thanh toan don hang DH-2611-00001")
                .containsEntry("vnp_OrderType", "other").containsEntry("vnp_Locale", "vn")
                .containsEntry("vnp_ReturnUrl", "http://localhost:5173/checkout/result")
                .containsEntry("vnp_IpAddr", "203.0.113.7").containsEntry("vnp_CreateDate", "20261117100000")
                .containsEntry("vnp_ExpireDate", "20261117101500");
        assertThat(VnpayProtocol.verify(p, SECRET)).isTrue();
        assertThat(VnpayProtocol.verify(p, "OTHERKEY")).isFalse();
        assertThat(url).doesNotContain(SECRET);
    }

    @Test
    void createSessionFallsBackToLoopbackIpWhenClientIpIsMissing() {
        String url = client.createSession(new SessionRequest("GD-1", 1_000L, "x", NOW.plusSeconds(60), null))
                .redirectUrl();

        assertThat(query(url)).containsEntry("vnp_IpAddr", "127.0.0.1");
    }

    @Test
    void createSessionUsesTheTransactionCreatedAtAsVnpCreateDateInVietnamTime() {
        // 17:00 UTC ngày 30/11 = 00:00 ngày 01/12 giờ VN: vnp_CreateDate phải sang ngày mới, sang tháng mới (ADR-0159)
        Instant createdAt = Instant.parse("2026-11-30T17:00:00Z");
        Map<String, String> p = query(client.createSession(new SessionRequest("TT261100001", 180_000L, "x",
                createdAt.plusSeconds(15 * 60), "203.0.113.7", createdAt)).redirectUrl());

        assertThat(p).containsEntry("vnp_CreateDate", "20261201000000").containsEntry("vnp_ExpireDate", "20261201001500");
    }

    @Test
    void createSessionKeepsCreatedAtEvenWhenTheClockHasMovedOnBySeconds() {
        // created_at lấy trước khi ký; clock của client đã ở NOW: vnp_CreateDate theo created_at, không theo clock
        Instant createdAt = NOW.minusMillis(400);
        Map<String, String> p = query(client.createSession(new SessionRequest("TT1", 1_000L, "x",
                createdAt.plusSeconds(900), null, createdAt)).redirectUrl());

        assertThat(p).containsEntry("vnp_CreateDate", "20261117095959");
    }

    @Test
    void verifyCallbackRejectsAnotherMerchantsCallbackEvenWithAValidSignature() {
        Map<String, String> cb = new LinkedHashMap<>();
        cb.put("vnp_TmnCode", "OTHERSHOP");
        cb.put("vnp_TxnRef", "TT1");
        cb.put("vnp_Amount", "100000");
        cb.put("vnp_ResponseCode", "00");
        cb.put("vnp_SecureHash", VnpayProtocol.sign(cb, SECRET));

        assertThat(client.verifyCallback(cb)).isEmpty();
        cb.remove("vnp_TmnCode");
        cb.put("vnp_SecureHash", VnpayProtocol.sign(cb, SECRET));
        assertThat(client.verifyCallback(cb)).isEmpty();
    }

    @Test
    void verifyCallbackAcceptsOnlyGenuineSignatures() {
        Map<String, String> cb = new LinkedHashMap<>();
        cb.put("vnp_TmnCode", "TESTCODE");
        cb.put("vnp_TxnRef", "GD-2611-00001");
        cb.put("vnp_Amount", "15000000");
        cb.put("vnp_ResponseCode", "00");
        cb.put("vnp_TransactionStatus", "00");
        cb.put("vnp_TransactionNo", "14123456");
        cb.put("vnp_SecureHash", VnpayProtocol.sign(cb, SECRET));

        assertThat(client.verifyCallback(cb)).hasValueSatisfying(t -> {
            assertThat(t.amount()).isEqualTo(150_000L);
            assertThat(t.status()).isEqualTo(GatewayStatus.SUCCEEDED);
        });
        cb.put("vnp_ResponseCode", "24");
        assertThat(client.verifyCallback(cb)).isEmpty();
    }

    @Test
    void orderInfoIsReducedToAscii() {
        assertThat(VnpayGatewayClient.ascii("Thanh toán đơn hàng #DH-1 (Hạt)")).isEqualTo("Thanh toan don hang DH-1 Hat");
        assertThat(VnpayGatewayClient.ascii(null)).isEmpty();
    }
}
