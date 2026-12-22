package com.petcare.module.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.content.dto.ArticleCategoryRequest;
import com.petcare.module.content.dto.ArticleCategoryResponse;
import com.petcare.module.content.dto.UpdateArticleCategoryRequest;
import com.petcare.module.content.entity.ArticleCategory;
import com.petcare.module.content.exception.ContentValidationException;
import com.petcare.module.content.repository.ArticleCategoryRepository;
import com.petcare.module.content.repository.ArticleRepository;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;

/**
 * Chuyên mục bài viết (UC81; BR-BV-04): còn bài thì không xóa, chỉ ẩn; chuyên mục ẩn biến khỏi bộ lọc công khai.
 * Thứ tự khóa {@code article_categories → articles}: khóa chuyên mục trước khi đếm bài.
 */
class ArticleCategoryServiceTest {

    private static final long CATEGORY = 4L;

    private final ArticleCategoryRepository categories = mock(ArticleCategoryRepository.class);
    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ArticleCategoryService service = new ArticleCategoryService(categories, articles);

    @BeforeEach
    void setUp() {
        when(categories.lockForUpdate(CATEGORY)).thenReturn(Optional.of(CATEGORY));
        when(categories.findById(CATEGORY)).thenReturn(Optional.of(category("Chăm sóc", false)));
        when(categories.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("BR-BV-04: chuyên mục còn bài → 400 nêu số bài, không xóa; khóa chuyên mục trước khi đếm")
    void categoryWithArticlesCannotBeDeleted() {
        when(articles.countByCategoryId(CATEGORY)).thenReturn(3L);

        assertThatThrownBy(() -> service.delete(CATEGORY))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                    assertThat(e.getRuleId()).isEqualTo("BR-BV-04");
                    assertThat(e.getMessage()).contains("còn 3 bài viết");
                });
        InOrder order = inOrder(categories, articles);
        order.verify(categories).lockForUpdate(CATEGORY);
        order.verify(articles).countByCategoryId(CATEGORY);
        verify(categories, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("BR-BV-04: chuyên mục không còn bài (0, biên) xóa được; không có → 404 trước khi đếm")
    void emptyCategoryCanBeDeleted() {
        when(articles.countByCategoryId(CATEGORY)).thenReturn(0L);

        service.delete(CATEGORY);
        verify(categories).deleteById(CATEGORY);
        verify(categories).flush();

        when(categories.lockForUpdate(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(9L)).isInstanceOf(ResourceNotFoundException.class);
        verify(articles, never()).countByCategoryId(9L);
    }

    @Test
    @DisplayName("BR-BV-04: ẩn chuyên mục còn bài được (thay cho xóa), trả số bài hiện có")
    void categoryWithArticlesCanBeHidden() {
        ArticleCategory category = category("Chăm sóc", false);
        when(categories.findById(CATEGORY)).thenReturn(Optional.of(category));
        when(articles.countByCategoryId(CATEGORY)).thenReturn(3L);

        ArticleCategoryResponse res = service.update(CATEGORY, new UpdateArticleCategoryRequest(null, true));

        assertThat(category.isHidden()).isTrue();
        assertThat(res.isHidden()).isTrue();
        assertThat(res.articleCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("BR-BV-04: bộ lọc công khai chỉ lấy chuyên mục không ẩn")
    void publicListUsesOnlyVisibleCategories() {
        when(categories.findByHiddenFalseOrderByNameAscIdAsc()).thenReturn(List.of(category("Dinh dưỡng", false)));

        assertThat(service.listPublic()).extracting(c -> c.name()).containsExactly("Dinh dưỡng");
        verify(categories, never()).findAll();
    }

    @Test
    @DisplayName("Tạo: trùng tên (sau chuẩn hóa) hoặc trùng slug → 400, không lưu")
    void createRejectsDuplicateNameOrSlug() {
        when(categories.existsByName("Chăm sóc")).thenReturn(true);
        assertThatThrownBy(() -> service.create(new ArticleCategoryRequest("  Chăm sóc  ", "cham-soc")))
                .isInstanceOf(ContentValidationException.class).hasMessageContaining("Tên chuyên mục");

        when(categories.existsByName("Dinh dưỡng")).thenReturn(false);
        when(categories.existsBySlug("cham-soc")).thenReturn(true);
        assertThatThrownBy(() -> service.create(new ArticleCategoryRequest("Dinh dưỡng", "cham-soc")))
                .isInstanceOf(ContentValidationException.class).hasMessageContaining("Đường dẫn");
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Sửa: đổi tên trùng chuyên mục khác → 400; đặt lại đúng tên của chính nó thì hợp lệ")
    void renameChecksOtherCategoriesOnly() {
        when(categories.existsByNameAndIdNot("Dinh dưỡng", CATEGORY)).thenReturn(true);
        assertThatThrownBy(() -> service.update(CATEGORY, new UpdateArticleCategoryRequest("Dinh dưỡng", null)))
                .isInstanceOf(ContentValidationException.class);

        when(categories.existsByNameAndIdNot("Chăm sóc", CATEGORY)).thenReturn(false);
        assertThat(service.update(CATEGORY, new UpdateArticleCategoryRequest("Chăm sóc", null)).name())
                .isEqualTo("Chăm sóc");
    }

    private static ArticleCategory category(String name, boolean hidden) {
        ArticleCategory c = new ArticleCategory(name, "slug");
        ReflectionTestUtils.setField(c, "id", CATEGORY);
        c.setHidden(hidden);
        return c;
    }
}
