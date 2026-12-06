package com.petcare.module.identity.entity;

import org.springframework.stereotype.Component;

import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

/**
 * JPA listener của {@link Account} và {@link StaffProfile} (docs/adr/0173): mọi lần ghi vai trò, trạng thái, cờ khóa,
 * {@code must_change_password}, email hay chi nhánh làm mới cache tra phiên của tài khoản sau commit, nên khóa / vô hiệu
 * hóa / đổi vai trò / chuyển chi nhánh có hiệu lực ngay ở request kế tiếp. Bắt mọi đường ghi qua entity; câu UPDATE
 * hàng loạt trên {@code sessions} tự làm mới ở {@code SessionService}.
 */
@Component
public class AccountCacheInvalidation {

    private final VersionedCache cache;

    public AccountCacheInvalidation(VersionedCache cache) {
        this.cache = cache;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    void changed(Object entity) {
        Long accountId = switch (entity) {
            case Account account -> account.getId();
            case StaffProfile profile -> profile.getAccountId();
            default -> null;
        };
        if (accountId != null) {
            cache.bumpAfterCommit(CacheVersions.account(accountId));
        }
    }
}
