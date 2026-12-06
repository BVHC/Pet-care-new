package com.petcare.platform.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;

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
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.branch.repository.BranchRepository;
import com.petcare.module.catalog.entity.ProductCategory;
import com.petcare.module.catalog.repository.ProductCategoryRepository;
import com.petcare.module.content.entity.ArticleCategory;
import com.petcare.module.content.repository.ArticleCategoryRepository;

/**
 * Cache API công khai trên Redis thật (docs/adr/0173): G1 lần đọc thứ hai không chạm DB, G9 phản hồi y hệt bản không
 * cache, G2 sửa qua ứng dụng (entity) thì lần đọc kế tiếp thấy bản mới, còn sửa thẳng DB thì vẫn thấy bản cache. Không
 * dùng đồng hồ (dữ liệu không phụ thuộc thời gian); dòng tạo ra mang UUID.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, PublicCacheIT.RedisContainer.class})
@TestPropertySource(properties = "app.cache.enabled=true")
class PublicCacheIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class RedisContainer {
        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> redisContainer() {
            return new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
        }
    }

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoSpyBean
    private BranchRepository branchRepository;

    @Autowired
    private ProductCategoryRepository productCategories;

    @Autowired
    private ArticleCategoryRepository articleCategories;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(transactionManager);
        redis.execute((RedisCallback<Object>) (RedisConnection connection) -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    @Test
    void secondReadIsServedFromRedisWithTheSameBodyAndNoDatabaseAccess() {
        String name = "PublicCacheIT " + UUID.randomUUID();
        branch(name);

        ResponseEntity<String> miss = http.getForEntity("/api/public/branches", String.class);
        clearInvocations(branchRepository);
        ResponseEntity<String> hit = http.getForEntity("/api/public/branches", String.class);

        assertThat(miss.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(miss.getBody()).contains(name);
        assertThat(hit.getBody()).isEqualTo(miss.getBody());
        verifyNoInteractions(branchRepository);
    }

    @Test
    void branchEditThroughTheEntityIsVisibleOnTheNextRead() {
        String name = "PublicCacheIT " + UUID.randomUUID();
        long id = branch(name);
        assertThat(http.getForEntity("/api/public/branches/" + id, String.class).getBody()).contains(name);

        // Sửa thẳng DB: không làm mới, vẫn thấy bản cache (chứng minh có cache)
        jdbc.update("UPDATE branches SET name = ? WHERE id = ?", name + " sql", id);
        assertThat(http.getForEntity("/api/public/branches/" + id, String.class).getBody())
                .contains(name).doesNotContain(name + " sql");

        String renamed = "PublicCacheIT renamed " + UUID.randomUUID();
        tx.executeWithoutResult(s -> branchRepository.findById(id).orElseThrow().setName(renamed));

        assertThat(http.getForEntity("/api/public/branches/" + id, String.class).getBody()).contains(renamed);
    }

    @Test
    void productCategoryEditIsVisibleOnTheNextRead() {
        String name = "PublicCacheIT loại " + UUID.randomUUID();
        long id = tx.execute(s -> productCategories.save(new ProductCategory(name)).getId());
        assertThat(http.getForEntity("/api/public/product-categories", String.class).getBody()).contains(name);

        String renamed = "PublicCacheIT loại mới " + UUID.randomUUID();
        tx.executeWithoutResult(s -> productCategories.findById(id).orElseThrow().setName(renamed));

        assertThat(http.getForEntity("/api/public/product-categories", String.class).getBody())
                .contains(renamed).doesNotContain(name);
    }

    @Test
    void newArticleCategoryIsVisibleOnTheNextRead() {
        String first = "pcit-" + UUID.randomUUID().toString().substring(0, 8);
        tx.executeWithoutResult(s -> articleCategories.save(new ArticleCategory("PublicCacheIT " + first, first)));
        assertThat(http.getForEntity("/api/public/article-categories", String.class).getBody()).contains(first);

        String second = "pcit-" + UUID.randomUUID().toString().substring(0, 8);
        tx.executeWithoutResult(s -> articleCategories.save(new ArticleCategory("PublicCacheIT " + second, second)));

        assertThat(http.getForEntity("/api/public/article-categories", String.class).getBody()).contains(second);
    }

    @Test
    void rolledBackEditDoesNotInvalidate() {
        long id = branch("PublicCacheIT " + UUID.randomUUID());
        http.getForEntity("/api/public/branches/" + id, String.class);
        String before = redis.opsForValue().get("pc:v:branch");

        tx.executeWithoutResult(s -> {
            branchRepository.findById(id).orElseThrow().setName("PublicCacheIT rollback");
            branchRepository.flush();
            s.setRollbackOnly();
        });

        assertThat(redis.opsForValue().get("pc:v:branch")).isEqualTo(before);
    }

    @Test
    void notFoundIsNotCached() {
        ResponseEntity<String> missing = http.getForEntity("/api/public/branches/999999999", String.class);

        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(redis.keys("pc:c:public-branch:*")).isEmpty();
    }

    @Test
    void freeTextSearchIsNotCached() {
        http.getForEntity("/api/public/products?q=abc", String.class);

        assertThat(redis.keys("pc:c:public-products:*")).isEmpty();
    }

    private long branch(String name) {
        return jdbc.queryForObject("""
                INSERT INTO branches (name, address, phone, latitude, longitude, status)
                VALUES (?, 'Địa chỉ', '0280000000', 10.762622, 106.660172, 'ACTIVE') RETURNING id
                """, Long.class, name);
    }
}
