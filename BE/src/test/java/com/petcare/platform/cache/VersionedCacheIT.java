package com.petcare.platform.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.fasterxml.jackson.core.type.TypeReference;
import com.petcare.platform.config.RedisClientConfig;
import com.petcare.platform.security.JwtProperties;
import com.petcare.support.MutableClock;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * {@link RedisVersionedCache} trên Redis 7 thật, không cần Spring context (docs/adr/0173): G3 không race đọc cũ - ghi sau,
 * G4 rollback không làm mới, G6 bản cache giả bị bỏ qua, G7 Redis chết vẫn trả dữ liệu, G8 làm mới thất bại thì bỏ qua
 * cache trọn TTL — chỉ các bản cache phụ thuộc nhóm lỗi (docs/adr/0178); bump lỡ được gửi lại ở lượt đọc sau
 * (docs/adr/0179). Một lệnh MGET thành công kích lượt gửi lại, nên test đọc nhóm bị đánh dấu <b>trước</b> nhóm khỏe.
 */
@Testcontainers
class VersionedCacheIT {

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    private static final Instant T0 = Instant.parse("2113-02-01T03:00:00Z");
    private static final TypeReference<String> TEXT = new TypeReference<>() {
    };
    private static final List<String> GROUP = List.of("it-group");

    private final MutableClock clock = new MutableClock(T0);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private LettuceConnectionFactory factory;
    private StringRedisTemplate redis;
    private RedisVersionedCache cache;

    @BeforeEach
    void setUp() {
        factory = connect(REDIS.getHost(), REDIS.getMappedPort(6379));
        redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
        redis.execute((org.springframework.data.redis.core.RedisCallback<Object>) c -> {
            c.serverCommands().flushDb();
            return null;
        });
        cache = newCache(redis);
    }

    @AfterEach
    void tearDown() {
        factory.destroy();
    }

    @Test
    void secondReadIsAHitAndDoesNotCallTheLoader() {
        AtomicInteger loads = new AtomicInteger();

        String first = cache.getOrLoad("it", "k", GROUP, TEXT, () -> "v" + loads.incrementAndGet());
        String second = cache.getOrLoad("it", "k", GROUP, TEXT, () -> "v" + loads.incrementAndGet());

        assertThat(first).isEqualTo("v1");
        assertThat(second).isEqualTo("v1");
        assertThat(loads).hasValue(1);
        assertThat(redis.getExpire("pc:c:it:k")).isBetween(170L, 180L);
        assertThat(meters.counter(RedisVersionedCache.REQUESTS, "region", "it", "result", "hit").count()).isEqualTo(1);
        assertThat(redisCalls("mget", "ok")).isEqualTo(2);
        assertThat(redisCalls("set", "ok")).isEqualTo(1);
    }

