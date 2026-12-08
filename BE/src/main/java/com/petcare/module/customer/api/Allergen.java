package com.petcare.module.customer.api;

/**
 * Dị nguyên khai cho thú cưng và nhãn thành phần của sản phẩm (BR-KH-15, BR-AI-36): từ vựng duy nhất của cả hai phía.
 * Thứ tự khai báo = thứ tự hiển thị và sắp xếp. Mã khớp CHECK của V69.
 */
public enum Allergen {
    CHICKEN("Gà"), BEEF("Bò"), PORK("Heo"), FISH("Cá"), LAMB("Cừu"), DAIRY("Sữa"), EGG("Trứng"), WHEAT("Lúa mì"),
    CORN("Ngô"), SOY("Đậu nành");

    private final String label;

    Allergen(String label) {
        this.label = label;
    }

    /** Nhãn tiếng Việt dùng trong câu {@code safetyNotes}. */
    public String label() {
        return label;
    }
}
