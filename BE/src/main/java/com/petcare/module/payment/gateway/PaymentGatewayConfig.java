package com.petcare.module.payment.gateway;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Nạp {@link PaymentProperties} và {@link VietQrProperties}; bean {@code PaymentGatewayClient} chọn theo {@code app.payment.gateway}. */
@Configuration
@EnableConfigurationProperties({PaymentProperties.class, VietQrProperties.class, StripeProperties.class})
public class PaymentGatewayConfig {
}
