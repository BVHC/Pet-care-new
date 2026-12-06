package com.petcare.module.content.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.petcare.module.content.dto.PageContentResponse;
import com.petcare.module.content.dto.PublicArticleCardResponse;
import com.petcare.module.content.dto.PublicArticleCategoryResponse;
import com.petcare.module.content.dto.PublicArticleResponse;
import com.petcare.platform.cache.CacheKeys;
import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;
import com.petcare.platform.model.PageResponse;

/**
 * Cache của {@code GET /api/public/pages/{key}}, {@code /article-categories}, {@code /articles[/{slug}]}
 * (docs/adr/0173), ngoài transaction của các service nội dung. Slug / mã trang lạ không cache (lỗi 404 đi thẳng ra,
 * danh sách rỗng không lưu).
 */
@Service
public class PublicContentCache {

    private static final List<String> VERSIONS = List.of(CacheVersions.CONTENT);
    private static final TypeReference<PageContentResponse> PAGE = new TypeReference<>() {
    };
    private static final TypeReference<List<PublicArticleCategoryResponse>> CATEGORY_LIST = new TypeReference<>() {
    };
    private static final TypeReference<PageResponse<PublicArticleCardResponse>> ARTICLE_PAGE =
            new TypeReference<>() {
            };
    private static final TypeReference<PublicArticleResponse> ARTICLE = new TypeReference<>() {
    };

    private final PageContentService pages;
    private final ArticleCategoryService categories;
    private final PublicArticleService articles;
    private final VersionedCache cache;

    public PublicContentCache(PageContentService pages, ArticleCategoryService categories,
            PublicArticleService articles, VersionedCache cache) {
        this.pages = pages;
        this.categories = categories;
        this.articles = articles;
        this.cache = cache;
    }

    public PageContentResponse getPage(String key) {
        if (!CacheKeys.isToken(key)) {
            return pages.getPublic(key);
        }
        return cache.getOrLoad("public-page", key, VERSIONS, PAGE, () -> pages.getPublic(key));
    }

    public List<PublicArticleCategoryResponse> listCategories() {
        return cache.getOrLoad("public-article-categories", "all", VERSIONS, CATEGORY_LIST, categories::listPublic);
    }

    public PageResponse<PublicArticleCardResponse> listArticles(String categorySlug, int page, int size) {
        if (!CacheKeys.isToken(categorySlug) || !CacheKeys.cacheablePage(page, size)) {
            return articles.list(categorySlug, page, size);
        }
        return cache.getOrLoad("public-articles", CacheKeys.of(categorySlug, page, size), VERSIONS, ARTICLE_PAGE,
                () -> articles.list(categorySlug, page, size), CacheKeys::nonEmpty);
    }

    public PublicArticleResponse getArticle(String slug) {
        if (!CacheKeys.isToken(slug)) {
            return articles.get(slug);
        }
        return cache.getOrLoad("public-article", slug, VERSIONS, ARTICLE, () -> articles.get(slug));
    }
}
