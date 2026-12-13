package com.petcare.platform.cache;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.petcare.platform.security.JwtProperties;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import lombok.extern.slf4j.Slf4j;

/**
 * {@link VersionedCache} trên Redis (docs/adr/0173).
 *
 * <ul>
 *   <li><b>Đọc:</b> một lệnh {@code MGET} lấy phiên bản các nhóm và bản cache. Bản cache được dùng khi chữ ký HMAC đúng
 *   và vector phiên bản trong nó bằng vector hiện tại. Không thì nạp DB và lưu kèm vector đã đọc <b>trước</b> khi nạp:
 *   một lần sửa commit giữa lúc đọc phiên bản và lúc lưu làm bản vừa lưu lỗi thời ngay, nên không có race đọc cũ - ghi
 *   sau.</li>
 *   <li><b>Ký:</b> Redis không mật khẩu và mở cổng (D056), nên mỗi bản cache mang HMAC-SHA256 trên khóa + nội dung;
 *   bản giả hoặc bị chép sang khóa khác bị bỏ qua như miss.</li>
 *   <li><b>Lỗi:</b> fail-open như {@code RedisRateLimiter}: Redis lỗi / quá timeout thì đọc DB và bỏ qua Redis
 *   {@code breaker-seconds} giây. Không tăng được phiên bản của một nhóm sau một lần sửa (Redis lỗi hoặc breaker đang
 *   mở) thì bỏ qua các bản cache phụ thuộc <b>nhóm đó</b> trọn một TTL (docs/adr/0178), để không bản cache cũ nào còn
 *   được trả; bản cache của nhóm khác vẫn dùng.</li>
 *   <li><b>Metric chẩn đoán</b> (chỉ thêm, không đổi metric cũ): {@value #BYPASS} theo lý do bỏ qua, {@value #BUMPS} theo
 *   kết quả tăng phiên bản, {@value #REDIS} = thời gian mỗi lệnh Redis do chính luồng gọi chờ (gồm cả lúc luồng bị đói CPU
 *   hay JVM dừng vì GC), có bucket quanh timeout 300 ms.</li>
 * </ul>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.cache", name = "enabled", havingValue = "true")
public class RedisVersionedCache implements VersionedCache {

    static final String ENTRY_PREFIX = "pc:c:";
    static final String VERSION_PREFIX = "pc:v:";
    static final String REQUESTS = "petcare.cache.requests";
    static final String UNAVAILABLE = "petcare.cache.unavailable";
    /** Lượt bỏ qua cache, tag {@code reason}: {@code breaker} (breaker mở), {@code bump-failed} (sau bump lỗi), {@code error} (MGET lỗi). */
    static final String BYPASS = "petcare.cache.bypass";
    /** Mỗi nhóm phiên bản cần tăng, tag {@code outcome}: {@code ok}, {@code breaker-open} (không gửi), {@code error}. */
    static final String BUMPS = "petcare.cache.bumps";
    /** Thời gian một lệnh Redis của cache, tag {@code op} (mget, set, incr) và {@code outcome} (ok, timeout, error). */
    static final String REDIS = "petcare.cache.redis";
    private static final Duration[] REDIS_BUCKETS = Stream.of(1, 2, 5, 10, 25, 50, 100, 200, 300, 500, 1000, 2000)
            .map(Duration::ofMillis).toArray(Duration[]::new);
    private static final String HMAC = "HmacSHA256";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final MeterRegistry meters;
    private final Duration ttl;
    private final Duration breakerOpen;
    private final byte[] hmacKey;

    /** Số nhóm lỗi tối đa được nhớ riêng (docs/adr/0178); vượt thì bỏ qua mọi bản cache một TTL như trước. */
    static final int MAX_TRACKED_GROUPS = 10_000;
    /** Từ cỡ này trở lên, mỗi lần đánh dấu dọn các nhóm đã hết hạn trước. */
    private static final int CLEANUP_THRESHOLD = 1_024;

    /** Redis lỗi: không gọi Redis tới thời điểm này. */
    private volatile Instant unavailableUntil = Instant.MIN;
    /**
     * Nhóm phiên bản không tăng được → hạn bỏ qua (docs/adr/0178): bản cache phụ thuộc nhóm này có thể còn trong Redis
     * với phiên bản cũ, nên không dùng tới hết một TTL. Bản cache không phụ thuộc nhóm này không bị ảnh hưởng.
     */
    private final ConcurrentHashMap<String, Instant> failedGroups = new ConcurrentHashMap<>();
    /** Dự phòng khi quá {@link #maxTrackedGroups} nhóm lỗi: không dùng bản cache nào tới thời điểm này. */
    private volatile Instant bypassAllUntil = Instant.MIN;
    private final int maxTrackedGroups;

    @Autowired
    public RedisVersionedCache(StringRedisTemplate redis, ObjectMapper mapper, Clock clock, MeterRegistry meters,
            CacheProperties properties, JwtProperties jwt) {
        this(redis, mapper, clock, meters, properties, jwt, MAX_TRACKED_GROUPS);
    }

    /** Cho IT: trần số nhóm lỗi nhỏ để thử nhánh dự phòng. */
    RedisVersionedCache(StringRedisTemplate redis, ObjectMapper mapper, Clock clock, MeterRegistry meters,
            CacheProperties properties, JwtProperties jwt, int maxTrackedGroups) {
        this.redis = redis;
        this.mapper = mapper;
        this.clock = clock;
        this.meters = meters;
        this.ttl = properties.ttl();
        this.breakerOpen = Duration.ofSeconds(properties.breakerSeconds());
        this.hmacKey = hmacKey(properties.hmacSecret(), jwt.secret());
        this.maxTrackedGroups = maxTrackedGroups;
    }

    @Override
    public <T> T getOrLoad(String region, String key, List<String> versionKeys, TypeReference<T> type,
            Supplier<T> loader, Predicate<? super T> storeIf) {
        Instant now = Instant.now(clock);
        if (now.isBefore(unavailableUntil)) {
            bypass(region, "breaker");
            return loader.get();
        }
        if (bypassed(versionKeys, now)) {
            bypass(region, "bump-failed");
            return loader.get();
        }
        String entryKey = ENTRY_PREFIX + region + ":" + key;
        List<String> keys = new ArrayList<>(versionKeys.size() + 1);
        versionKeys.forEach(v -> keys.add(VERSION_PREFIX + v));
        keys.add(entryKey);
        List<String> values;
        Timer.Sample sample = Timer.start(meters);
        try {
            values = redis.opsForValue().multiGet(keys);
            sample.stop(redisTimer("mget", "ok"));
            if (values == null || values.size() != keys.size()) {
                throw new IllegalStateException("MGET trả kết quả không đúng dạng");
            }
        } catch (RuntimeException ex) {
            sample.stop(redisTimer("mget", outcome(ex)));
            trip(now, ex);
            bypass(region, "error");
            return loader.get();
        }
        List<String> versions = new ArrayList<>(versionKeys.size());
        for (int i = 0; i < versionKeys.size(); i++) {
            versions.add(values.get(i) == null ? "0" : values.get(i));
        }
        String raw = values.get(versionKeys.size());
        if (raw != null) {
            T hit = decode(region, entryKey, raw, versions, type);
            if (hit != null) {
                count(region, "hit");
                return hit;
            }
        }
        count(region, "miss");
        T value = loader.get();
        // Một nhóm hỏng tăng phiên bản trong lúc nạp: DB có thể đã đọc trước lần sửa đó, vector "versions" vẫn khớp
        // trong Redis, nên không lưu (docs/adr/0178).
        if (value != null && storeIf.test(value) && !bypassed(versionKeys, Instant.now(clock))) {
            store(now, entryKey, versions, value);
        }
        return value;
    }

    @Override
    public void bumpAfterCommit(String versionKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            bump(Set.of(versionKey));
            return;
        }
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            if (sync instanceof PendingBumps pending && pending.owner == this) {
                pending.keys.add(versionKey);
                return;
            }
        }
        PendingBumps pending = new PendingBumps(this);
        pending.keys.add(versionKey);
        TransactionSynchronizationManager.registerSynchronization(pending);
    }

    /**
     * Tăng phiên bản; nhóm nào không chắc đã tăng (lệnh lỗi / quá giờ, nhóm chưa kịp gửi, breaker đang mở) thì bỏ qua
     * bản cache phụ thuộc nhóm đó trọn một TTL (bản cache cũ có thể còn trong Redis), docs/adr/0178.
     */
    void bump(Set<String> versionKeys) {
        Instant now = Instant.now(clock);
        if (now.isBefore(unavailableUntil)) {
            meters.counter(BUMPS, "outcome", "breaker-open").increment(versionKeys.size());
            markFailed(versionKeys, now, "breaker đang mở");
            return;
        }
        List<String> pending = new ArrayList<>(versionKeys);
        int done = 0;
        Timer.Sample sample = Timer.start(meters);
        try {
            for (String versionKey : pending) {
                sample = Timer.start(meters);
                redis.opsForValue().increment(VERSION_PREFIX + versionKey);
                sample.stop(redisTimer("incr", "ok"));
                done++;
            }
            meters.counter(BUMPS, "outcome", "ok").increment(done);
        } catch (RuntimeException ex) {
            sample.stop(redisTimer("incr", outcome(ex)));
            meters.counter(BUMPS, "outcome", "ok").increment(done);
            meters.counter(BUMPS, "outcome", "error").increment(pending.size() - done);
            trip(now, ex);
            // Nhóm đã INCR xong thì bản cũ của nó đã hết hiệu lực; nhóm lỗi (có thể đã tăng nhưng quá giờ) và nhóm sau
            // nó thì chưa chắc.
            markFailed(pending.subList(done, pending.size()), now, ex.toString());
        }
    }

    /** Ghi nhớ các nhóm không tăng được tới {@code now + ttl}; quá {@link #maxTrackedGroups} nhóm thì bỏ qua mọi bản cache. */
    private void markFailed(Collection<String> groups, Instant now, String reason) {
        Instant until = now.plus(ttl);
        if (failedGroups.size() >= CLEANUP_THRESHOLD) {
            purgeExpired(now);
        }
        for (String group : groups) {
            failedGroups.merge(group, until, (a, b) -> a.isAfter(b) ? a : b);
        }
        if (failedGroups.size() > maxTrackedGroups) {
            purgeExpired(now);
        }
        if (failedGroups.size() > maxTrackedGroups) {
            bypassAllUntil = until;
            log.warn("CACHE_BUMP_FAILED: quá {} nhóm lỗi, bỏ qua mọi bản cache {}s ({})", maxTrackedGroups,
                    ttl.toSeconds(), reason);
            return;
        }
        log.warn("CACHE_BUMP_FAILED: không làm mới được phiên bản {}, bỏ qua bản cache của các nhóm này {}s ({})",
                groups, ttl.toSeconds(), reason);
    }

    /**
     * Xóa nhóm đã hết hạn. {@code remove(key, value)} chỉ xóa khi hạn chưa bị luồng khác gia hạn trong lúc duyệt, nên
     * không bao giờ quên một nhóm còn trong hạn.
     */
    private void purgeExpired(Instant now) {
        failedGroups.forEach((group, expiry) -> {
            if (!now.isBefore(expiry)) {
                failedGroups.remove(group, expiry);
            }
        });
    }

    /** Bản cache phụ thuộc một nhóm đang trong hạn bỏ qua (hoặc đang bỏ qua tất cả). */
    private boolean bypassed(List<String> versionKeys, Instant now) {
        if (now.isBefore(bypassAllUntil)) {
            return true;
        }
        if (failedGroups.isEmpty()) {
            return false;
        }
        for (String versionKey : versionKeys) {
            Instant until = failedGroups.get(versionKey);
            if (until != null && now.isBefore(until)) {
                return true;
            }
        }
        return false;
    }

    private void store(Instant now, String entryKey, List<String> versions, Object value) {
        try {
            ObjectNode node = mapper.createObjectNode();
            ArrayNode v = node.putArray("v");
            versions.forEach(v::add);
            node.set("d", mapper.valueToTree(value));
            String json = mapper.writeValueAsString(node);
            String signed = sign(entryKey, json) + "." + json;
            Timer.Sample sample = Timer.start(meters);
            try {
                redis.opsForValue().set(entryKey, signed, ttl);
                sample.stop(redisTimer("set", "ok"));
            } catch (RuntimeException ex) {
                sample.stop(redisTimer("set", outcome(ex)));
                throw ex;
            }
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            log.warn("CACHE_ENCODE_FAILED: {} ({})", entryKey, ex.toString());
        } catch (RuntimeException ex) {
            trip(now, ex);
        }
    }

    private <T> T decode(String region, String entryKey, String raw, List<String> versions, TypeReference<T> type) {
        int dot = raw.indexOf('.');
        if (dot <= 0) {
            log.warn("CACHE_SIGNATURE_INVALID: vùng {}", region);
            return null;
        }
        String json = raw.substring(dot + 1);
        byte[] expected = sign(entryKey, json).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, raw.substring(0, dot).getBytes(StandardCharsets.US_ASCII))) {
            log.warn("CACHE_SIGNATURE_INVALID: vùng {}", region);
            return null;
        }
        try {
            JsonNode node = mapper.readTree(json);
            JsonNode v = node.get("v");
            if (v == null || !v.isArray() || v.size() != versions.size()) {
                return null;
            }
            for (int i = 0; i < versions.size(); i++) {
                if (!versions.get(i).equals(v.get(i).asText())) {
                    return null;
                }
            }
            return mapper.readerFor(mapper.getTypeFactory().constructType(type)).readValue(node.get("d"));
        } catch (java.io.IOException | IllegalArgumentException ex) {
            log.warn("CACHE_DECODE_FAILED: vùng {} ({})", region, ex.toString());
            return null;
        }
    }

    private String sign(String entryKey, String json) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(hmacKey, HMAC));
            mac.update(entryKey.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(json.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không tạo được HMAC", ex);
        }
    }

    private void trip(Instant now, RuntimeException ex) {
        unavailableUntil = now.plus(breakerOpen);
        meters.counter(UNAVAILABLE).increment();
        log.warn("CACHE_UNAVAILABLE: bỏ qua Redis {}s, đọc thẳng DB ({})", breakerOpen.toSeconds(), ex.toString());
    }

    private void count(String region, String result) {
        meters.counter(REQUESTS, "region", region, "result", result).increment();
    }

    /** Vẫn đếm {@code result=bypass} như cũ (dashboard, collect_metrics.py), thêm một counter tách theo lý do. */
    private void bypass(String region, String reason) {
        count(region, "bypass");
        meters.counter(BYPASS, "region", region, "reason", reason).increment();
    }

    private Timer redisTimer(String op, String outcome) {
        return Timer.builder(REDIS).tags("op", op, "outcome", outcome).serviceLevelObjectives(REDIS_BUCKETS)
                .register(meters);
    }

    /** {@code timeout} khi chuỗi nguyên nhân có lỗi hết giờ (Lettuce {@code RedisCommandTimeoutException}, Spring {@code QueryTimeoutException}). */
    static String outcome(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String name = t.getClass().getSimpleName();
            if (name.contains("Timeout")) {
                return "timeout";
            }
        }
        return "error";
    }

    /** Khóa ký riêng; không có thì dẫn xuất từ {@code jwt.secret} để không dùng chung khóa với JWT. */
    private static byte[] hmacKey(String cacheSecret, String jwtSecret) {
        if (cacheSecret != null && !cacheSecret.isBlank()) {
            return cacheSecret.getBytes(StandardCharsets.UTF_8);
        }
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), HMAC));
            return mac.doFinal("petcare-cache-v1".getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không tạo được khóa ký cache", ex);
        }
    }

    /** Các nhóm cần tăng phiên bản khi transaction hiện tại commit; một bản cho mỗi transaction. */
    private static final class PendingBumps implements TransactionSynchronization {
        private final RedisVersionedCache owner;
        private final Set<String> keys = new LinkedHashSet<>();

        PendingBumps(RedisVersionedCache owner) {
            this.owner = owner;
        }

        @Override
        public void afterCommit() {
            owner.bump(keys);
        }
    }
}
