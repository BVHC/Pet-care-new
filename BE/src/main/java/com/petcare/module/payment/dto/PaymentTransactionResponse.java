package com.petcare.module.payment.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * payment-v1 #2 {@code PaymentTransaction}: trạng thái giao dịch cho trang kết quả. Không trả mã giao dịch phía cổng,
 * địa chỉ chuyển hướng hay tham số thô của cổng.
 */
@Schema(name = "PaymentTransaction")
public record PaymentTransactionResponse(
        @Schema(description = "Mã giao dịch", example = "41") long transactionId,
        @Schema(description = "Đơn hàng online của giao dịch", example = "12") long onlineOrderId,
        @Schema(description = "Trạng thái giao dịch (FSM #15)", example = "SUCCEEDED") PaymentTransactionStatus status,
        @Schema(description = "Số tiền (đồng)", example = "180000") long amount,
        @Schema(description = "Hết hạn giao dịch", example = "2026-11-28T03:15:00Z") Instant expiresAt,
        @Schema(description = "Thời điểm thanh toán thành công", example = "2026-11-28T03:05:12Z", nullable = true)
        Instant paidAt,
        @Schema(description = "Lý do thất bại", example = "AMOUNT_MISMATCH", nullable = true) String failureReason,
        @Schema(description = "Thông tin chuyển khoản VietQR (chỉ có với giao dịch VIETQR)", nullable = true)
        VietQrInfo vietQr) {

    public PaymentTransactionResponse(long transactionId, long onlineOrderId, PaymentTransactionStatus status,
            long amount, Instant expiresAt, Instant paidAt, String failureReason) {
        this(transactionId, onlineOrderId, status, amount, expiresAt, paidAt, failureReason, null);
    }

    @Schema(name = "VietQrInfo")
    public record VietQrInfo(
            @Schema(description = "URL ảnh QR VietQR QuickLink") String qrImageUrl,
            @Schema(description = "Mã BIN ngân hàng nhận", example = "970422") String bankBin,
            @Schema(description = "Tên ngân hàng", example = "MB Bank") String bankName,
            @Schema(description = "Số tài khoản nhận") String accountNo,
            @Schema(description = "Tên chủ tài khoản nhận") String accountName,
            @Schema(description = "Nội dung chuyển khoản bắt buộc", example = "TT261200001") String transferContent) {
    }
}
