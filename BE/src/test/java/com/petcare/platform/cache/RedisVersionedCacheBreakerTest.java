package com.petcare.platform.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.stubbing.Answer;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import com.fasterxml.jackson.core.type.TypeReference;
import com.petcare.platform.security.JwtProperties;
import com.petcare.support.MutableClock;

import io.lettuce.core.RedisCommandTimeoutException;
import io.lettuce.core.RedisException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * Breaker của {@link RedisVersionedCache} chỉ mở khi Redis hỏng thật, và bump lỡ được gửi lại (docs/adr/0179). Redis
 * giả bằng Mockito để điều khiển từng lệnh timeout / lỗi; hành vi trên Redis thật: {@code VersionedCacheIT},
 * {@code RedisStallIT}.
 */
@ExtendWith(OutputCaptureExtension.class)
class RedisVersionedCacheBreakerTest {

    private static final Instant T0 = Instant.parse("2113-02-01T03:00:00Z");
    private static final TypeReference<String> TEXT = new TypeReference<>() {
    };
    /** Mọi khóa đều chưa có: phiên bản 0, miss. */
    private static final Answer<List<String>> MISSES = inv -> {
        Collection<?> keys = inv.getArgument(0);
        return Arrays.asList(new String[keys.size()]);
    };

    private final MutableClock clock = new MutableClock(T0);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private RedisVersionedCache cache;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        doReturn(ops).when(redis).opsForValue();
        doAnswer(MISSES).when(ops).multiGet(anyCollection());
        cache = new RedisVersionedCache(redis, Jackson2ObjectMapperBuilder.json().build(), clock, meters,
                new CacheProperties(true, Duration.ofMinutes(3), 30, 3, ""),
                new JwtProperties("redis-versioned-cache-breaker-test-secret-32b!"));
    }

    // ------------------------------------------------------------------ timeout không mở breaker

    @Test
    void mgetTimeoutDoesNotOpenBreaker() {
        doThrow(timeout()).doAnswer(MISSES).when(ops).multiGet(anyCollection());

        assertThat(read("g")).isEqualTo("db");
        assertThat(read("g")).isEqualTo("db");

        assertThat(bypassed("timeout")).isEqualTo(1);
        assertThat(bypassed("breaker")).isZero();
        verify(ops, times(2)).multiGet(anyCollection());
        assertThat(unavailable()).isZero();
    }

    @Test
    void timeoutsWithASuccessBetweenNeverOpen() {
        doThrow(timeout()).doAnswer(MISSES).doThrow(timeout()).doAnswer(MISSES).when(ops).multiGet(anyCollection());

        read("g"); // T0: timeout, bắt đầu chuỗi
        clock.advance(Duration.ofSeconds(1));
        read("g"); // thành công: xóa chuỗi
        clock.advance(Duration.ofSeconds(4));
        read("g"); // timeout 5 s sau timeout đầu, nhưng có lệnh thành công xen giữa
        read("g");

        assertThat(unavailable()).isZero();
        verify(ops, times(4)).multiGet(anyCollection());
    }

    @Test
    void firstTimeoutAfterLongIdleDoesNotOpen() {
        doAnswer(MISSES).doThrow(timeout()).doAnswer(MISSES).when(ops).multiGet(anyCollection());

        read("g");
        clock.advance(Duration.ofMinutes(10)); // không ai gọi Redis
        read("g"); // một lần dừng GC
        read("g");

        assertThat(unavailable()).isZero();
        verify(ops, times(3)).multiGet(anyCollection());
    }

    @Test
    void noSuccessForStallWindowOpensBreaker(CapturedOutput output) {
        doThrow(timeout()).when(ops).multiGet(anyCollection());

        read("g"); // T0
        clock.advance(Duration.ofMillis(2_900));
        read("g");
        assertThat(unavailable()).as("2,9 s < 3 s").isZero();
        assertThat(output).doesNotContain("CACHE_STALLED");

        clock.advance(Duration.ofMillis(100));
        read("g"); // T0 + 3 s
        assertThat(unavailable()).isEqualTo(1);
        assertThat(output).contains("CACHE_STALLED");
        assertThat(bypassed("timeout")).isEqualTo(3);

        read("g");
        assertThat(bypassed("breaker")).isEqualTo(1);
        verify(ops, times(3)).multiGet(anyCollection());

        clock.advance(Duration.ofSeconds(30)); // breaker đóng
        read("g");
        assertThat(unavailable()).as("chuỗi tính lại từ đầu sau khi breaker đóng").isEqualTo(1);
        verify(ops, times(4)).multiGet(anyCollection());
    }

    @ParameterizedTest
    @ValueSource(strings = {"connection-refused", "rejected-while-disconnected"})
    void connectionErrorOpensAtOnce(String kind, CapturedOutput output) {
        doThrow(error(kind)).when(ops).multiGet(anyCollection());

        assertThat(read("g")).isEqualTo("db");
        assertThat(read("g")).isEqualTo("db");

        assertThat(bypassed("error")).isEqualTo(1);
        assertThat(bypassed("breaker")).isEqualTo(1);
        assertThat(unavailable()).isEqualTo(1);
        verify(ops, times(1)).multiGet(anyCollection());
        assertThat(output).contains("CACHE_UNAVAILABLE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"timeout", "connection-refused"})
    void setFailureNeverOpensBreaker(String kind) {
        doThrow(error(kind)).when(ops).set(anyString(), anyString(), any(Duration.class));

        assertThat(read("g")).isEqualTo("db");
        clock.advance(Duration.ofSeconds(5));
        assertThat(read("g")).isEqualTo("db");
        clock.advance(Duration.ofSeconds(5));
        assertThat(read("g")).isEqualTo("db");

        assertThat(unavailable()).isZero();
        verify(ops, times(3)).multiGet(anyCollection());
        assertThat(meters.find(RedisVersionedCache.REDIS).tags("op", "set", "outcome", kind.equals("timeout")
                ? "timeout" : "error").timer().count()).isEqualTo(3);
    }

    // ------------------------------------------------------------------ bump lỗi, xóa dấu, gửi lại

    @Test
    void incrTimeoutMarksGroupWithoutOpening() {
        doThrow(timeout()).when(ops).increment("pc:v:g1");

        cache.bumpAfterCommit("g1");

        assertThat(read("g1")).isEqualTo("db");
        assertThat(bypassed("bump-failed")).isEqualTo(1);
        assertThat(read("g2")).isEqualTo("db");
        verify(ops, times(1)).multiGet(anyCollection()); // chỉ g2; g1 bị bỏ qua trước MGET
        assertThat(cache.marked("g1")).as("gửi lại cũng timeout: dấu còn").isTrue();
        assertThat(unavailable()).isZero();
        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "error").count()).isEqualTo(1);
    }

    @Test
    void laterSuccessfulIncrClearsMark() {
        doThrow(timeout()).doReturn(1L).when(ops).increment("pc:v:g1");

        cache.bumpAfterCommit("g1");
        assertThat(cache.marked("g1")).isTrue();
        cache.bumpAfterCommit("g1");

        assertThat(cache.marked("g1")).isFalse();
        read("g1");
        assertThat(bypassed("bump-failed")).isZero();
    }

    @Test
    void replayClearsMarkOnlyAfterIncr() {
        AtomicBoolean markedDuringIncr = new AtomicBoolean();
        doThrow(timeout()).doAnswer(inv -> {
            markedDuringIncr.set(cache.marked("g1"));
            return 2L;
        }).when(ops).increment("pc:v:g1");
        cache.bumpAfterCommit("g1");

        read("g2");

        InOrder order = inOrder(ops);
        order.verify(ops).multiGet(anyCollection());
        order.verify(ops).increment("pc:v:g1");
        assertThat(markedDuringIncr).as("dấu còn trong lúc INCR").isTrue();
        assertThat(cache.marked("g1")).isFalse();
        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "replayed").count()).isEqualTo(1);
    }

    @Test
    void replayFailureKeepsRemainingMarks() {
        AtomicInteger calls = new AtomicInteger();
        doAnswer(inv -> {
            int n = calls.incrementAndGet();
            if (n <= 3 || n == 5) { // 3 bump đầu và INCR thứ hai của lượt gửi lại
                throw timeout();
            }
            return 1L;
        }).when(ops).increment(anyString());
        cache.bumpAfterCommit("g1");
        cache.bumpAfterCommit("g2");
        cache.bumpAfterCommit("g3");

        read("other");

        assertThat(calls).as("dừng ở lỗi đầu tiên").hasValue(5);
        long stillMarked = Set.of("g1", "g2", "g3").stream().filter(cache::marked).count();
        assertThat(stillMarked).isEqualTo(2);
        assertThat(meters.counter(RedisVersionedCache.BUMPS, "outcome", "replayed").count()).isEqualTo(1);
        assertThat(unavailable()).isZero();
    }

    @Test
    void markRenewedDuringReplayIsKept() {
        AtomicInteger calls = new AtomicInteger();
        doAnswer(inv -> {
            int n = calls.incrementAndGet();
            if (n == 2) { // INCR gửi lại: một lần sửa khác commit và bump của nó lỗi, cùng thời điểm đồng hồ
                cache.bumpAfterCommit("g1");
                return 1L;
            }
            throw timeout();
        }).when(ops).increment("pc:v:g1");
        cache.bumpAfterCommit("g1");

        read("other");

        assertThat(calls).hasValue(3);
        assertThat(cache.marked("g1")).as("dấu mới đặt sau lúc chụp không bị xóa").isTrue();
    }

    @Test
    void replayIsBoundedAndThrottled() {
        List<String> groups = IntStream.rangeClosed(1, 20).mapToObj(i -> "g" + i).toList();
        doThrow(timeout()).when(ops).increment(anyString());
        groups.forEach(cache::bumpAfterCommit);
        clearInvocations(ops);
        doReturn(1L).when(ops).increment(anyString());

        read("other");
        verify(ops, times(RedisVersionedCache.REPLAY_BATCH)).increment(anyString());
        read("other");
        verify(ops, times(16)).increment(anyString()); // cùng giây: không gửi thêm

        clock.advance(RedisVersionedCache.REPLAY_INTERVAL);
        read("other");
        verify(ops, times(20)).increment(anyString());
        assertThat(groups.stream().noneMatch(cache::marked)).isTrue();
    }

    @Test
    void onlyOneThreadReplays() throws Exception {
        doThrow(timeout()).when(ops).increment(anyString());
        cache.bumpAfterCommit("g1");
        cache.bumpAfterCommit("g2");
        clearInvocations(ops);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger replays = new AtomicInteger();
        doAnswer(inv -> {
            if (replays.incrementAndGet() == 1) {
                entered.countDown();
                release.await(5, TimeUnit.SECONDS);
            }
            return 1L;
        }).when(ops).increment(anyString());

        Thread first = new Thread(() -> read("a"));
        first.start();
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
        clock.advance(RedisVersionedCache.REPLAY_INTERVAL); // hết hạn chờ: chỉ cờ một luồng còn chặn
        read("b");
        release.countDown();
        first.join(5_000);

        assertThat(replays).as("mỗi nhóm gửi lại đúng một lần").hasValue(2);
        assertThat(cache.marked("g1") || cache.marked("g2")).isFalse();
    }

    @Test
    void bumpDoesNotReplayOtherGroups() {
        doThrow(timeout()).when(ops).increment("pc:v:g1");
        cache.bumpAfterCommit("g1");
        clearInvocations(ops);

        cache.bumpAfterCommit("g2");

        verify(ops).increment("pc:v:g2");
        verify(ops, never()).increment("pc:v:g1");
        assertThat(cache.marked("g1")).isTrue();
    }

    // ------------------------------------------------------------------ helpers

    private String read(String group) {
        return cache.getOrLoad("it", "k-" + group, List.of(group), TEXT, () -> "db");
    }

    private double bypassed(String reason) {
        return meters.counter(RedisVersionedCache.BYPASS, "region", "it", "reason", reason).count();
    }

    private double unavailable() {
        return meters.counter(RedisVersionedCache.UNAVAILABLE).count();
    }

    /** Như Lettuce + Spring khi lệnh quá {@code spring.data.redis.timeout}. */
    private static RuntimeException timeout() {
        return new QueryTimeoutException("Redis command timed out",
                new RedisCommandTimeoutException("Command timed out after 300 millisecond(s)"));
    }

    private static RuntimeException error(String kind) {
        return switch (kind) {
            case "timeout" -> timeout();
            case "connection-refused" -> new RedisConnectionFailureException("Unable to connect to Redis");
            case "rejected-while-disconnected" -> new RedisSystemException("Unknown redis exception",
                    new RedisException("Currently not connected. Commands are rejected."));
            default -> throw new IllegalArgumentException(kind);
        };
    }
}
