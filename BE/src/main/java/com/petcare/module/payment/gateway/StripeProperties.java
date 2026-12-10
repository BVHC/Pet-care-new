package com.petcare.module.payment.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.payment.stripe")
public record StripeProperties(String secretKey, String webhookSecret, String publishableKey,
        @DefaultValue("vnd") String currency, String successUrl, String cancelUrl,
        @DefaultValue("true") boolean sandboxOnly) {

    @Override
    public String toString() {
        return "StripeProperties[secretKey=<masked>, webhookSecret=<masked>, currency=" + currency
                + ", sandboxOnly=" + sandboxOnly + "]";
    }
}