    @Test
    void bumpOutsideATransactionInvalidatesAtOnce() {
        cache.getOrLoad("it", "k", GROUP, TEXT, () -> "old");

        cache.bumpAfterCommit("it-group");

        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "new")).isEqualTo("new");
        assertThat(redis.opsForValue().get("pc:v:it-group")).isEqualTo("1");
        assertThat(redis.getExpire("pc:v:it-group")).as("khóa phiên bản không có TTL").isEqualTo(-1L);
    }

    @Test
    void valueLoadedBeforeACommitIsNeverServedAfterIt() {
        // G3: request A đọc phiên bản, đọc DB (bản cũ); B sửa + commit + tăng phiên bản; A lưu bản cũ muộn.
        String loaded = cache.getOrLoad("it", "k", GROUP, TEXT, () -> {
            cache.bumpAfterCommit("it-group");
            return "stale";
        });
        assertThat(loaded).isEqualTo("stale");

        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "fresh")).isEqualTo("fresh");
    }

    @Test
    void commitBumpsOnceAndRollbackDoesNotBump() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            cache.bumpAfterCommit("it-group");
            cache.bumpAfterCommit("it-group");
            assertThat(redis.hasKey("pc:v:it-group")).as("chưa commit thì chưa tăng").isFalse();
            TransactionSynchronizationUtils.triggerAfterCommit();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        assertThat(redis.opsForValue().get("pc:v:it-group")).isEqualTo("1");

        TransactionSynchronizationManager.initSynchronization();
        try {
            cache.bumpAfterCommit("it-group");
            // rollback: afterCommit không chạy
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        assertThat(redis.opsForValue().get("pc:v:it-group")).isEqualTo("1");
    }

    @Test
    void tamperedEntryIsIgnoredAndOverwritten() {
        cache.getOrLoad("it", "k", GROUP, TEXT, () -> "genuine");
        String stored = redis.opsForValue().get("pc:c:it:k");
        String json = stored.substring(stored.indexOf('.') + 1);
        redis.opsForValue().set("pc:c:it:k", stored.substring(0, stored.indexOf('.')) + "."
                + json.replace("genuine", "forged!"));

        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "reloaded")).isEqualTo("reloaded");
        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "again")).isEqualTo("reloaded");
    }

    @Test
    void entryCopiedToAnotherKeyIsIgnored() {
        cache.getOrLoad("it", "a", GROUP, TEXT, () -> "value-of-a");
        redis.opsForValue().set("pc:c:it:b", redis.opsForValue().get("pc:c:it:a"));

        assertThat(cache.getOrLoad("it", "b", GROUP, TEXT, () -> "value-of-b")).isEqualTo("value-of-b");
    }

    @Test
    void entrySignedWithAnotherKeyIsIgnored() {
        RedisVersionedCache other = new RedisVersionedCache(redis, Jackson2ObjectMapperBuilder.json().build(), clock,
                meters, new CacheProperties(true, Duration.ofMinutes(3), 30, 3, "x".repeat(40)), jwt());
        other.getOrLoad("it", "k", GROUP, TEXT, () -> "foreign");

        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "mine")).isEqualTo("mine");
    }

    @Test
    void notStoredWhenThePredicateRejects() {
        cache.getOrLoad("it", "empty", GROUP, TEXT, () -> "", value -> !value.isEmpty());

        assertThat(redis.hasKey("pc:c:it:empty")).isFalse();
    }

    @Test
    void loaderExceptionPropagatesAndNothingIsStored() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> cache.getOrLoad("it", "boom", GROUP, TEXT, () -> {
            throw new IllegalStateException("404");
        })).hasMessage("404");

        assertThat(redis.hasKey("pc:c:it:boom")).isFalse();
    }

    @Test
    void failedBumpBypassesTheCacheForOneTtl() {
        cache.getOrLoad("it", "k", GROUP, TEXT, () -> "old");
        // INCR lỗi (giá trị không phải số) trong khi Redis vẫn sống: bản "old" còn trong Redis
        redis.opsForValue().set("pc:v:it-group", "not-a-number");
        String stored = redis.opsForValue().get("pc:c:it:k");

        cache.bumpAfterCommit("it-group");
        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "error").count()).isEqualTo(1);
        assertThat(redisCalls("incr", "error")).isEqualTo(1);

        redis.opsForValue().set("pc:c:it:k", stored);
        clock.advance(Duration.ofSeconds(60)); // breaker (30 s) đã đóng, vẫn trong TTL 3 phút
        AtomicInteger loads = new AtomicInteger();
        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "db-" + loads.incrementAndGet())).isEqualTo("db-1");
        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "db-" + loads.incrementAndGet())).isEqualTo("db-2");
        assertThat(bypassed("bump-failed")).as("breaker đã đóng: lý do là bump lỗi").isEqualTo(2);
        assertThat(bypassed("breaker")).isZero();

        clock.advance(Duration.ofMinutes(3));
        redis.opsForValue().set("pc:v:it-group", "7");
        cache.getOrLoad("it", "k", GROUP, TEXT, () -> "db-" + loads.incrementAndGet());
        assertThat(cache.getOrLoad("it", "k", GROUP, TEXT, () -> "db-" + loads.incrementAndGet())).isEqualTo("db-3");
    }

    // ------------------------------------------------- bỏ qua theo từng nhóm khi bump lỗi (docs/adr/0178)

    @Test
    void failedBumpOnlyBypassesEntriesOfThatGroup() {
        cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-old");
        cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-cached");

        lostBump("grp-a");
        clock.advance(Duration.ofSeconds(60)); // breaker đã đóng, vẫn trong TTL

        assertThat(cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-db"))
                .as("phiên bản grp-a vẫn khớp bản cũ: chỉ việc bỏ qua chặn được nó").isEqualTo("a-db");
        assertThat(cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-db"))
                .as("nhóm khác vẫn dùng cache").isEqualTo("b-cached");
        assertThat(hits()).isEqualTo(1);
        assertThat(bypassed("bump-failed")).isEqualTo(1);
    }

    @Test
    void entryWithSeveralGroupsIsBypassedWhenAnyFails() {
        List<String> both = List.of("grp-a", "grp-b");
        cache.getOrLoad("it", "k", both, TEXT, () -> "old");

        lostBump("grp-b");
        clock.advance(Duration.ofSeconds(60));

        assertThat(cache.getOrLoad("it", "k", both, TEXT, () -> "db")).isEqualTo("db");
        assertThat(bypassed("bump-failed")).isEqualTo(1);
    }

    @Test
    void bumpWhileBreakerOpenMarksOnlyItsGroups() {
        cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-old");
        cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-old");
        cache.getOrLoad("it", "c", List.of("grp-c"), TEXT, () -> "c-cached");

        lostBump("grp-a"); // mở breaker
        cache.bumpAfterCommit("grp-b"); // breaker đang mở: không gửi INCR
        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "breaker-open").count()).isEqualTo(1);
        assertThat(redis.hasKey("pc:v:grp-b")).isFalse();
        clock.advance(Duration.ofSeconds(60));

        assertThat(cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-db")).isEqualTo("a-db");
        assertThat(cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-db")).isEqualTo("b-db");
        assertThat(cache.getOrLoad("it", "c", List.of("grp-c"), TEXT, () -> "c-db")).isEqualTo("c-cached");
        assertThat(bypassed("bump-failed")).isEqualTo(2);
    }

    @Test
    void partialBumpMarksOnlyUnconfirmedGroups() {
        cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-old");
        cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-old");
        redis.opsForValue().set("pc:v:grp-b", "not-a-number");

        TransactionSynchronizationManager.initSynchronization();
        try {
            cache.bumpAfterCommit("grp-a"); // INCR thành công
            cache.bumpAfterCommit("grp-b"); // INCR lỗi
            TransactionSynchronizationUtils.triggerAfterCommit();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        redis.delete("pc:v:grp-b"); // phiên bản grp-b quay về khớp bản cũ
        clock.advance(Duration.ofSeconds(60));

        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "ok").count()).isEqualTo(1);
        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "error").count()).isEqualTo(1);
        assertThat(cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-db")).isEqualTo("b-db");
        assertThat(cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-new")).isEqualTo("a-new");
        assertThat(cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-again"))
                .as("grp-a đã tăng: không bị bỏ qua, lưu và trúng lại").isEqualTo("a-new");
        assertThat(bypassed("bump-failed")).as("chỉ grp-b").isEqualTo(1);
    }

    @Test
    void entryLoadedAcrossAFailedBumpIsNotStored() {
        String loaded = cache.getOrLoad("it", "k", List.of("grp-a"), TEXT, () -> {
            lostBump("grp-a"); // lần sửa commit trong lúc request này đang đọc DB
            return "maybe-stale";
        });

        assertThat(loaded).isEqualTo("maybe-stale");
        assertThat(redis.hasKey("pc:c:it:k")).as("phiên bản vẫn khớp nên không được lưu").isFalse();
    }

    @Test
    void tooManyFailedGroupsFallsBackToBypassingEverything() {
        RedisVersionedCache small = newCache(redis, 3);
        small.getOrLoad("it", "x", List.of("grp-x"), TEXT, () -> "x-cached");

        lostBump(small, "g1");
        small.bumpAfterCommit("g2");
        small.bumpAfterCommit("g3");
        small.bumpAfterCommit("g4"); // nhóm thứ 4 > trần 3
        clock.advance(Duration.ofSeconds(60));

        assertThat(small.getOrLoad("it", "x", List.of("grp-x"), TEXT, () -> "x-db"))
                .as("quá trần: bỏ qua mọi bản cache như trước ADR-0178").isEqualTo("x-db");
        clock.advance(Duration.ofMinutes(3));
        assertThat(small.getOrLoad("it", "x", List.of("grp-x"), TEXT, () -> "x-db-2"))
                .as("hết một TTL thì dùng cache lại").isEqualTo("x-cached");
    }

    @Test
    void expiredGroupsAreCleanedBeforeTheLimit() {
        RedisVersionedCache small = newCache(redis, 3);
        small.getOrLoad("it", "f", List.of("grp-f"), TEXT, () -> "f-cached");

        lostBump(small, "g1");
        small.bumpAfterCommit("g2");
        small.bumpAfterCommit("g3");
        clock.advance(Duration.ofMinutes(4)); // g1–g3 hết hạn
        lostBump(small, "g4");
        small.bumpAfterCommit("g5");
        clock.advance(Duration.ofSeconds(60));

        assertThat(small.getOrLoad("it", "k5", List.of("g5"), TEXT, () -> "g5-db")).isEqualTo("g5-db");
        assertThat(small.getOrLoad("it", "f", List.of("grp-f"), TEXT, () -> "f-db"))
                .as("nhóm hết hạn được dọn, không chạm trần").isEqualTo("f-cached");
        assertThat(bypassed("bump-failed")).isEqualTo(1);
    }

    @Test
    void lostBumpIsReplayedOnTheNextReadAndTheOldEntryStaysInvalid() {
        cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-old");
        cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-cached");
        lostBump("grp-a"); // phiên bản grp-a vẫn khớp bản "a-old"
        clock.advance(Duration.ofSeconds(60));

        assertThat(cache.getOrLoad("it", "b", List.of("grp-b"), TEXT, () -> "b-db")).isEqualTo("b-cached");
        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "replayed").count()).isEqualTo(1);
        assertThat(redis.opsForValue().get("pc:v:grp-a")).as("INCR đã gửi lại").isEqualTo("1");
        assertThat(cache.marked("grp-a")).isFalse();

        assertThat(cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-db"))
                .as("hết dấu nhưng bản cũ mang phiên bản cũ: không được trả").isEqualTo("a-db");
        assertThat(cache.getOrLoad("it", "a", List.of("grp-a"), TEXT, () -> "a-db-2"))
                .as("bản mới được lưu và dùng lại trước khi hết TTL").isEqualTo("a-db");
        assertThat(bypassed("bump-failed")).isZero();
    }

    @Test
    void redisDownServesFromTheLoaderQuickly() {
        LettuceConnectionFactory dead = connect("127.0.0.1", 1);
        try {
            StringRedisTemplate deadTemplate = new StringRedisTemplate(dead);
            deadTemplate.afterPropertiesSet();
            RedisVersionedCache down = newCache(deadTemplate);

            long start = System.nanoTime();
            String value = down.getOrLoad("it", "k", GROUP, TEXT, () -> "from-db");
            String again = down.getOrLoad("it", "k", GROUP, TEXT, () -> "from-db-2");
            down.bumpAfterCommit("it-group");

            assertThat(value).isEqualTo("from-db");
            assertThat(again).as("breaker mở: không chờ Redis lần nữa").isEqualTo("from-db-2");
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
            assertThat(meters.counter(RedisVersionedCache.UNAVAILABLE).count()).isGreaterThanOrEqualTo(1);
            assertThat(bypassed("error")).as("lần đầu: MGET lỗi").isEqualTo(1);
            assertThat(bypassed("breaker")).as("lần hai: breaker mở, không gọi Redis").isEqualTo(1);
            assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "breaker-open").count()).isEqualTo(1);
            assertThat(meters.counter(RedisVersionedCache.REQUESTS, "region", "it", "result", "bypass").count())
                    .as("counter cũ vẫn đếm mọi lượt bỏ qua").isEqualTo(2);
        } finally {
            dead.destroy();
        }
    }

    @Test
    void timeoutAnywhereInTheCauseChainIsReportedAsTimeout() {
        RuntimeException timeout = new org.springframework.dao.QueryTimeoutException("Redis command timed out",
                new io.lettuce.core.RedisCommandTimeoutException("Command timed out after 300 millisecond(s)"));
        assertThat(RedisVersionedCache.outcome(timeout)).isEqualTo("timeout");
        assertThat(RedisVersionedCache.outcome(new IllegalStateException("x"))).isEqualTo("error");
    }

    // ---------------------------------------------------------------- helpers

    private double bypassed(String reason) {
        return meters.counter(RedisVersionedCache.BYPASS, "region", "it", "reason", reason).count();
    }

    private long redisCalls(String op, String outcome) {
        io.micrometer.core.instrument.Timer timer = meters.find(RedisVersionedCache.REDIS)
                .tags("op", op, "outcome", outcome).timer();
        return timer == null ? 0 : timer.count();
    }

    private double hits() {
        return meters.counter(RedisVersionedCache.REQUESTS, "region", "it", "result", "hit").count();
    }

    /** Một lần tăng phiên bản thất bại mà Redis vẫn giữ phiên bản cũ: bản cache cũ của nhóm vẫn khớp vector. */
    private void lostBump(String group) {
        lostBump(cache, group);
    }

    private void lostBump(RedisVersionedCache target, String group) {
        String key = "pc:v:" + group;
        String before = redis.opsForValue().get(key);
        redis.opsForValue().set(key, "not-a-number");
        target.bumpAfterCommit(group);
        if (before == null) {
            redis.delete(key);
        } else {
            redis.opsForValue().set(key, before);
        }
    }

    private RedisVersionedCache newCache(StringRedisTemplate template) {
        return new RedisVersionedCache(template, Jackson2ObjectMapperBuilder.json().build(), clock, meters,
                new CacheProperties(true, Duration.ofMinutes(3), 30, 3, ""), jwt());
    }

    private RedisVersionedCache newCache(StringRedisTemplate template, int maxTrackedGroups) {
        return new RedisVersionedCache(template, Jackson2ObjectMapperBuilder.json().build(), clock, meters,
                new CacheProperties(true, Duration.ofMinutes(3), 30, 3, ""), jwt(), maxTrackedGroups);
    }

    private static JwtProperties jwt() {
        return new JwtProperties("versioned-cache-it-secret-at-least-32-bytes!!");
    }

    /** Như cấu hình thật: timeout 300 ms và Lettuce từ chối lệnh khi mất kết nối ({@link RedisClientConfig}). */
    static LettuceConnectionFactory connect(String host, int port) {
        ClientOptions.Builder options = ClientOptions.builder()
                .socketOptions(SocketOptions.builder().connectTimeout(Duration.ofMillis(300)).build());
        RedisClientConfig.rejectWhileDisconnected().customize(options);
        LettuceClientConfiguration client = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(300))
                .clientOptions(options.build())
                .build();
        LettuceConnectionFactory factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port),
                client);
        factory.afterPropertiesSet();
        factory.start();
        return factory;
    }
}
