package com.petcare.module.ai.service;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.petcare.module.ai.dto.ReasonCode;
import com.petcare.module.ai.dto.ReasonRef;
import com.petcare.module.customer.api.Species;

/**
 * Dựng mã lý do có cấu trúc và câu tiếng Việt từ đúng dữ kiện đầu vào (BR-AI-22, BR-AI-37, docs/adr/0166).
 * Giữ nguyên từng ký tự của câu mẫu cũ để kết quả và test trước đó không đổi.
 */
public final class RecoReasonGenerator {

    private RecoReasonGenerator() {
    }

    public static ReasonRef generic() {
        return new ReasonRef(ReasonCode.GENERIC, Map.of());
    }

    public static ReasonRef speciesMatch(Species species) {
        return new ReasonRef(ReasonCode.SPECIES_MATCH, Map.of("species", speciesWord(species)));
    }

    public static ReasonRef ageRange(Integer minWeeks, Integer maxWeeks) {
        Map<String, String> params = new LinkedHashMap<>();
        if (minWeeks != null) {
            params.put("minWeeks", String.valueOf(minWeeks));
        }
        if (maxWeeks != null) {
            params.put("maxWeeks", String.valueOf(maxWeeks));
        }
        return new ReasonRef(ReasonCode.AGE_RANGE, Collections.unmodifiableMap(params));
    }

    public static ReasonRef weightRange(BigDecimal minKg, BigDecimal maxKg) {
        Map<String, String> params = new LinkedHashMap<>();
        if (minKg != null) {
            params.put("minKg", kg(minKg));
        }
        if (maxKg != null) {
            params.put("maxKg", kg(maxKg));
        }
        return new ReasonRef(ReasonCode.WEIGHT_RANGE, Collections.unmodifiableMap(params));
    }

    public static ReasonRef breedMatch(String keyword) {
        return new ReasonRef(ReasonCode.BREED_MATCH, Map.of("breed", keyword.trim()));
    }

    public static ReasonRef kennelMaxWeight(BigDecimal maxKg) {
        return new ReasonRef(ReasonCode.KENNEL_MAX_WEIGHT, Map.of("maxKg", kg(maxKg)));
    }

    public static ReasonRef serviceDue(long days) {
        return new ReasonRef(ReasonCode.SERVICE_DUE, Map.of("days", String.valueOf(days)));
    }

    public static ReasonRef serviceRecent(long days) {
        return new ReasonRef(ReasonCode.SERVICE_RECENT, Map.of("days", String.valueOf(days)));
    }

    public static ReasonRef usedOtherGrooming() {
        return new ReasonRef(ReasonCode.USED_OTHER_GROOMING, Map.of());
    }

    public static ReasonRef stayedSameKennel() {
        return new ReasonRef(ReasonCode.STAYED_SAME_KENNEL, Map.of());
    }

    public static ReasonRef stayedBefore() {
        return new ReasonRef(ReasonCode.STAYED_BEFORE, Map.of());
    }

    public static ReasonRef productDue(long days) {
        return new ReasonRef(ReasonCode.PRODUCT_DUE, Map.of("days", String.valueOf(days)));
    }

    public static ReasonRef sameCategory() {
        return new ReasonRef(ReasonCode.SAME_CATEGORY, Map.of());
    }

    public static ReasonRef coPurchase(long anchorId, String anchorName) {
        return new ReasonRef(ReasonCode.CO_PURCHASE,
                Map.of("anchorId", String.valueOf(anchorId), "anchorName", anchorName));
    }

    public static ReasonRef cohortPopular(String cohort) {
        return new ReasonRef(ReasonCode.COHORT_POPULAR, Map.of("cohort", cohort));
    }

    public static ReasonRef recentlyPopular() {
        return new ReasonRef(ReasonCode.RECENTLY_POPULAR, Map.of());
    }

    public static String render(ReasonRef ref) {
        Map<String, String> p = ref.params();
        return switch (ref.code()) {
            case GENERIC -> "Phù hợp chung";
            case SPECIES_MATCH -> "Phù hợp với " + p.get("species");
            case AGE_RANGE -> renderAgeRange(p.get("minWeeks"), p.get("maxWeeks"));
            case WEIGHT_RANGE -> renderWeightRange(p.get("minKg"), p.get("maxKg"));
            case BREED_MATCH -> "Phù hợp giống " + p.get("breed");
            case KENNEL_MAX_WEIGHT -> "Chuồng dành cho thú tới " + p.get("maxKg") + " kg";
            case SERVICE_DUE -> "Đã " + p.get("days") + " ngày kể từ lần dùng gần nhất";
            case SERVICE_RECENT -> "Đã dùng cách đây " + p.get("days") + " ngày";
            case USED_OTHER_GROOMING -> "Bé từng dùng dịch vụ thẩm mỹ khác";
            case STAYED_SAME_KENNEL -> "Bé từng ở loại chuồng này";
            case STAYED_BEFORE -> "Bé từng lưu trú tại cửa hàng";
            case PRODUCT_DUE -> "Đã " + p.get("days") + " ngày kể từ lần mua gần nhất, đến lúc mua lại";
            case SAME_CATEGORY -> "Bạn từng mua sản phẩm cùng danh mục";
            case CO_PURCHASE -> "Khách mua " + p.get("anchorName") + " thường mua thêm";
            case COHORT_POPULAR -> "Nhiều chủ " + p.get("cohort") + " chọn";
            case RECENTLY_POPULAR -> "Được nhiều khách mua gần đây";
        };
    }

    static String speciesWord(Species species) {
        return switch (species) {
            case DOG -> "chó";
            case CAT -> "mèo";
            case OTHER -> "thú cưng loài khác";
        };
    }

    static String kg(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String renderAgeRange(String min, String max) {
        if (min != null && max != null) {
            return "Phù hợp độ tuổi " + min + "–" + max + " tuần";
        }
        return min != null ? "Phù hợp từ " + min + " tuần tuổi" : "Phù hợp tới " + max + " tuần tuổi";
    }

    private static String renderWeightRange(String minKg, String maxKg) {
        if (minKg != null && maxKg != null) {
            return "Phù hợp cân nặng " + minKg + "–" + maxKg + " kg";
        }
        return minKg != null ? "Phù hợp từ " + minKg + " kg" : "Phù hợp tới " + maxKg + " kg";
    }
}

