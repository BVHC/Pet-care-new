package com.petcare.module.payment.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** payment-v1 #1 {@code PaymentSession}: giao dịch vừa tạo và địa chỉ chuyển khách sang cổng VNPay. */
@Schema(name = "PaymentSession")
public record PaymentSessionResponse(
        @Schema(description = "Mã giao dịch", example = "41") long transactionId,
        @Schema(description = "Mã tham chiếu gửi cổng (vnp_TxnRef)", example = "TT261100001") String code,
        @Schema(description = "Số tiền phải trả (đồng) = tiền hàng + phí vận chuyển", example = "180000") long amount,
        @Schema(description = "Địa chỉ trang thanh toán của cổng; giao diện chuyển khách tới đây",
                example = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_Amount=18000000&...")
        String redirectUrl,
        @Schema(description = "Hết hạn giao dịch (bây giờ + payment.txn_ttl_minutes)",
                example = "2026-11-28T03:15:00Z") Instant expiresAt) {
}
