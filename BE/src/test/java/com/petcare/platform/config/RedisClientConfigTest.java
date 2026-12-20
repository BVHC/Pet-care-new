package com.petcare.platform.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import io.lettuce.core.ClientOptions;

/**
 * {@link RedisClientConfig} trên auto-configuration thật của Boot (docs/adr/0179): Lettuce từ chối lệnh khi mất kết nối,
 * và customizer không xóa {@code connect-timeout} / timeout lệnh mà Boot đã đặt. Không cần Redis đang chạy.
 */
class RedisClientConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RedisAutoConfiguration.class))
            .withPropertyValues("spring.data.redis.host=127.0.0.1", "spring.data.redis.port=1",
                    "spring.data.redis.timeout=300ms", "spring.data.redis.connect-timeout=300ms");

    @Test
    void rejectsCommandsWhileDisconnectedAndKeepsBootTimeouts() {
        runner.withUserConfiguration(RedisClientConfig.class).run(context -> {
            LettuceClientConfiguration client = context.getBean(LettuceConnectionFactory.class).getClientConfiguration();
            ClientOptions options = client.getClientOptions().orElseThrow();

            assertThat(options.getDisconnectedBehavior()).isEqualTo(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
            assertThat(options.getSocketOptions().getConnectTimeout()).isEqualTo(Duration.ofMillis(300));
            assertThat(client.getCommandTimeout()).isEqualTo(Duration.ofMillis(300));
        });
    }

    @Test
    void withoutTheConfigLettuceQueuesCommandsWhileDisconnected() {
        runner.run(context -> {
            ClientOptions options = context.getBean(LettuceConnectionFactory.class).getClientConfiguration()
                    .getClientOptions().orElseThrow();

            assertThat(options.getDisconnectedBehavior()).as("mặc định: xếp hàng chờ tới timeout")
                    .isEqualTo(ClientOptions.DisconnectedBehavior.DEFAULT);
        });
    }
}
