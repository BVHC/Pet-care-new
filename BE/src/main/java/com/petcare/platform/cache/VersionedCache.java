package com.petcare.platform.cache;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.type.TypeReference;

/**
 * Cache đọc nhiều ghi ít có phiên bản (docs/adr/0173). Mỗi bản cache gắn vector phiên bản của các nhóm dữ liệu nó phụ
 * thuộc, đọc <b>trước</b> khi nạp từ DB; sửa dữ liệu thì {@link #bumpAfterCommit} tăng phiên bản của nhóm sau commit,
 * nên bản cache cũ — kể cả bản được ghi muộn bởi một request đọc DB trước commit — không bao giờ được trả nữa.
 *
 * <p>Hai bean loại trừ nhau theo {@code app.cache.enabled}: {@link RedisVersionedCache} và
 * {@link PassThroughVersionedCache}.
 */
public interface VersionedCache {

    /**
     * Trả bản cache còn hiệu lực, hoặc gọi {@code loader} (nạp từ DB) rồi lưu. Exception của {@code loader} đi thẳng ra,
     * không lưu gì; {@code loader} trả {@code null} thì không lưu. Không bao giờ ném vì Redis.
     *
     * @param region      tên vùng, cũng là tag metric (ví dụ {@code public-products}, {@code auth})
     * @param key         khóa trong vùng, đã gồm mọi tham số của câu hỏi
     * @param versionKeys các nhóm dữ liệu mà kết quả phụ thuộc ({@link CacheVersions})
     */
    default <T> T getOrLoad(String region, String key, List<String> versionKeys, TypeReference<T> type,
            Supplier<T> loader) {
        return getOrLoad(region, key, versionKeys, type, loader, value -> true);
    }

    /**
     * Như trên, nhưng chỉ lưu khi {@code storeIf} đúng — ví dụ không lưu danh sách rỗng, để tham số tùy ý (id, slug
     * không tồn tại) không làm phình Redis.
     */
    <T> T getOrLoad(String region, String key, List<String> versionKeys, TypeReference<T> type, Supplier<T> loader,
            Predicate<? super T> storeIf);

    /**
     * Tăng phiên bản của nhóm sau khi transaction hiện tại commit (rollback thì không tăng); ngoài transaction thì tăng
     * ngay. Gọi nhiều lần trong một transaction chỉ tăng một lần.
     */
    void bumpAfterCommit(String versionKey);
}
