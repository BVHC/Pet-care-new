package com.petcare.module.branch.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.petcare.module.branch.dto.PublicBranchResponse;
import com.petcare.platform.cache.CacheKeys;
import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;

/**
 * Cache của {@code GET /api/public/branches[/{branchId}]} (docs/adr/0173), ngoài transaction của
 * {@link PublicBranchService}. Khóa có ngày hôm nay: giờ mở cửa hiển thị là phiên bản có hiệu lực tới hôm nay.
 */
@Service
public class PublicBranchCache {

    private static final List<String> VERSIONS = List.of(CacheVersions.BRANCH);
    private static final TypeReference<List<PublicBranchResponse>> BRANCH_LIST = new TypeReference<>() {
    };
    private static final TypeReference<PublicBranchResponse> BRANCH = new TypeReference<>() {
    };

    private final PublicBranchService branches;
    private final VersionedCache cache;
    private final Clock clock;

    public PublicBranchCache(PublicBranchService branches, VersionedCache cache, Clock clock) {
        this.branches = branches;
        this.cache = cache;
        this.clock = clock;
    }

    public List<PublicBranchResponse> list(Boolean acceptsAfterHoursEmergency) {
        return cache.getOrLoad("public-branches", CacheKeys.of(LocalDate.now(clock), acceptsAfterHoursEmergency),
                VERSIONS, BRANCH_LIST, () -> branches.list(acceptsAfterHoursEmergency));
    }

    public PublicBranchResponse get(Long branchId) {
        return cache.getOrLoad("public-branch", CacheKeys.of(LocalDate.now(clock), branchId), VERSIONS, BRANCH,
                () -> branches.get(branchId));
    }
}
