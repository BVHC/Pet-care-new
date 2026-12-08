package com.petcare.module.branch.entity;

import org.springframework.stereotype.Component;

import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

/**
 * JPA listener (docs/adr/0173): thêm / sửa / xóa {@link Branch}, {@link BranchServiceSetting}, {@link Holiday}, {@link OpeningHours} làm mới cache API công khai của nhóm
 * {@code branch} sau commit (rollback thì không). Gắn bằng {@code @EntityListeners}; module không có câu UPDATE hàng
 * loạt nào trên các bảng này nên mọi đường ghi đều qua đây.
 */
@Component
public class BranchCacheInvalidation {

    private final VersionedCache cache;

    public BranchCacheInvalidation(VersionedCache cache) {
        this.cache = cache;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    void changed(Object entity) {
        cache.bumpAfterCommit(CacheVersions.BRANCH);
    }
}
