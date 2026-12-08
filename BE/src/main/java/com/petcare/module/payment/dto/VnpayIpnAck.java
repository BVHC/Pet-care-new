package com.petcare.module.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * payment-v1 #3: phản hồi IPN theo định dạng VNPay ({@code {"RspCode":"00","Message":"Confirm Success"}}), không bọc
 * {@code ApiResponse}: VNPay đọc đúng hai khóa này và gọi lại khi không nhận được {@code 00} / {@code 02}
 * (docs/adr/0159).
 */
@Schema(name = "VnpayIpnAck")
public record VnpayIpnAck(
        @JsonProperty("RspCode") @Schema(description = "Mã xác nhận gửi VNPay: 00 đã ghi nhận, 01 không thấy giao dịch, "
                + "02 đã xử lý trước đó, 04 sai số tiền, 97 sai chữ ký, 99 lỗi khác (VNPay gọi lại)", example = "00")
        String rspCode,
        @JsonProperty("Message") @Schema(description = "Mô tả ngắn", example = "Confirm Success") String message) {

    public static final VnpayIpnAck CONFIRMED = new VnpayIpnAck("00", "Confirm Success");
    public static final VnpayIpnAck ORDER_NOT_FOUND = new VnpayIpnAck("01", "Order not found");
    public static final VnpayIpnAck ALREADY_CONFIRMED = new VnpayIpnAck("02", "Order already confirmed");
    public static final VnpayIpnAck INVALID_AMOUNT = new VnpayIpnAck("04", "Invalid amount");
    public static final VnpayIpnAck INVALID_SIGNATURE = new VnpayIpnAck("97", "Invalid signature");
    public static final VnpayIpnAck UNKNOWN_ERROR = new VnpayIpnAck("99", "Unknown error");
}
