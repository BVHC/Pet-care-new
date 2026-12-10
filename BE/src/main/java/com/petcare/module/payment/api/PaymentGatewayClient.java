package com.petcare.module.payment.api;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Owner: payment (TG) · BE-2. Caller: payment (UC63, IPN). Cổng thanh toán trung lập (BR-TG-11):
 * hệ thống chỉ làm việc với cổng qua interface này; mọi tham số riêng của cổng (VNPay…) được ánh xạ về dạng chung ở lớp
 * tích hợp. Khóa bí mật và địa chỉ cổng ở biến môi trường, không bao giờ đi qua interface (BR-TG-07).
 * <p>
 * Khai báo ở T55c (docs/adr/0117, docs/06 §6b hàng 8). Bản cài từ task 127: {@code VnpayGatewayClient} ({@code
 * PAYMENT_GATEWAY=VNPAY}) và {@code FakeGatewayClient} (mặc định {@code FAKE}, không gọi mạng), đúng một bean theo cấu
 * hình. Hoàn tiền đã bỏ (ADR-0156); truy vấn giao dịch ({@code querydr}) và báo cáo đối soát bỏ cùng ST14 (docs/adr/0162):
 * kết quả thanh toán chỉ tin từ callback / IPN.
 */
public interface PaymentGatewayClient {

    /** Trạng thái giao dịch phía cổng. {@code PENDING}: cổng chưa có kết quả (giao dịch giữ {@code PENDING}). */
    enum GatewayStatus { SUCCEEDED, FAILED, PENDING }

    /** {@code txnCode} = {@code payment_transactions.code} (mã tham chiếu gửi cổng); {@code amount} tính bằng đồng. */
    record SessionRequest(String txnCode, long amount, String orderInfo, Instant expiresAt, String clientIp,
            Instant createdAt, Long transactionId) {

        public SessionRequest(String txnCode, long amount, String orderInfo, Instant expiresAt, String clientIp,
                Instant createdAt) {
            this(txnCode, amount, orderInfo, expiresAt, clientIp, createdAt, null);
        }

        /**
         * {@code createdAt} = {@code payment_transactions.created_at}: VNPay nhận nó làm {@code vnp_CreateDate}, để
         * giao dịch và phiên cổng có cùng mốc thời gian (ADR-0159). Bản 5 tham số để trống: cổng dùng "bây giờ" theo {@code Clock}.
         */
        public SessionRequest(String txnCode, long amount, String orderInfo, Instant expiresAt, String clientIp) {
            this(txnCode, amount, orderInfo, expiresAt, clientIp, null);
        }
    }

    record PaymentSession(String redirectUrl, Instant expiresAt) {
        public PaymentSession(String redirectUrl) {
            this(redirectUrl, null);
        }
    }

    /** Giao dịch như cổng báo qua callback / IPN. */
    record GatewayTransaction(String txnCode, String gatewayTxnId, long amount, GatewayStatus status) {}

    /** Tạo phiên thanh toán, trả địa chỉ chuyển hướng (BR-TG-06, Giao dịch#1). */
    PaymentSession createSession(SessionRequest request);

    /**
     * Xác thực chữ ký callback (BR-TG-07) và đọc kết quả. Chữ ký sai thì {@link Optional#empty()}; bên gọi trả 400 và
     * không ghi gì ngoài log. {@code parameters} là các tham số thô của callback.
     */
    Optional<GatewayTransaction> verifyCallback(Map<String, String> parameters);
}
