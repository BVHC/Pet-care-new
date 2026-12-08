package com.petcare.module.payment.gateway;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.payment.vietqr} (docs/adr/0175): cấu hình tài khoản ngân hàng nhận VietQR và khóa xác thực webhook SePay.
 * Không lưu khóa trong CSDL, log hay audit. Trống thì tính năng VietQR chưa cấu hình (VNPay và COD vẫn chạy bình thường).
 */
@ConfigurationProperties("app.payment.vietqr")
public record VietQrProperties(String bankBin, String bankName, String accountNo, String accountName, String template,
        String sepayApiKey) {

    public boolean isConfigured() {
        return hasText(bankBin) && hasText(accountNo);
    }

    public String effectiveTemplate() {
        return hasText(template) ? template.strip() : "compact2";
    }

    public String effectiveBankName() {
        return hasText(bankName) ? bankName.strip() : (hasText(bankBin) ? bankBin.strip() : "");
    }

    public String buildQrImageUrl(long amount, String transferContent) {
        StringBuilder url = new StringBuilder("https://img.vietqr.io/image/")
                .append(bankBin.strip()).append('-').append(accountNo.strip()).append('-')
                .append(effectiveTemplate()).append(".png?amount=").append(amount)
                .append("&addInfo=").append(encode(transferContent));
        if (hasText(accountName)) {
            url.append("&accountName=").append(encode(accountName.strip()));
        }
        return url.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public String toString() {
        return "VietQrProperties[bankBin=" + bankBin + ", bankName=" + bankName + ", accountNo=" + accountNo
                + ", accountName=" + accountName + ", template=" + template + ", sepayApiKey="
                + (hasText(sepayApiKey) ? "<masked>" : "<unset>") + "]";
    }
}

