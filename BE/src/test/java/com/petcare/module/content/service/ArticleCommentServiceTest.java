package com.petcare.module.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.content.dto.CommentContentRequest;
import com.petcare.module.content.dto.CommentResponse;
import com.petcare.module.content.dto.HideCommentRequest;
import com.petcare.module.content.entity.Article;
import com.petcare.module.content.entity.ArticleComment;
import com.petcare.module.content.entity.ArticleCommentStatus;
import com.petcare.module.content.entity.ArticleStatus;
import com.petcare.module.content.repository.ArticleCommentRepository;
import com.petcare.module.content.repository.ArticleRepository;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.platform.exception.AccessDeniedScopeException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.TooManyRequestsException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

class ArticleCommentServiceTest {

    private static final long ACCOUNT_ID = 10L;
    private static final long CUSTOMER_ID = 100L;
    private static final long ARTICLE_ID = 20L;
    private static final long COMMENT_ID = 30L;
    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    private final ArticleCommentRepository comments = mock(ArticleCommentRepository.class);
    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final CustomerQueryApi customers = mock(CustomerQueryApi.class);
    private final SystemConfigApi config = mock(SystemConfigApi.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);

    private ArticleCommentService service;

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.accountId()).thenReturn(ACCOUNT_ID);
        when(customers.findCustomerIdByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(CUSTOMER_ID));
        when(config.getInt(ConfigKey.CONTENT_COMMENT_PER_HOUR)).thenReturn(10);
        when(comments.saveAndFlush(any(ArticleComment.class))).thenAnswer(call -> {
            ArticleComment c = call.getArgument(0);
            if (c.getId() == null) {
                ReflectionTestUtils.setField(c, "id", COMMENT_ID);
                ReflectionTestUtils.setField(c, "createdAt", NOW);
            }
            return c;
        });
        service = new ArticleCommentService(comments, articles, customers, config, scope,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Article publishedArticle() {
        Article article = new Article(1L, "Tiêm phòng", "tiem-phong", null, null, "<p>OK</p>", "BS. An", 2L);
        ReflectionTestUtils.setField(article, "id", ARTICLE_ID);
        article.setStatus(ArticleStatus.PUBLISHED);
        return article;
    }

    private ArticleComment comment(long customerId, ArticleCommentStatus status) {
        ArticleComment c = new ArticleComment(ARTICLE_ID, customerId, "Bình luận ban đầu");
        ReflectionTestUtils.setField(c, "id", COMMENT_ID);
        ReflectionTestUtils.setField(c, "createdAt", NOW);
        c.setStatus(status);
        when(comments.findByIdForUpdate(COMMENT_ID)).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void listPublicAbbreviatesAuthorName() {
        Article article = publishedArticle();
        when(articles.findBySlug("tiem-phong")).thenReturn(Optional.of(article));
        ArticleComment c = comment(CUSTOMER_ID, ArticleCommentStatus.ACTIVE);
        when(comments.findByArticleIdAndStatus(eq(ARTICLE_ID), eq(ArticleCommentStatus.ACTIVE), any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<>(List.of(c), call.getArgument(2), 1));
        when(customers.findContacts(List.of(CUSTOMER_ID)))
                .thenReturn(List.of(new CustomerContact(CUSTOMER_ID, "Nguyễn Văn An", "0901", "a@b.c", ACCOUNT_ID, false)));

        var page = service.listPublic("tiem-phong", 0, 20);

        assertThat(page.content()).singleElement().satisfies(item -> {
            assertThat(item.authorName()).isEqualTo("N. V. An");
            assertThat(item.content()).isEqualTo("Bình luận ban đầu");
        });
    }

    @Test
    void createCommentEnforcesHourlyRateLimit() {
        when(articles.findById(ARTICLE_ID)).thenReturn(Optional.of(publishedArticle()));
        when(comments.countByCustomerIdAndCreatedAtGreaterThanEqual(eq(CUSTOMER_ID), any())).thenReturn(10L);

        assertThatThrownBy(() -> service.create(ARTICLE_ID, new CommentContentRequest("Rất hay")))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void updateOthersCommentThrows403AndHiddenCommentThrows409() {
        comment(999L, ArticleCommentStatus.ACTIVE);
        assertThatThrownBy(() -> service.update(COMMENT_ID, new CommentContentRequest("Sửa")))
                .isInstanceOf(AccessDeniedScopeException.class);

        comment(CUSTOMER_ID, ArticleCommentStatus.HIDDEN);
        assertThatThrownBy(() -> service.update(COMMENT_ID, new CommentContentRequest("Sửa")))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void hideAndUnhideCommentToggleStatus() {
        comment(CUSTOMER_ID, ArticleCommentStatus.ACTIVE);

        CommentResponse hidden = service.hide(COMMENT_ID, new HideCommentRequest("Quảng cáo"));
        assertThat(hidden.status()).isEqualTo(ArticleCommentStatus.HIDDEN);
        assertThat(hidden.hideReason()).isEqualTo("Quảng cáo");

        CommentResponse active = service.unhide(COMMENT_ID);
        assertThat(active.status()).isEqualTo(ArticleCommentStatus.ACTIVE);
        assertThat(active.hideReason()).isNull();
    }
}

