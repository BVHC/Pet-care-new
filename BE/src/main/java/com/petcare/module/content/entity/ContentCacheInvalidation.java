package com.petcare.module.content.entity;

import org.springframework.stereotype.Component;

import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

/**
 * JPA listener (docs/adr/0173): thêm / sửa / xóa {@link Article}, {@link ArticleCategory}, {@link PageContent} làm mới cache API công khai của nhóm
 * {@code content} sau commit (rollback thì không). Gắn bằng {@code @EntityListeners}; module không có câu UPDATE hàng
 * loạt nào trên các bảng này nên mọi đường ghi đều qua đây.
 */
@Component
public class ContentCacheInvalidation {

    private final VersionedCache cache;

    public ContentCacheInvalidation(VersionedCache cache) {
        this.cache = cache;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    void changed(Object entity) {
        cache.bumpAfterCommit(CacheVersions.CONTENT);
    }
}
