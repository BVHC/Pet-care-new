package com.petcare.module.catalog.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.petcare.module.catalog.api.ServiceGroup;
import com.petcare.module.catalog.dto.ProductCategoryResponse;
import com.petcare.module.catalog.dto.PublicProductResponse;
import com.petcare.module.catalog.dto.PublicServiceResponse;
import com.petcare.platform.cache.CacheKeys;
import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;
import com.petcare.platform.model.PageResponse;

/**
 * Cache của catalog-v1 #19–22 (docs/adr/0173), đứng <b>ngoài</b> transaction của {@link PublicCatalogService}: trúng cache
 * thì không mở transaction, không lấy kết nối DB. Phản hồi y hệt service; lỗi 404 không cache. Sản phẩm phụ thuộc cả
 * tồn kho ("chi nhánh còn hàng") nên mang phiên bản {@code stock}; khóa có ngày hôm nay vì lô hết hạn theo ngày.
 */
@Service
public class PublicCatalogCache {

    private static final List<String> SERVICES = List.of(CacheVersions.CATALOG, CacheVersions.BRANCH);
    private static final List<String> CATEGORIES = List.of(CacheVersions.CATALOG);
    private static final List<String> PRODUCTS =
            List.of(CacheVersions.CATALOG, CacheVersions.BRANCH, CacheVersions.STOCK);

    private static final TypeReference<List<PublicServiceResponse>> SERVICE_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<ProductCategoryResponse>> CATEGORY_LIST = new TypeReference<>() {
    };
    private static final TypeReference<PageResponse<PublicProductResponse>> PRODUCT_PAGE = new TypeReference<>() {
    };
    private static final TypeReference<PublicProductResponse> PRODUCT = new TypeReference<>() {
    };

    private final PublicCatalogService catalog;
    private final VersionedCache cache;
    private final Clock clock;

    public PublicCatalogCache(PublicCatalogService catalog, VersionedCache cache, Clock clock) {
        this.catalog = catalog;
        this.cache = cache;
        this.clock = clock;
    }

    public List<PublicServiceResponse> listServices(ServiceGroup group, Long branchId) {
        return cache.getOrLoad("public-services", CacheKeys.of(group, branchId), SERVICES, SERVICE_LIST,
                () -> catalog.listServices(group, branchId), CacheKeys::nonEmpty);
    }

    public List<ProductCategoryResponse> listCategories() {
        return cache.getOrLoad("public-categories", "all", CATEGORIES, CATEGORY_LIST, catalog::listCategories);
    }

    public PageResponse<PublicProductResponse> listProducts(String q, Long categoryId, Long branchId, int page,
            int size) {
        if (q != null || !CacheKeys.cacheablePage(page, size)) {
            return catalog.listProducts(q, categoryId, branchId, page, size);
        }
        return cache.getOrLoad("public-products", CacheKeys.of(today(), categoryId, branchId, page, size), PRODUCTS,
                PRODUCT_PAGE, () -> catalog.listProducts(null, categoryId, branchId, page, size), CacheKeys::nonEmpty);
    }

    public PublicProductResponse getProduct(Long productId) {
        return cache.getOrLoad("public-product", CacheKeys.of(today(), productId), PRODUCTS, PRODUCT,
                () -> catalog.getProduct(productId));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
