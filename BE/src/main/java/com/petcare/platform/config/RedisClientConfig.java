package com.petcare.platform.config;

import org.springframework.boot.autoconfigure.data.redis.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.lettuce.core.ClientOptions;

/**
 * Tùy chọn client Lettuce dùng chung cho cache (docs/adr/0173) và bộ giới hạn tần suất (docs/adr/0100).
 *
 * <p>Mất kết nối Redis thì Lettuce <b>từ chối lệnh ngay</b> ({@code REJECT_COMMANDS}) thay vì mặc định xếp lệnh chờ kết
 * nối lại tới hết timeout 300 ms (docs/adr/0179): Redis tắt hiện ra là lỗi kết nối, mở breaker ngay, còn timeout chỉ còn
 * nghĩa "Redis / BE chậm". Boot gọi customizer này sau khi đã đặt {@code connect-timeout} và timeout lệnh, nên giữ nguyên
 * các giá trị đó.
 */
@Configuration(proxyBeanMethods = false)
public class RedisClientConfig {

    @Bean
    LettuceClientOptionsBuilderCustomizer rejectCommandsWhileDisconnected() {
        return rejectWhileDisconnected();
    }

    /** Dùng lại ở IT dựng {@code LettuceConnectionFactory} bằng tay. */
    public static LettuceClientOptionsBuilderCustomizer rejectWhileDisconnected() {
        return builder -> builder.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
    }
}
