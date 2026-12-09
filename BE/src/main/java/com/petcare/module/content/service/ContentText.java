package com.petcare.module.content.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Hàm thuần xử lý chữ của module content. Độ dài đếm theo code point để khớp {@code char_length} của CHECK trong
 * Postgres (emoji là 1, không phải 2 như {@code String.length()}); chữ có dấu chuẩn hóa NFC trước khi đếm và lưu.
 */
final class ContentText {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_HYPHENS = Pattern.compile("^-+|-+$");

    private ContentText() {
    }

    /** NFC rồi {@code strip()}; {@code null} giữ nguyên. */
    static String normalize(String text) {
        return text == null ? null : Normalizer.normalize(text, Normalizer.Form.NFC).strip();
    }

    static int codePoints(String text) {
        return text.codePointCount(0, text.length());
    }

    /** Thoát {@code \}, {@code %}, {@code _} để dùng trong {@code LIKE ... ESCAPE '\'}. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** Giả định A2 của T32: chữ thường, số, gạch ngang đơn giữa các nhóm. */
    static boolean isSlug(String slug) {
        return SLUG.matcher(slug).matches();
    }

    /** Chuyển tiêu đề tiếng Việt sang slug tối đa 240 ký tự (chừa chỗ hậu tố trùng {@code -2}, {@code -3}…). */
    static String slugify(String title) {
        if (title == null) {
            return "bai-viet";
        }
        String folded = title.replace('đ', 'd').replace('Đ', 'D');
        folded = Normalizer.normalize(folded, Normalizer.Form.NFD);
        folded = DIACRITICS.matcher(folded).replaceAll("").toLowerCase(Locale.ROOT);
        folded = NON_ALNUM.matcher(folded).replaceAll("-");
        folded = EDGE_HYPHENS.matcher(folded).replaceAll("");
        if (folded.isEmpty()) {
            return "bai-viet";
        }
        if (folded.length() > 240) {
            folded = EDGE_HYPHENS.matcher(folded.substring(0, 240)).replaceAll("");
        }
        return folded.isEmpty() ? "bai-viet" : folded;
    }

    /** Rút gọn tên khách cho bình luận công khai (BR-BV-08, ADR-0139): "Nguyễn Văn An" → "N. V. An". */
    static String abbreviateAuthorName(String fullName) {
        String normalized = normalize(fullName);
        if (normalized == null || normalized.isEmpty()) {
            return "Khách hàng";
        }
        String[] words = normalized.split("\\s+");
        if (words.length == 1) {
            return words[0];
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words.length - 1; i++) {
            int cp = words[i].codePointAt(0);
            out.appendCodePoint(Character.toUpperCase(cp)).append(". ");
        }
        out.append(words[words.length - 1]);
        return out.toString();
    }
}
