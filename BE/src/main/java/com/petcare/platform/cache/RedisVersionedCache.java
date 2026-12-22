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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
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
 *   <li><b>Lỗi:</b> fail-open: lệnh Redis lỗi thì request đó đọc DB. Breaker (bỏ qua Redis {@code breaker-seconds} giây)
 *   chỉ mở khi Redis hỏng thật (docs/adr/0179): lỗi không phải timeout (kết nối bị từ chối, mất kết nối — Lettuce từ chối
 *   lệnh ngay, {@code RedisClientConfig}) thì mở ngay; quá timeout thì chỉ mở khi các lệnh liên tục quá timeout
 *   {@code stall-seconds} giây mà không lệnh nào thành công. Một lệnh chậm vì BE thiếu CPU / dừng GC không tắt cache.
 *   Lưu bản cache ({@code SET}) lỗi không bao giờ mở breaker.</li>
 *   <li><b>Bump lỗi:</b> không tăng được phiên bản của một nhóm sau một lần sửa (Redis lỗi hoặc breaker đang mở) thì bỏ
 *   qua các bản cache phụ thuộc <b>nhóm đó</b> (docs/adr/0178), để không bản cache cũ nào còn được trả; bản cache của nhóm
 *   khác vẫn dùng. Dấu được xóa khi một {@code INCR} của nhóm bắt đầu sau lúc đánh dấu thành công (bump sau, hoặc lượt
 *   gửi lại trên đường đọc khi Redis trả lời lại, docs/adr/0179), muộn nhất sau một TTL.</li>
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
    /**
     * Lượt bỏ qua cache, tag {@code reason}: {@code breaker} (breaker mở), {@code bump-failed} (sau bump lỗi),
     * {@code timeout} (MGET quá timeout, breaker không mở), {@code error} (MGET lỗi khác, breaker mở).
     */
    static final String BYPASS = "petcare.cache.bypass";
    /**
     * Mỗi nhóm phiên bản cần tăng, tag {@code outcome}: {@code ok}, {@code breaker-open} (không gửi), {@code error},
     * {@code replayed} (gửi lại thành công một bump đã lỡ, docs/adr/0179).
     */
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
    private final Duration stallWindow;
    private final byte[] hmacKey;

    /** Số nhóm lỗi tối đa được nhớ riêng (docs/adr/0178); vượt thì bỏ qua mọi bản cache một TTL như trước. */
    static final int MAX_TRACKED_GROUPS = 10_000;
    /** Từ cỡ này trở lên, mỗi lần đánh dấu dọn các nhóm đã hết hạn trước. */
    private static final int CLEANUP_THRESHOLD = 1_024;
    /** Số nhóm tối đa một lượt gửi lại bump (docs/adr/0179). */
    static final int REPLAY_BATCH = 16;
    /** Khoảng cách tối thiểu giữa hai lượt gửi lại bump. */
    static final Duration REPLAY_INTERVAL = Duration.ofSeconds(1);

    /** Redis hỏng: không gọi Redis tới thời điểm này. */
    private volatile Instant unavailableUntil = Instant.MIN;
    /**
     * Lúc quá timeout đầu tiên kể từ lần thành công gần nhất; {@code null} = lệnh gần nhất thành công (docs/adr/0179).
     * Đo từ lần timeout chứ không từ lần thành công cuối, để một lần dừng GC sau một quãng không ai gọi Redis không mở
     * breaker.
     */
    private final AtomicReference<Instant> timeoutStreakStart = new AtomicReference<>();
    /**
     * Nhóm phiên bản không tăng được → dấu bỏ qua (docs/adr/0178): bản cache phụ thuộc nhóm này có thể còn trong Redis
     * với phiên bản cũ, nên không dùng tới hết hạn của dấu. Mỗi lần đánh dấu tạo một {@link Mark} mới, nên
     * {@code remove(nhóm, dấu đã chụp)} không bao giờ xóa một dấu được đặt sau lúc chụp (docs/adr/0179).
     */
    private final ConcurrentHashMap<String, Mark> failedGroups = new ConcurrentHashMap<>();
    /** Chỉ một luồng gửi lại bump cùng lúc. */
    private final AtomicBoolean replaying = new AtomicBoolean();
    private volatile Instant nextReplayAt = Instant.MIN;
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
        this.stallWindow = Duration.ofSeconds(properties.stallSeconds());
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
            String outcome = outcome(ex);
            sample.stop(redisTimer("mget", outcome));
            failed(ex, outcome);
            bypass(region, outcome);
            return loader.get();
        }
        succeeded();
        replayFailedBumps();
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
            store(entryKey, versions, value);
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
     * bản cache phụ thuộc nhóm đó tới hết một TTL (bản cache cũ có thể còn trong Redis), docs/adr/0178. Nhóm tăng được
     * thì xóa dấu đã có từ trước lệnh này (docs/adr/0179).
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
                Mark mark = failedGroups.get(versionKey); // chụp trước INCR
                sample = Timer.start(meters);
                redis.opsForValue().increment(VERSION_PREFIX + versionKey);
                sample.stop(redisTimer("incr", "ok"));
                succeeded();
                unmark(versionKey, mark);
                done++;
            }
            meters.counter(BUMPS, "outcome", "ok").increment(done);
        } catch (RuntimeException ex) {
            String outcome = outcome(ex);
            sample.stop(redisTimer("incr", outcome));
            meters.counter(BUMPS, "outcome", "ok").increment(done);
            meters.counter(BUMPS, "outcome", "error").increment(pending.size() - done);
            // Nhóm đã INCR xong thì bản cũ của nó đã hết hiệu lực; nhóm lỗi (có thể đã tăng nhưng quá giờ) và nhóm sau
            // nó thì chưa chắc.
            markFailed(pending.subList(done, pending.size()), now, ex.toString());
            failed(ex, outcome);
        }
    }

    /**
     * Gửi lại bump đã lỡ sau một lệnh MGET thành công (docs/adr/0179): trên đường đọc, ngoài transaction; tối đa
     * {@link #REPLAY_BATCH} nhóm, một lượt mỗi {@link #REPLAY_INTERVAL}, một luồng; dừng ở lỗi đầu tiên. Dấu chụp trước
     * INCR và chỉ bị xóa nếu vẫn là dấu đó: lần sửa đánh dấu lại nhóm trong lúc gửi thì dấu mới còn nguyên.
     */
    private void replayFailedBumps() {
        if (failedGroups.isEmpty()) {
            return;
        }
        Instant now = Instant.now(clock);
        if (now.isBefore(nextReplayAt) || !replaying.compareAndSet(false, true)) {
            return;
        }
        try {
            nextReplayAt = now.plus(REPLAY_INTERVAL);
            int sent = 0;
            for (Map.Entry<String, Mark> entry : failedGroups.entrySet()) {
                if (sent >= REPLAY_BATCH) {
                    return;
                }
                Mark mark = entry.getValue();
                if (!now.isBefore(mark.until)) {
                    failedGroups.remove(entry.getKey(), mark); // hết hạn: không còn chặn gì
                    continue;
                }
                Timer.Sample sample = Timer.start(meters);
                try {
                    redis.opsForValue().increment(VERSION_PREFIX + entry.getKey());
                    sample.stop(redisTimer("incr", "ok"));
                } catch (RuntimeException ex) {
                    String outcome = outcome(ex);
                    sample.stop(redisTimer("incr", outcome));
                    failed(ex, outcome);
                    return;
                }
                succeeded();
                unmark(entry.getKey(), mark);
                meters.counter(BUMPS, "outcome", "replayed").increment();
                sent++;
            }
        } finally {
            replaying.set(false);
        }
    }

    /** Xóa dấu đã chụp trước một INCR thành công; dấu đặt sau lúc chụp (đối tượng khác) được giữ. */
    private void unmark(String group, Mark mark) {
        if (mark != null) {
            failedGroups.remove(group, mark);
        }
    }

    /** Cho test: nhóm đang có dấu bỏ qua. */
    boolean marked(String group) {
        return failedGroups.containsKey(group);
    }

    /** Ghi nhớ các nhóm không tăng được tới {@code now + ttl}; quá {@link #maxTrackedGroups} nhóm thì bỏ qua mọi bản cache. */
    private void markFailed(Collection<String> groups, Instant now, String reason) {
        Instant until = now.plus(ttl);
        if (failedGroups.size() >= CLEANUP_THRESHOLD) {
            purgeExpired(now);
        }
        for (String group : groups) {
            // Luôn là đối tượng mới, kể cả khi hạn không đổi: dấu đã chụp trước đó không còn khớp (docs/adr/0179).
            failedGroups.compute(group, (k, old) -> new Mark(old != null && old.until.isAfter(until) ? old.until : until));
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
        failedGroups.forEach((group, mark) -> {
            if (!now.isBefore(mark.until)) {
                failedGroups.remove(group, mark);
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
            Mark mark = failedGroups.get(versionKey);
            if (mark != null && now.isBefore(mark.until)) {
                return true;
            }
        }
        return false;
    }

    /** Lưu bản cache. Lỗi (kể cả timeout) chỉ được đo, không mở breaker, không vào chuỗi timeout (docs/adr/0179). */
    private void store(String entryKey, List<String> versions, Object value) {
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
                succeeded();
            } catch (RuntimeException ex) {
                sample.stop(redisTimer("set", outcome(ex)));
            }
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            log.warn("CACHE_ENCODE_FAILED: {} ({})", entryKey, ex.toString());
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

    /** Một lệnh Redis thành công: Redis còn trả lời, xóa chuỗi timeout (chỉ ghi khi đang có chuỗi). */
    private void succeeded() {
        if (timeoutStreakStart.get() != null) {
            timeoutStreakStart.set(null);
        }
    }

    /**
     * Một lệnh Redis lỗi (docs/adr/0179). Lỗi không phải timeout: Redis không với tới được, mở breaker ngay. Timeout: chỉ
     * mở khi chuỗi timeout không xen lệnh thành công nào đã dài ít nhất {@link #stallWindow}; CAS bảo đảm một lệnh thành
     * công xen vào giữa thì không mở, và chỉ một luồng mở.
     */
    private void failed(RuntimeException ex, String outcome) {
        Instant now = Instant.now(clock);
        if (!"timeout".equals(outcome)) {
            open(now);
            log.warn("CACHE_UNAVAILABLE: bỏ qua Redis {}s, đọc thẳng DB ({})", breakerOpen.toSeconds(), ex.toString());
            return;
        }
        Instant start = timeoutStreakStart.get();
        if (start == null) {
            timeoutStreakStart.compareAndSet(null, now);
            return;
        }
        if (now.isBefore(start.plus(stallWindow)) || !timeoutStreakStart.compareAndSet(start, null)) {
            return;
        }
        open(now);
        log.warn("CACHE_STALLED: Redis không trả lời lệnh nào trong {}s, bỏ qua Redis {}s, đọc thẳng DB ({})",
                Duration.between(start, now).toSeconds(), breakerOpen.toSeconds(), ex.toString());
    }

    /** Mở breaker; chuỗi timeout bắt đầu lại sau khi breaker đóng. */
    private void open(Instant now) {
        unavailableUntil = now.plus(breakerOpen);
        timeoutStreakStart.set(null);
        meters.counter(UNAVAILABLE).increment();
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

    /** Dấu bỏ qua của một nhóm; so sánh theo đối tượng (không override {@code equals}). */
    private static final class Mark {
        private final Instant until;

        Mark(Instant until) {
            this.until = until;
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
