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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import com.petcare.platform.exception.ResourceNotFoundException;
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
    @DisplayName("BR-BV-08 (A5): bình luận công khai hiện tên khách rút gọn")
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
    @DisplayName("BR-BV-08: đủ 10 bình luận trong 1 giờ ([CFG] content.comment_per_hour) → 429")
    void createCommentEnforcesHourlyRateLimit() {
        when(articles.findById(ARTICLE_ID)).thenReturn(Optional.of(publishedArticle()));
        when(comments.countByCustomerIdAndCreatedAtGreaterThanEqual(eq(CUSTOMER_ID), any())).thenReturn(10L);

        assertThatThrownBy(() -> service.create(ARTICLE_ID, new CommentContentRequest("Rất hay")))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    @DisplayName("BR-BV-08: sửa bình luận của người khác → 403; bình luận đã bị ẩn → 409")
    void updateOthersCommentThrows403AndHiddenCommentThrows409() {
        comment(999L, ArticleCommentStatus.ACTIVE);
        assertThatThrownBy(() -> service.update(COMMENT_ID, new CommentContentRequest("Sửa")))
                .isInstanceOf(AccessDeniedScopeException.class);

        comment(CUSTOMER_ID, ArticleCommentStatus.HIDDEN);
        assertThatThrownBy(() -> service.update(COMMENT_ID, new CommentContentRequest("Sửa")))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("BR-BV-08: SUPER_MANAGER ẩn (kèm lý do) và bỏ ẩn bình luận")
    void hideAndUnhideCommentToggleStatus() {
        comment(CUSTOMER_ID, ArticleCommentStatus.ACTIVE);

        CommentResponse hidden = service.hide(COMMENT_ID, new HideCommentRequest("Quảng cáo"));
        assertThat(hidden.status()).isEqualTo(ArticleCommentStatus.HIDDEN);
        assertThat(hidden.hideReason()).isEqualTo("Quảng cáo");

        CommentResponse active = service.unhide(COMMENT_ID);
        assertThat(active.status()).isEqualTo(ArticleCommentStatus.ACTIVE);
        assertThat(active.hideReason()).isNull();
    }

    @Test
    @DisplayName("BR-BV-08: bình luận rỗng (sau strip) hoặc 1001 ký tự → 400 trước khi đọc bài; 1 và 1000 ký tự (biên) hợp lệ")
    void commentLengthBoundaries() {
        for (String bad : new String[] {"   ", "a".repeat(1001)}) {
            assertThatThrownBy(() -> service.create(ARTICLE_ID, new CommentContentRequest(bad)))
                    .isInstanceOfSatisfying(com.petcare.platform.exception.BusinessRuleViolationException.class,
                            e -> assertThat(e.getRuleId()).isEqualTo("BR-BV-08"));
        }
        org.mockito.Mockito.verify(articles, org.mockito.Mockito.never()).findById(any());

        when(articles.findById(ARTICLE_ID)).thenReturn(Optional.of(publishedArticle()));
        when(comments.countByCustomerIdAndCreatedAtGreaterThanEqual(eq(CUSTOMER_ID), any())).thenReturn(9L);
        assertThat(service.create(ARTICLE_ID, new CommentContentRequest(" a ")).content()).isEqualTo("a");
        assertThat(service.create(ARTICLE_ID, new CommentContentRequest("a".repeat(1000))).content()).hasSize(1000);
    }

    @Test
    @DisplayName("BR-BV-08: bình luận thứ 10 trong giờ (đã có 9, biên) được nhận; cửa sổ đếm là đúng 1 giờ trước")
    void tenthCommentWithinTheHourIsAccepted() {
        when(articles.findById(ARTICLE_ID)).thenReturn(Optional.of(publishedArticle()));
        when(comments.countByCustomerIdAndCreatedAtGreaterThanEqual(CUSTOMER_ID, NOW.minusSeconds(3600)))
                .thenReturn(9L);

        assertThat(service.create(ARTICLE_ID, new CommentContentRequest("Rất hay")).status())
                .isEqualTo(ArticleCommentStatus.ACTIVE);
    }

    @ParameterizedTest
    @EnumSource(value = ArticleStatus.class, names = "PUBLISHED", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("BR-BV-08 + BR-BV-03: chỉ bình luận / xem bình luận của bài PUBLISHED; bài khác → 404, không lưu")
    void commentsNeedAPublishedArticle(ArticleStatus status) {
        Article article = publishedArticle();
        article.setStatus(status);
        when(articles.findById(ARTICLE_ID)).thenReturn(Optional.of(article));
        when(articles.findBySlug("tiem-phong")).thenReturn(Optional.of(article));

        assertThatThrownBy(() -> service.create(ARTICLE_ID, new CommentContentRequest("Rất hay")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.listPublic("tiem-phong", 0, 20)).isInstanceOf(ResourceNotFoundException.class);
        org.mockito.Mockito.verify(comments, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-BV-08: chỉ bình luận ACTIVE hiện công khai, cũ trước; khách không còn hồ sơ hiện \"Khách hàng\"")
    void publicListAsksOnlyForActiveCommentsOldestFirst() {
        when(articles.findBySlug("tiem-phong")).thenReturn(Optional.of(publishedArticle()));
        ArticleComment c = comment(CUSTOMER_ID, ArticleCommentStatus.ACTIVE);
        when(comments.findByArticleIdAndStatus(eq(ARTICLE_ID), eq(ArticleCommentStatus.ACTIVE), any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<>(List.of(c), call.getArgument(2), 1));
        when(customers.findContacts(List.of(CUSTOMER_ID))).thenReturn(List.of());

        var page = service.listPublic("tiem-phong", -1, 500);

        assertThat(page.content()).singleElement().satisfies(item -> assertThat(item.authorName())
                .isEqualTo("Khách hàng"));
        org.mockito.ArgumentCaptor<Pageable> pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        org.mockito.Mockito.verify(comments).findByArticleIdAndStatus(eq(ARTICLE_ID), eq(ArticleCommentStatus.ACTIVE),
                pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(pageable.getValue().getSort().toString()).isEqualTo("createdAt: ASC,id: ASC");
    }

    @Test
    @DisplayName("BR-BV-08: khách xóa mềm bình luận của mình (kể cả đang bị ẩn: xóa luôn dấu ẩn); xóa lần hai không đổi gì")
    void deleteIsSoftAndIdempotent() {
        ArticleComment c = comment(CUSTOMER_ID, ArticleCommentStatus.HIDDEN);
        c.setHideReason("Quảng cáo");
        c.setHiddenBy(2L);

        service.delete(COMMENT_ID);
        assertThat(c.getStatus()).isEqualTo(ArticleCommentStatus.DELETED);
        assertThat(c.getHideReason()).isNull();
        assertThat(c.getHiddenBy()).isNull();
        org.mockito.Mockito.verify(comments).saveAndFlush(c);
        org.mockito.Mockito.verify(comments, org.mockito.Mockito.never()).delete(any(ArticleComment.class));

        service.delete(COMMENT_ID);
        org.mockito.Mockito.verify(comments, org.mockito.Mockito.times(1)).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-BV-08: xóa bình luận của người khác → 403, không đổi trạng thái")
    void deleteOthersCommentIsForbidden() {
        ArticleComment c = comment(999L, ArticleCommentStatus.ACTIVE);

        assertThatThrownBy(() -> service.delete(COMMENT_ID)).isInstanceOf(AccessDeniedScopeException.class);
        assertThat(c.getStatus()).isEqualTo(ArticleCommentStatus.ACTIVE);
    }

    @Test
    @DisplayName("BR-BV-08: ẩn không lý do hoặc lý do 301 ký tự → 400; ẩn bình luận đã ẩn / đã xóa → 409; bỏ ẩn bình luận ACTIVE → 409")
    void hideNeedsAReasonAndAnActiveComment() {
        comment(CUSTOMER_ID, ArticleCommentStatus.ACTIVE);
        for (String bad : new String[] {" ", "a".repeat(301)}) {
            assertThatThrownBy(() -> service.hide(COMMENT_ID, new HideCommentRequest(bad)))
                    .isInstanceOf(com.petcare.platform.exception.BusinessRuleViolationException.class);
        }
        assertThatThrownBy(() -> service.unhide(COMMENT_ID)).isInstanceOf(InvalidStateTransitionException.class);

        comment(CUSTOMER_ID, ArticleCommentStatus.DELETED);
        assertThatThrownBy(() -> service.hide(COMMENT_ID, new HideCommentRequest("Spam")))
                .isInstanceOf(InvalidStateTransitionException.class);
        org.mockito.Mockito.verify(comments, org.mockito.Mockito.never()).saveAndFlush(any());
    }
}
