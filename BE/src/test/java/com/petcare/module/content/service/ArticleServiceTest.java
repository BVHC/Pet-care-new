package com.petcare.module.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.content.dto.ArticleResponse;
import com.petcare.module.content.dto.CreateArticleRequest;
import com.petcare.module.content.dto.UpdateArticleRequest;
import com.petcare.module.content.entity.Article;
import com.petcare.module.content.entity.ArticleStatus;
import com.petcare.module.content.repository.ArticleCategoryRepository;
import com.petcare.module.content.repository.ArticleRepository;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

/**
 * Bài viết do SUPER_MANAGER quản lý (UC81; BR-BV-01, BR-BV-02, BR-BV-07): slug duy nhất và khóa sau lần xuất bản
 * đầu; vòng đời {@code DRAFT → PUBLISHED ⇄ HIDDEN}; bài đã từng xuất bản không xóa được.
 */
class ArticleServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00.123456789Z");
    private static final Instant FIRST_PUBLISHED = Instant.parse("2026-11-01T02:00:00Z");
    private static final long ARTICLE = 70L;
    private static final long CATEGORY = 4L;
    private static final long ADMIN = 2L;

    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ArticleCategoryRepository categories = mock(ArticleCategoryRepository.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);

    private final ArticleService service = new ArticleService(articles, categories, scope,
            Clock.fixed(NOW, TimeConfig.BUSINESS_ZONE));

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.accountId()).thenReturn(ADMIN);
        when(categories.lockForShare(CATEGORY)).thenReturn(Optional.of(CATEGORY));
        when(articles.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // ------------------------------------------------------------------ BR-BV-01

    @Test
    @DisplayName("BR-BV-01: slug đã tồn tại → 400, không lưu; chuyên mục khóa FOR SHARE trước khi kiểm slug")
    void createRejectsADuplicateSlug() {
        when(articles.existsBySlug("cham-soc-meo")).thenReturn(true);

        assertThatThrownBy(() -> service.create(create("cham-soc-meo", "<p>Nội dung</p>")))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-BV-01"));
        InOrder order = inOrder(categories, articles);
        order.verify(categories).lockForShare(CATEGORY);
        order.verify(articles).existsBySlug("cham-soc-meo");
        verify(articles, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-BV-01: chuyên mục không tồn tại → 404; nội dung chỉ còn thẻ rỗng sau khi lọc HTML → 400")
    void createRejectsMissingCategoryAndEmptyContent() {
        when(categories.lockForShare(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(new CreateArticleRequest(99L, "Tiêu đề", "slug-a", null, null,
                "<p>x</p>", "BS An"))).isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> service.create(create("slug-b", "<p>  </p><script>alert(1)</script>")))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-BV-01"));
        verify(articles, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-BV-07: bài SUPER_MANAGER tự soạn là nháp không tác giả VET, tiêu đề đã chuẩn hóa, HTML đã lọc")
    void createStoresAnAdminDraft() {
        ArticleResponse created = service.create(new CreateArticleRequest(CATEGORY, "  Chăm sóc mèo  ", "cham-soc-meo",
                "  ", null, "<p>Nội dung</p><script>x()</script>", "Ban biên tập"));

        assertThat(created.status()).isEqualTo(ArticleStatus.DRAFT);
        assertThat(created.title()).isEqualTo("Chăm sóc mèo");
        assertThat(created.coverImageUrl()).isNull();
        assertThat(created.content()).doesNotContain("script");
        assertThat(created.firstPublishedAt()).isNull();
        ArgumentCaptor<Article> saved = ArgumentCaptor.forClass(Article.class);
        verify(articles).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getAuthorAccountId()).isNull();
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(ADMIN);
    }

    @Test
    @DisplayName("BR-BV-01: slug bị khóa sau lần xuất bản đầu (kể cả khi đang HIDDEN); gửi lại đúng slug cũ thì không sao")
    void slugIsLockedAfterTheFirstPublication() {
        Article hidden = article(ArticleStatus.HIDDEN, FIRST_PUBLISHED);
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(hidden));

        assertThatThrownBy(() -> service.update(ARTICLE, update("slug-moi")))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                    assertThat(e.getRuleId()).isEqualTo("BR-BV-01");
                    assertThat(e.getMessage()).contains("sau lần xuất bản đầu tiên");
                });
        assertThat(hidden.getSlug()).isEqualTo("slug-cu");

        service.update(ARTICLE, update("slug-cu"));
        verify(articles, never()).existsBySlugAndIdNot(anyString(), anyLong());
    }

    @Test
    @DisplayName("BR-BV-01: bài chưa từng xuất bản đổi slug được, nhưng không trùng bài khác")
    void draftSlugCanChangeButMustStayUnique() {
        Article draft = article(ArticleStatus.DRAFT, null);
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(draft));
        when(articles.existsBySlugAndIdNot("slug-trung", ARTICLE)).thenReturn(true);

        assertThatThrownBy(() -> service.update(ARTICLE, update("slug-trung")))
                .isInstanceOf(BusinessRuleViolationException.class);

        service.update(ARTICLE, update("slug-moi"));
        assertThat(draft.getSlug()).isEqualTo("slug-moi");
    }

    // ------------------------------------------------------------------ BR-BV-02

    @Test
    @DisplayName("BR-BV-02 + BR-BV-07: bài SUPER_MANAGER tự soạn xuất bản thẳng DRAFT → PUBLISHED, ghi thời điểm xuất bản đầu (micro giây)")
    void firstPublicationRecordsThePublishedAt() {
        Article draft = article(ArticleStatus.DRAFT, null);
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(draft));

        service.publish(ARTICLE);

        assertThat(draft.getStatus()).isEqualTo(ArticleStatus.PUBLISHED);
        assertThat(draft.getFirstPublishedAt()).isEqualTo(Instant.parse("2026-12-21T03:00:00.123456Z"));
    }

    @Test
    @DisplayName("BR-BV-02: HIDDEN → PUBLISHED giữ nguyên thời điểm xuất bản đầu")
    void republishKeepsTheFirstPublishedAt() {
        Article hidden = article(ArticleStatus.HIDDEN, FIRST_PUBLISHED);
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(hidden));

        service.publish(ARTICLE);

        assertThat(hidden.getStatus()).isEqualTo(ArticleStatus.PUBLISHED);
        assertThat(hidden.getFirstPublishedAt()).isEqualTo(FIRST_PUBLISHED);
    }

    @ParameterizedTest
    @EnumSource(value = ArticleStatus.class, names = {"PUBLISHED", "PENDING_REVIEW", "REJECTED"})
    @DisplayName("BR-BV-02 + BR-BV-06: xuất bản từ PUBLISHED, PENDING_REVIEW (phải qua duyệt), REJECTED → 409, không lưu")
    void publishFromOtherStatesIsRejected(ArticleStatus status) {
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(article(status, null)));

        assertThatThrownBy(() -> service.publish(ARTICLE)).isInstanceOf(InvalidStateTransitionException.class);
        verify(articles, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = ArticleStatus.class, names = "PUBLISHED", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("BR-BV-02: chỉ ẩn được bài PUBLISHED")
    void onlyPublishedCanBeHidden(ArticleStatus status) {
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(article(status, null)));

        assertThatThrownBy(() -> service.hide(ARTICLE)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("BR-BV-02: PUBLISHED → HIDDEN")
    void publishedCanBeHidden() {
        Article published = article(ArticleStatus.PUBLISHED, FIRST_PUBLISHED);
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(published));

        service.hide(ARTICLE);

        assertThat(published.getStatus()).isEqualTo(ArticleStatus.HIDDEN);
    }

    @Test
    @DisplayName("BR-BV-02: bài đã từng xuất bản (đang HIDDEN) không xóa được, chỉ ẩn")
    void oncePublishedArticleCannotBeDeleted() {
        Article hidden = article(ArticleStatus.HIDDEN, FIRST_PUBLISHED);
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(hidden));

        assertThatThrownBy(() -> service.delete(ARTICLE))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-BV-02"));
        verify(articles, never()).delete(any(Article.class));
    }

    @Test
    @DisplayName("BR-BV-02: nháp chưa từng xuất bản xóa được; bài không có → 404")
    void neverPublishedDraftCanBeDeleted() {
        Article draft = article(ArticleStatus.DRAFT, null);
        when(articles.findByIdForUpdate(ARTICLE)).thenReturn(Optional.of(draft));

        service.delete(ARTICLE);
        verify(articles).delete(draft);
        verify(articles).flush();

        when(articles.findByIdForUpdate(71L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(71L)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ dựng dữ liệu

    private static CreateArticleRequest create(String slug, String content) {
        return new CreateArticleRequest(CATEGORY, "Tiêu đề", slug, null, null, content, "Ban biên tập");
    }

    private static UpdateArticleRequest update(String slug) {
        return new UpdateArticleRequest(null, null, slug, null, null, null, null);
    }

    private static Article article(ArticleStatus status, Instant firstPublishedAt) {
        Article a = new Article(CATEGORY, "Tiêu đề", "slug-cu", null, null, "<p>x</p>", "Ban biên tập", ADMIN);
        ReflectionTestUtils.setField(a, "id", ARTICLE);
        a.setStatus(status);
        a.setFirstPublishedAt(firstPublishedAt);
        return a;
    }
}
