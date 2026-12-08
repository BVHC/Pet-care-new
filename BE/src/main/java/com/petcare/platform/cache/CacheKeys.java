package com.petcare.platform.cache;

import java.util.Collection;
import java.util.StringJoiner;
import java.util.regex.Pattern;

import com.petcare.platform.model.PageResponse;

/**
 * Quy tắc khóa cho API công khai (docs/adr/0173 D6): khóa gồm mọi tham số; chỉ cache những câu hỏi có số khóa hữu hạn,
 * để tham số tùy ý không làm phình Redis (Redis {@code volatile-ttl} sẽ đá khóa rate limit trước).
 */
public final class CacheKeys {

    /** Chỉ cache 5 trang đầu ... */
    public static final int MAX_CACHED_PAGE = 4;
    /** ... với cỡ trang tối đa 50. */
    public static final int MAX_CACHED_SIZE = 50;

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{1,80}");

    private CacheKeys() {
    }

    /** Ghép tham số thành khóa; {@code null} thành {@code -}. Chuỗi phải qua {@link #isToken} trước. */
    public static String of(Object... parts) {
        StringJoiner key = new StringJoiner("|");
        for (Object part : parts) {
            key.add(part == null ? "-" : part.toString());
        }
        return key.toString();
    }

    public static boolean cacheablePage(int page, int size) {
        return page >= 0 && page <= MAX_CACHED_PAGE && size >= 1 && size <= MAX_CACHED_SIZE;
    }

    /** Slug / mã trang: chỉ ký tự an toàn, ≤ 80; chuỗi khác (tìm kiếm tự do, ký tự lạ) không cache. */
    public static boolean isToken(String value) {
        return value == null || TOKEN.matcher(value).matches();
    }

    /** Không lưu danh sách / trang rỗng (id hoặc slug không tồn tại cũng cho kết quả rỗng). */
    public static boolean nonEmpty(Object value) {
        return switch (value) {
            case Collection<?> c -> !c.isEmpty();
            case PageResponse<?> p -> !p.content().isEmpty();
            default -> true;
        };
    }
}
