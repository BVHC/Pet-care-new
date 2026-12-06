package com.petcare.platform.cache;

/**
 * Tên nhóm phiên bản dùng chung (docs/adr/0173). Một nhóm = một tập bảng; sửa bất kỳ dòng nào của nhóm thì mọi bản cache
 * phụ thuộc nhóm đó hết hiệu lực.
 */
public final class CacheVersions {

    /** Sản phẩm, loại sản phẩm, dịch vụ, loại chuồng. */
    public static final String CATALOG = "catalog";
    /** Chi nhánh, giờ mở cửa, dịch vụ theo chi nhánh. */
    public static final String BRANCH = "branch";
    /** Số lượng lô và hàng giữ cho đơn online (trường "chi nhánh còn hàng" của sản phẩm). */
    public static final String STOCK = "stock";
    /** Bài viết, chuyên mục, nội dung trang. */
    public static final String CONTENT = "content";

    private CacheVersions() {
    }

    /** Mọi phiên của một tài khoản: tài khoản, hồ sơ nhân viên, các dòng {@code sessions}. */
    public static String account(long accountId) {
        return "acct:" + accountId;
    }
}
