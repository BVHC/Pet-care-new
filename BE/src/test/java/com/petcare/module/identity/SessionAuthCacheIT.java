package com.petcare.module.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.identity.api.Role;
import com.petcare.module.identity.entity.Account;
import com.petcare.module.identity.entity.StaffProfile;
import com.petcare.module.identity.repository.AccountRepository;
import com.petcare.module.identity.service.SessionService;
import com.petcare.module.identity.service.SessionService.OpenedSession;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;
import com.petcare.support.MutableClock;

import jakarta.persistence.EntityManager;

/**
 * Cache tra phiên trên Redis thật (docs/adr/0173, G5 / G6 / G4): mọi thay đổi làm phiên mất hiệu lực hay đổi quyền —
 * đăng xuất, hủy mọi phiên, khóa, đổi vai trò, refresh — có hiệu lực ngay ở request kế tiếp dù phiên đã nằm trong cache;
 * rollback không làm mới; bản cache bị sửa tay trong Redis không được tin. Era tương lai 2113 (testing-notes).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, SessionAuthCacheIT.TestBeans.class})
@TestPropertySource(properties = "app.cache.enabled=true")
class SessionAuthCacheIT {

    private static final Instant T0 = Instant.parse("2113-01-05T02:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> redisContainer() {
            return new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
        }

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(T0);
        }

        @Bean
        ProbeController sessionCacheProbe(BranchScope scope) {
            return new ProbeController(scope);
        }
    }

    /** Trả principal mà filter dựng từ phiên (đã qua cache). */
    @RestController
    static class ProbeController {
        private final BranchScope scope;

        ProbeController(BranchScope scope) {
            this.scope = scope;
        }

        @GetMapping("/api/test/session-cache/whoami")
        Map<String, Object> whoami() {
            SecurityPrincipal principal = scope.current();
            Map<String, Object> body = new HashMap<>();
            body.put("accountId", principal.accountId());
            body.put("role", principal.role());
            body.put("branchId", principal.branchId());
            return body;
        }
    }

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private SessionService sessions;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private MutableClock clock;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;
    private long branch;
    private long vet;

    @BeforeEach
    void setUp() {
        clock.set(T0);
        tx = new TransactionTemplate(transactionManager);
        redis.execute((RedisCallback<Object>) (RedisConnection connection) -> {
            connection.serverCommands().flushDb();
            return null;
        });
        branch = jdbc.queryForObject("""
                INSERT INTO branches (name, address, phone, latitude, longitude, status)
                VALUES (?, 'Địa chỉ', '0280000000', 10.762622, 106.660172, 'ACTIVE') RETURNING id
                """, Long.class, "SessionCacheIT " + UUID.randomUUID());
        vet = jdbc.queryForObject("""
                INSERT INTO accounts (email, phone, password_hash, role, status)
                VALUES (?, '0900000000', 'hash', 'VET', 'ACTIVE') RETURNING id
                """, Long.class, "session-cache-it-" + UUID.randomUUID() + "@petcare.test");
        jdbc.update("INSERT INTO staff_profiles (account_id, full_name, branch_id) VALUES (?, 'Nhân viên IT', ?)",
                vet, branch);
    }

    @Test
    void secondRequestIsServedFromCacheNotFromDatabase() {
        OpenedSession session = open();
        assertThat(whoami(session).getBody()).containsEntry("role", "VET");
        assertThat(redis.hasKey("pc:c:auth:" + session.sessionId())).isTrue();

        // Sửa thẳng DB, không qua ứng dụng: không có gì làm mới cache, nên request kế tiếp vẫn thấy bản cache.
        jdbc.update("UPDATE accounts SET role = 'RECEPTIONIST' WHERE id = ?", vet);

        assertThat(whoami(session).getBody()).containsEntry("role", "VET");
    }

    @Test
    void logoutTakesEffectImmediatelyForACachedSession() {
        OpenedSession session = open();
        assertThat(whoami(session).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> logout = http.exchange("/api/auth/logout", HttpMethod.POST,
                new HttpEntity<>(bearer(session.accessToken())), String.class);
        assertThat(logout.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(whoami(session).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void revokeAllTakesEffectImmediatelyForEveryCachedSession() {
        OpenedSession first = open();
        OpenedSession second = open();
        assertThat(whoami(first).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(whoami(second).getStatusCode()).isEqualTo(HttpStatus.OK);

        tx.executeWithoutResult(status -> sessions.revokeAll(vet));

        assertThat(whoami(first).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(whoami(second).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void lockingTheAccountThroughTheEntityTakesEffectImmediately() {
        OpenedSession session = open();
        assertThat(whoami(session).getStatusCode()).isEqualTo(HttpStatus.OK);

        // Chỉ đổi cờ khóa (không hủy phiên): entity listener phải làm mới cache.
        tx.executeWithoutResult(status -> account().lock("SessionAuthCacheIT"));

        assertThat(whoami(session).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void roleChangeTakesEffectImmediately() {
        OpenedSession session = open();
        assertThat(whoami(session).getBody()).containsEntry("role", "VET");

        tx.executeWithoutResult(status -> account().changeStaffRole(Role.RECEPTIONIST));

        assertThat(whoami(session).getBody()).containsEntry("role", "RECEPTIONIST");
    }

    @Test
    void branchChangeTakesEffectImmediately() {
        OpenedSession session = open();
        assertThat(whoami(session).getBody()).containsEntry("branchId", (int) branch);
        long other = jdbc.queryForObject("""
                INSERT INTO branches (name, address, phone, latitude, longitude, status)
                VALUES (?, 'Địa chỉ', '0280000000', 10.762622, 106.660172, 'ACTIVE') RETURNING id
                """, Long.class, "SessionCacheIT " + UUID.randomUUID());

        tx.executeWithoutResult(status -> entityManager.find(StaffProfile.class, vet).transferTo(other));

        assertThat(whoami(session).getBody()).containsEntry("branchId", (int) other);
    }

    @Test
    void rolledBackChangeDoesNotInvalidate() {
        OpenedSession session = open();
        assertThat(whoami(session).getStatusCode()).isEqualTo(HttpStatus.OK);
        String before = redis.opsForValue().get("pc:v:acct:" + vet);

        tx.executeWithoutResult(status -> {
            account().lock("SessionAuthCacheIT");
            accounts.flush();
            status.setRollbackOnly();
        });

        assertThat(redis.opsForValue().get("pc:v:acct:" + vet)).isEqualTo(before);
        assertThat(whoami(session).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void refreshAcceptsTheNewTokenAndRejectsTheOldOneImmediately() {
        OpenedSession session = open();
        assertThat(whoami(session).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<Map<String, Map<String, Object>>> refreshed = http.exchange("/api/auth/refresh",
                HttpMethod.POST, new HttpEntity<>(Map.of("refreshToken", session.refreshToken()), json()),
                new ParameterizedTypeReference<>() {
                });
        assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
        String newAccess = (String) refreshed.getBody().get("data").get("accessToken");

        assertThat(whoami(newAccess).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(whoami(session.accessToken()).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void forgedCacheEntryIsIgnored() {
        OpenedSession session = open();
        assertThat(whoami(session).getBody()).containsEntry("role", "VET");
        String key = "pc:c:auth:" + session.sessionId();
        String stored = redis.opsForValue().get(key);
        String forgedJson = stored.substring(stored.indexOf('.') + 1).replace("\"VET\"", "\"ADMIN\"");

        redis.opsForValue().set(key, stored.substring(0, stored.indexOf('.')) + "." + forgedJson);

        assertThat(whoami(session).getBody()).containsEntry("role", "VET");
    }

    // ---------------------------------------------------------------- helpers

    private OpenedSession open() {
        return tx.execute(status -> sessions.open(vet, "203.0.113.9", "SessionAuthCacheIT"));
    }

    private Account account() {
        return accounts.findById(vet).orElseThrow();
    }

    private ResponseEntity<Map<String, Object>> whoami(OpenedSession session) {
        return whoami(session.accessToken());
    }

    private ResponseEntity<Map<String, Object>> whoami(String token) {
        return http.exchange("/api/test/session-cache/whoami", HttpMethod.GET, new HttpEntity<>(bearer(token)),
                new ParameterizedTypeReference<>() {
                });
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    private static HttpHeaders json() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_TYPE, "application/json");
        return headers;
    }
}
