package com.petcare.module.payment.job;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * {@code app.jobs.payment-txn-expiry} — ST11 (docs/adr/0161). Tham số vận hành, không phải [CFG] (hạn giao dịch là [CFG]
 * {@code payment.txn_ttl_minutes}, đã chụp vào {@code expires_at}). Sai giá trị thì app dừng lúc khởi động.
 *
 * @param cron       cron 6 trường giờ Việt Nam; {@code "-"} tắt
 * @param batchSize  số giao dịch đọc một lần
 * @param timeBudget thời gian tối đa một lượt
 * @param grace      chờ thêm sau {@code expires_at} trước khi đóng, để IPN của khách vừa trả ở ngân hàng kịp tới (P1);
 *                   {@code 0} = đóng ngay khi quá hạn
 */
@Validated
@ConfigurationProperties("app.jobs.payment-txn-expiry")
public record PaymentTransactionExpiryProperties(
        @NotBlank String cron,
        @Positive int batchSize,
        @NotNull @DurationMin(millis = 1) Duration timeBudget,
        @NotNull Duration grace) {
}
