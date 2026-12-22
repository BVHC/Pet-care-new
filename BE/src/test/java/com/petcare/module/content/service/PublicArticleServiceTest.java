package com.petcare.module.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.content.dto.PublicArticleCardResponse;
import com.petcare.module.content.entity.Article;
import com.petcare.module.content.entity.ArticleCategory;
import com.petcare.module.content.entity.ArticleStatus;
import com.petcare.module.content.repository.ArticleCategoryRepository;
import com.petcare.module.content.repository.ArticleRepository;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.model.PageResponse;

/**
 * Bài viết công khai (UC17; BR-BV-03, BR-BV-04, BR-CK-01): chỉ bài PUBLISHED, mới nhất trước; bài DRAFT / HIDDEN /
 * không có cùng một 404; chuyên mục ẩn vẫn đọc được bài theo đường dẫn. Điều kiện {@code status = PUBLISHED} trong
 * {@code Specification} chạy trên DB (IT {@code PublicArticleIT}); ở đây kiểm phần quyết định trong service.
 */
@SuppressWarnings("unchecked")
class PublicArticleServiceTest {

    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ArticleCategoryRepository categories = mock(ArticleCategoryRepository.class);
    private final PublicArticleService service = new PublicArticleService(articles, categories);

    @ParameterizedTest
    @EnumSource(value = ArticleStatus.class, names = "PUBLISHED", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("BR-BV-03: bài không PUBLISHED (DRAFT, chờ duyệt, bị từ chối, HIDDEN) → 404 như slug không tồn tại")
    void unpublishedArticleIsNotFound(ArticleStatus status) {
        when(articles.findBySlug("bai-viet")).thenReturn(Optional.of(article(status, 4L)));

        assertThatThrownBy(() -> service.get("bai-viet")).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(categories);
    }

    @Test
    @DisplayName("BR-BV-03: slug không tồn tại → cùng 404")
    void unknownSlugIsNotFound() {
        when(articles.findBySlug("khong-co")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("khong-co")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("BR-BV-04: bài PUBLISHED trong chuyên mục ẩn vẫn đọc được theo đường dẫn")
    void publishedArticleInAHiddenCategoryIsStillReadable() {
        when(articles.findBySlug("bai-viet")).thenReturn(Optional.of(article(ArticleStatus.PUBLISHED, 4L)));
        ArticleCategory hidden = category(4L, "cu", true);
        when(categories.findById(4L)).thenReturn(Optional.of(hidden));

        assertThat(service.get("bai-viet").categorySlug()).isEqualTo("cu");
    }

    @Test
    @DisplayName("BR-BV-03: lọc theo chuyên mục không tồn tại → trang rỗng, không truy vấn bài")
    void unknownCategorySlugGivesAnEmptyPage() {
        when(categories.findBySlug("khong-co")).thenReturn(Optional.empty());

        PageResponse<PublicArticleCardResponse> page = service.list("khong-co", 0, 10);

        assertThat(page.content()).isEmpty();
        verifyNoInteractions(articles);
    }

    @Test
    @DisplayName("BR-BV-03: danh sách sắp mới xuất bản trước (firstPublishedAt, id giảm dần); page âm = 0, size kẹp 100")
    void listSortsNewestFirstAndClampsPaging() {
        when(articles.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(article(ArticleStatus.PUBLISHED, 4L)),
                        (Pageable) inv.getArgument(1), 1));
        when(categories.findAllById(List.of(4L))).thenReturn(List.of(category(4L, "cham-soc", true)));

        PageResponse<PublicArticleCardResponse> page = service.list(null, -1, 500);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(articles).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "firstPublishedAt", "id"));
        assertThat(page.content()).singleElement().satisfies(c -> {
            assertThat(c.categorySlug()).isEqualTo("cham-soc");
            assertThat(c.publishedAt()).isEqualTo(Instant.parse("2026-11-01T02:00:00Z"));
        });
    }

    @Test
    @DisplayName("BR-BV-04: chuyên mục ẩn vẫn lọc được bằng slug (chỉ biến khỏi bộ lọc công khai)")
    void hiddenCategoryIsStillFilterableBySlug() {
        when(categories.findBySlug("cu")).thenReturn(Optional.of(category(4L, "cu", true)));
        when(articles.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<Article>(List.of(), (Pageable) inv.getArgument(1), 0));

        service.list("cu", 0, 10);

        verify(articles).findAll(any(Specification.class), any(Pageable.class));
    }

    private static Article article(ArticleStatus status, Long categoryId) {
        Article a = new Article(categoryId, "Tiêu đề", "bai-viet", null, null, "<p>x</p>", "BS An", 2L);
        ReflectionTestUtils.setField(a, "id", 70L);
        a.setStatus(status);
        a.setFirstPublishedAt(status == ArticleStatus.DRAFT ? null : Instant.parse("2026-11-01T02:00:00Z"));
        return a;
    }

    private static ArticleCategory category(long id, String slug, boolean hidden) {
        ArticleCategory c = new ArticleCategory("Chuyên mục " + slug, slug);
        ReflectionTestUtils.setField(c, "id", id);
        c.setHidden(hidden);
        return c;
    }
}
