package com.petcare.module.catalog.entity;

import org.springframework.stereotype.Component;

import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

/**
 * JPA listener (docs/adr/0173): thêm / sửa / xóa {@link Product}, {@link ProductCategory}, {@link Service}, {@link KennelType} làm mới cache API công khai của nhóm
 * {@code catalog} sau commit (rollback thì không). Gắn bằng {@code @EntityListeners}; module không có câu UPDATE hàng
 * loạt nào trên các bảng này nên mọi đường ghi đều qua đây.
 */
@Component
public class CatalogCacheInvalidation {

    private final VersionedCache cache;

    public CatalogCacheInvalidation(VersionedCache cache) {
        this.cache = cache;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    void changed(Object entity) {
        cache.bumpAfterCommit(CacheVersions.CATALOG);
    }
}
