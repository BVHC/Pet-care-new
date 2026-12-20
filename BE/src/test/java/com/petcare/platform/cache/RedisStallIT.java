package com.petcare.platform.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.fasterxml.jackson.core.type.TypeReference;
import com.petcare.platform.security.JwtProperties;
import com.petcare.support.MutableClock;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * Breaker của {@link RedisVersionedCache} trên Redis 7 thật (docs/adr/0179): Redis treo ({@code docker pause}, mọi lệnh
 * quá timeout 300 ms thật) chỉ mở breaker sau {@code stall-seconds}; Redis tắt mở ngay nhờ Lettuce từ chối lệnh khi mất
 * kết nối ({@code RedisClientConfig}). Mỗi test một container riêng vì test tạm dừng / tắt nó.
 */
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class RedisStallIT {

    @Container
    private final GenericContainer<?> redisContainer =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    private static final Instant T0 = Instant.parse("2113-02-01T05:00:00Z");
    private static final TypeReference<String> TEXT = new TypeReference<>() {
    };
    private static final List<String> GROUP = List.of("stall-group");

    private final MutableClock clock = new MutableClock(T0);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private LettuceConnectionFactory factory;
    private RedisVersionedCache cache;
    private boolean paused;

    @BeforeEach
    void setUp() {
        factory = VersionedCacheIT.connect(redisContainer.getHost(), redisContainer.getMappedPort(6379));
        StringRedisTemplate redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
        cache = new RedisVersionedCache(redis, Jackson2ObjectMapperBuilder.json().build(), clock, meters,
                new CacheProperties(true, Duration.ofMinutes(3), 30, 3, ""),
                new JwtProperties("redis-stall-it-secret-at-least-32-bytes-long!!"));
    }

    @AfterEach
    void tearDown() {
        if (paused) {
            unpause();
        }
        factory.destroy();
    }

    @Test
    void pausedRedisOpensBreakerOnlyAfterStallWindow(CapturedOutput output) {
        assertThat(read("cached")).isEqualTo("cached");

        pause();
        assertThat(read("db-1")).isEqualTo("db-1");
        assertThat(redisCalls("mget", "timeout")).as("timeout 300 ms thật").isEqualTo(1);
        assertThat(unavailable()).as("một timeout không mở breaker").isZero();

        clock.advance(Duration.ofSeconds(3));
        assertThat(read("db-2")).isEqualTo("db-2");
        assertThat(unavailable()).as("3 s không lệnh nào thành công").isEqualTo(1);
        assertThat(output).contains("CACHE_STALLED");

        long start = System.nanoTime();
        assertThat(read("db-3")).isEqualTo("db-3");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as("breaker mở: không chờ Redis")
                .isLessThan(Duration.ofMillis(100));
        assertThat(bypassed("breaker")).isEqualTo(1);

        unpause();
        clock.advance(Duration.ofSeconds(30));
        assertThat(read("db-4")).as("Redis trả lời lại: dùng cache").isEqualTo("cached");
    }

    @Test
    void pausedThenResumedNeverOpens() {
        read("cached");

        pause();
        read("db"); // T0: timeout
        unpause();
        assertThat(read("db")).as("lệnh thành công xóa chuỗi timeout").isEqualTo("cached");
        clock.advance(Duration.ofSeconds(5));
        pause();
        read("db"); // timeout 5 s sau timeout đầu

        assertThat(redisCalls("mget", "timeout")).isEqualTo(2);
        assertThat(unavailable()).isZero();
    }

    @Test
    void stoppedRedisRejectsCommandsAndOpensBreakerAtOnce(CapturedOutput output) {
        read("cached");

        redisContainer.getDockerClient().stopContainerCmd(redisContainer.getContainerId()).exec();
        long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        while (unavailable() == 0 && System.nanoTime() < deadline) {
            assertThat(read("db")).isEqualTo("db");
        }

        assertThat(unavailable()).as("lỗi kết nối mở breaker, đồng hồ không chạy").isEqualTo(1);
        assertThat(redisCalls("mget", "error")).isEqualTo(1);
        assertThat(output).contains("CACHE_UNAVAILABLE");
        long start = System.nanoTime();
        assertThat(read("db-2")).isEqualTo("db-2");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(100));
        assertThat(bypassed("breaker")).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    private String read(String fromDb) {
        return cache.getOrLoad("it", "k", GROUP, TEXT, () -> fromDb);
    }

    private void pause() {
        redisContainer.getDockerClient().pauseContainerCmd(redisContainer.getContainerId()).exec();
        paused = true;
    }

    private void unpause() {
        redisContainer.getDockerClient().unpauseContainerCmd(redisContainer.getContainerId()).exec();
        paused = false;
    }

    private double unavailable() {
        return meters.counter(RedisVersionedCache.UNAVAILABLE).count();
    }

    private double bypassed(String reason) {
        return meters.counter(RedisVersionedCache.BYPASS, "region", "it", "reason", reason).count();
    }

    private long redisCalls(String op, String outcome) {
        Timer timer = meters.find(RedisVersionedCache.REDIS).tags("op", op, "outcome", outcome).timer();
        return timer == null ? 0 : timer.count();
    }
}
