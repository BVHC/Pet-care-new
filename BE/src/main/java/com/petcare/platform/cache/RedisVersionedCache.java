package com.petcare.platform.cache;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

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
 *   {@code breaker-seconds} giây. Không tăng được phiên bản sau một lần sửa (Redis lỗi hoặc breaker đang mở) thì bỏ qua
 *   cache trọn một TTL, để không bản cache cũ nào còn được trả.</li>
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
    private static final String HMAC = "HmacSHA256";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final MeterRegistry meters;
    private final Duration ttl;
    private final Duration breakerOpen;
    private final byte[] hmacKey;

    /** Redis lỗi: không gọi Redis tới thời điểm này. */
    private volatile Instant unavailableUntil = Instant.MIN;
    /** Một lần tăng phiên bản thất bại: không dùng bản cache nào tới thời điểm này. */
    private volatile Instant bypassUntil = Instant.MIN;

    public RedisVersionedCache(StringRedisTemplate redis, ObjectMapper mapper, Clock clock, MeterRegistry meters,
            CacheProperties properties, JwtProperties jwt) {
        this.redis = redis;
        this.mapper = mapper;
        this.clock = clock;
        this.meters = meters;
        this.ttl = properties.ttl();
        this.breakerOpen = Duration.ofSeconds(properties.breakerSeconds());
        this.hmacKey = hmacKey(properties.hmacSecret(), jwt.secret());
    }

    @Override
    public <T> T getOrLoad(String region, String key, List<String> versionKeys, TypeReference<T> type,
            Supplier<T> loader, Predicate<? super T> storeIf) {
        Instant now = Instant.now(clock);
        if (now.isBefore(bypassUntil) || now.isBefore(unavailableUntil)) {
            count(region, "bypass");
            return loader.get();
        }
        String entryKey = ENTRY_PREFIX + region + ":" + key;
        List<String> keys = new ArrayList<>(versionKeys.size() + 1);
        versionKeys.forEach(v -> keys.add(VERSION_PREFIX + v));
        keys.add(entryKey);
        List<String> values;
        try {
            values = redis.opsForValue().multiGet(keys);
            if (values == null || values.size() != keys.size()) {
                throw new IllegalStateException("MGET trả kết quả không đúng dạng");
            }
        } catch (RuntimeException ex) {
            trip(now, ex);
            count(region, "bypass");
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
        if (value != null && storeIf.test(value)) {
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

    /** Tăng phiên bản; thất bại thì bỏ qua cache trọn một TTL (bản cache cũ có thể còn trong Redis). */
    void bump(Set<String> versionKeys) {
        Instant now = Instant.now(clock);
        if (now.isBefore(unavailableUntil)) {
            bypassFor(now, "breaker đang mở");
            return;
        }
        try {
            for (String versionKey : versionKeys) {
                redis.opsForValue().increment(VERSION_PREFIX + versionKey);
            }
        } catch (RuntimeException ex) {
            trip(now, ex);
            bypassFor(now, ex.toString());
        }
    }

    private void bypassFor(Instant now, String reason) {
        bypassUntil = now.plus(ttl);
        log.warn("CACHE_BUMP_FAILED: không làm mới được phiên bản, bỏ qua cache {}s ({})", ttl.toSeconds(), reason);
    }

    private void store(Instant now, String entryKey, List<String> versions, Object value) {
        try {
            ObjectNode node = mapper.createObjectNode();
            ArrayNode v = node.putArray("v");
            versions.forEach(v::add);
            node.set("d", mapper.valueToTree(value));
            String json = mapper.writeValueAsString(node);
            redis.opsForValue().set(entryKey, sign(entryKey, json) + "." + json, ttl);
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
