package com.petcare.module.payment.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StripePropertiesTest {

    @Test
    void masksBothSecrets() {
        var properties = new StripeProperties("private-test-key", "private-webhook-secret", null,
                "vnd", null, null, true);

        assertThat(properties.toString()).contains("secretKey=<masked>", "webhookSecret=<masked>")
                .doesNotContain(properties.secretKey(), properties.webhookSecret());
    }
}
