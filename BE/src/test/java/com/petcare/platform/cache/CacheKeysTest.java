package com.petcare.platform.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.petcare.platform.model.PageResponse;

/** docs/adr/0173 D6: chỉ cache câu hỏi có số khóa hữu hạn. */
class CacheKeysTest {

    @Test
    void onlyTheFirstFivePagesUpToFiftyItemsAreCacheable() {
        assertThat(CacheKeys.cacheablePage(0, 20)).isTrue();
        assertThat(CacheKeys.cacheablePage(4, 50)).isTrue();
        assertThat(CacheKeys.cacheablePage(5, 20)).isFalse();
        assertThat(CacheKeys.cacheablePage(-1, 20)).isFalse();
        assertThat(CacheKeys.cacheablePage(0, 51)).isFalse();
        assertThat(CacheKeys.cacheablePage(0, 0)).isFalse();
    }

    @Test
    void onlySafeShortTokensAreCacheable() {
        assertThat(CacheKeys.isToken(null)).isTrue();
        assertThat(CacheKeys.isToken("cham-soc_meo-2")).isTrue();
        assertThat(CacheKeys.isToken("")).isFalse();
        assertThat(CacheKeys.isToken("có dấu")).isFalse();
        assertThat(CacheKeys.isToken("a|b")).isFalse();
        assertThat(CacheKeys.isToken("x".repeat(81))).isFalse();
    }

    @Test
    void emptyResultsAreNotStored() {
        assertThat(CacheKeys.nonEmpty(List.of())).isFalse();
        assertThat(CacheKeys.nonEmpty(List.of(1))).isTrue();
        assertThat(CacheKeys.nonEmpty(new PageResponse<>(List.of(), 0, 20, 0, 0))).isFalse();
        assertThat(CacheKeys.nonEmpty("value")).isTrue();
    }

    @Test
    void keysJoinPartsAndMarkNulls() {
        assertThat(CacheKeys.of("2026-12-06", null, 3L, 0, 20)).isEqualTo("2026-12-06|-|3|0|20");
    }
}
