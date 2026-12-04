package com.petcare.module.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.AiReadFixtures;
import com.petcare.module.appointment.AppointmentItSupport;
import com.petcare.module.identity.service.SessionService;
import com.petcare.module.identity.service.SystemConfigService;
import com.petcare.support.MutableClock;

/**
 * Sự kiện gợi ý (#15), ẩn mục (DISMISSED), thống kê (#16) — BR-AI-38, V70, docs/adr/0167.
 * Era <b>năm 2113</b>.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RecoEventIT.TestBeans.class})
class RecoEventIT {

    private static final String TAG = "RecoEventIT";
    private static final Instant T0 = Instant.parse("2113-04-10T03:00:00Z");
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {
    };

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(T0);
        }

        @Bean
        @Primary
        FakeEmbeddingClient fakeEmbeddingClient() {
            return new FakeEmbeddingClient();
        }

        @Bean
        @Primary
        FakeLlmClient fakeLlmClient() {
            return new FakeLlmClient();
        }
    }

    @Autowired
    private TestRestTemplate http;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MutableClock clock;
    @Autowired
    private SessionService sessions;
    @Autowired
    private SystemConfigService configs;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiReadFixtures fx;
    private AppointmentItSupport support;
    private TransactionTemplate tx;
    private long branch;
    private long ownerCustomer;
    private long ownerAccount;
    private long pet;
    private String ownerToken;
    private String managerToken;

    @BeforeEach
    void setUp() {
        clock.set(T0);
        tx = new TransactionTemplate(transactionManager);
        fx = new AiReadFixtures(jdbc, transactionManager);
        support = new AppointmentItSupport(jdbc);
        branch = fx.branch(TAG + " ", "ACTIVE", false);
        ownerAccount = support.customerAccount("reco-event-" + UUID.randomUUID() + "@example.com", "ACTIVE");
        ownerCustomer = support.onlineCustomer(ownerAccount, TAG + " Chủ");
        pet = fx.pet(ownerCustomer, "Mochi", "DOG", java.time.LocalDate.of(2112, 1, 1), null, "Poodle");
        ownerToken = login(ownerAccount);
        long managerAcc = support.staff("SUPER_MANAGER", null);
        managerToken = login(managerAcc);
        jdbc.update("DELETE FROM ai_reco_events");
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM ai_reco_events");
        jdbc.update("UPDATE system_configs SET value = '90' WHERE key = 'ai.reco.dismiss_days'");
        configs.reload();
        fx.cleanup();
        support.cleanUp();
    }

    @Test
    void shownDeduplicatesPerDayAndStatsAggregateExactRates() {
        long productA = stockedProduct();
        long productB = stockedProduct();
        long serviceG = groomingService();

        Map<String, Object> shownBatch = Map.of(
                "petId", pet,
                "algorithmVersion", "reco-v2.0",
                "weights", Map.of("wA", 0.5, "wH", 0.3, "wP", 0.2),
                "events", List.of(
                        Map.of("eventType", "SHOWN", "group", "PRODUCT", "itemType", "PRODUCT", "itemId", productA,
                                "score", 80.0),
                        Map.of("eventType", "SHOWN", "group", "PRODUCT", "itemType", "PRODUCT", "itemId", productB,
                                "score", 60.0),
                        Map.of("eventType", "SHOWN", "group", "GROOMING", "itemType", "SERVICE", "itemId", serviceG,
                                "score", 70.0)));
        assertThat(post(ownerToken, "/api/me/ai/recommendations/events", shownBatch).getStatusCode().value()).isEqualTo(204);
        // Gửi lặp SHOWN cùng ngày: vẫn khử trùng lặp
        assertThat(post(ownerToken, "/api/me/ai/recommendations/events", shownBatch).getStatusCode().value()).isEqualTo(204);

        Map<String, Object> actionsBatch = Map.of(
                "petId", pet,
                "algorithmVersion", "reco-v2.0",
                "events", List.of(
                        Map.of("eventType", "CLICKED", "group", "PRODUCT", "itemType", "PRODUCT", "itemId", productA),
                        Map.of("eventType", "ADDED_TO_CART", "group", "PRODUCT", "itemType", "PRODUCT", "itemId", productA),
                        Map.of("eventType", "DISMISSED", "group", "PRODUCT", "itemType", "PRODUCT", "itemId", productB)));
        assertThat(post(ownerToken, "/api/me/ai/recommendations/events", actionsBatch).getStatusCode().value()).isEqualTo(204);

        ResponseEntity<Map<String, Object>> custForbidden = get(ownerToken, "/api/ai/reco-stats?days=30");
        assertThat(custForbidden.getStatusCode().value()).isEqualTo(403);

        ResponseEntity<Map<String, Object>> statsRes = get(managerToken, "/api/ai/reco-stats?days=30");
        assertThat(statsRes.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) statsRes.getBody().get("data");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        Map<String, Object> productRow = rows.stream().filter(r -> "PRODUCT".equals(r.get("group"))).findFirst()
                .orElseThrow();
        assertThat(((Number) productRow.get("shown")).longValue()).isEqualTo(2L);
        assertThat(((Number) productRow.get("clicked")).longValue()).isEqualTo(1L);
        assertThat(((Number) productRow.get("dismissed")).longValue()).isEqualTo(1L);
        assertThat(((Number) productRow.get("addedToCart")).longValue()).isEqualTo(1L);
        assertThat(((Number) productRow.get("ctr")).doubleValue()).isEqualTo(0.5);
        assertThat(((Number) productRow.get("dismissRate")).doubleValue()).isEqualTo(0.5);
        assertThat(((Number) productRow.get("addToCartRate")).doubleValue()).isEqualTo(0.5);

        Map<String, Object> groomRow = rows.stream().filter(r -> "GROOMING".equals(r.get("group"))).findFirst()
                .orElseThrow();
        assertThat(((Number) groomRow.get("shown")).longValue()).isEqualTo(1L);
        assertThat(((Number) groomRow.get("addToCartRate")).doubleValue()).isEqualTo(0.0);
    }

    @Test
    void dismissedHidesItemEvenWithWarmCacheAndReappearsAfterDismissWindowExpires() {
        long productA = stockedProduct();
        long productB = stockedProduct();

        List<Long> initial = recoProductIds();
        assertThat(initial).contains(productA, productB);

        Map<String, Object> dismiss = Map.of(
                "petId", pet,
                "algorithmVersion", "reco-v2.0",
                "events", List.of(Map.of("eventType", "DISMISSED", "group", "PRODUCT", "itemType", "PRODUCT",
                        "itemId", productA)));
        assertThat(post(ownerToken, "/api/me/ai/recommendations/events", dismiss).getStatusCode().value()).isEqualTo(204);

        List<Long> hidden = recoProductIds();
        assertThat(hidden).doesNotContain(productA).contains(productB);

        // Quá ai.reco.dismiss_days (90 ngày + 1 giây): mục quay lại; gia hạn token vì clock nhảy 91 ngày
        clock.advance(Duration.ofDays(91));
        String freshToken = login(ownerAccount);
        List<Long> restored = recoProductIds(freshToken);
        assertThat(restored).contains(productA, productB);
    }

    private String login(long accountId) {
        return tx.execute(status -> sessions.open(accountId, "127.0.0.1", TAG)).accessToken();
    }

    private long stockedProduct() {
        long id = fx.product("GOODS", false, true);
        fx.lot(branch, id, 10, null);
        return id;
    }

    private long groomingService() {
        long id = fx.service("GROOMING", true);
        fx.branchService(branch, id, true);
        return id;
    }

    private List<Long> recoProductIds() {
        return recoProductIds(ownerToken);
    }

    @SuppressWarnings("unchecked")
    private List<Long> recoProductIds(String token) {
        ResponseEntity<Map<String, Object>> res = get(token,
                "/api/me/ai/pets/" + pet + "/recommendations?group=PRODUCT");
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        Map<String, Object> data = (Map<String, Object>) res.getBody().get("data");
        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        return items.stream().map(i -> ((Number) i.get("itemId")).longValue()).toList();
    }

    private ResponseEntity<Map<String, Object>> get(String token, String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return http.exchange(URI.create(http.getRootUri() + path), HttpMethod.GET, new HttpEntity<>(headers), MAP);
    }

    private ResponseEntity<Map<String, Object>> post(String token, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return http.exchange(URI.create(http.getRootUri() + path), HttpMethod.POST, new HttpEntity<>(body, headers),
                MAP);
    }
}
