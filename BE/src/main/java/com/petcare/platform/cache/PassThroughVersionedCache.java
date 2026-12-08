package com.petcare.platform.cache;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;

/** {@code app.cache.enabled=false} (mặc định, profile {@code test}): luôn đọc DB, không chạm Redis. */
@Component
@ConditionalOnProperty(prefix = "app.cache", name = "enabled", havingValue = "false", matchIfMissing = true)
public class PassThroughVersionedCache implements VersionedCache {

    @Override
    public <T> T getOrLoad(String region, String key, List<String> versionKeys, TypeReference<T> type,
            Supplier<T> loader, Predicate<? super T> storeIf) {
        return loader.get();
    }

    @Override
    public void bumpAfterCommit(String versionKey) {
        // không có cache thì không có gì để làm mới
    }
}
