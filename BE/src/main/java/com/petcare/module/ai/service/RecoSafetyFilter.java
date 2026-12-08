package com.petcare.module.ai.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.petcare.module.ai.dto.SafetyNote;
import com.petcare.module.ai.dto.SafetyNoteCode;
import com.petcare.module.ai.entity.ProfileCriteria;
import com.petcare.module.customer.api.Allergen;

/**
 * Bộ lọc cứng dị ứng cho ứng viên {@code PRODUCT} (spec §0.3, BR-AI-36, docs/adr/0165). Chạy trước
 * {@link RecoAttributes}; thứ tự: trùng dị nguyên (kể cả khi {@code edible = false}) → thành phần chưa rõ → hiện.
 */
final class RecoSafetyFilter {

    enum Verdict {
        SHOW,
        HIDE_ALLERGEN,
        HIDE_UNKNOWN
    }

    record Result(List<Long> kept, List<SafetyNote> notes) {
    }

    private RecoSafetyFilter() {
    }

    static Verdict verdict(Set<Allergen> allergens, ProfileCriteria profile) {
        if (allergens.isEmpty()) {
            return Verdict.SHOW;
        }
        if (profile != null && !Collections.disjoint(profile.ingredientTags(), allergens)) {
            return Verdict.HIDE_ALLERGEN;
        }
        if (profile == null || (!Boolean.FALSE.equals(profile.edible()) && !profile.ingredientsVerified())) {
            return Verdict.HIDE_UNKNOWN;
        }
        return Verdict.SHOW;
    }

    static Result apply(Set<Allergen> allergens, List<Long> productIds, Map<Long, ProfileCriteria> profiles) {
        if (allergens.isEmpty()) {
            return new Result(List.copyOf(productIds), List.of(new SafetyNote(SafetyNoteCode.NO_ALLERGY_DECLARED, 0,
                    Map.of(), "Chưa có dị ứng nào được khai báo cho thú cưng này")));
        }
        List<Long> kept = new ArrayList<>();
        int allergenCount = 0;
        int unknownCount = 0;
        Set<Allergen> matched = EnumSet.noneOf(Allergen.class);
        for (Long id : productIds) {
            ProfileCriteria profile = profiles.get(id);
            switch (verdict(allergens, profile)) {
                case SHOW -> kept.add(id);
                case HIDE_ALLERGEN -> {
                    allergenCount++;
                    for (Allergen tag : profile.ingredientTags()) {
                        if (allergens.contains(tag)) {
                            matched.add(tag);
                        }
                    }
                }
                case HIDE_UNKNOWN -> unknownCount++;
            }
        }
        List<SafetyNote> notes = new ArrayList<>(2);
        if (allergenCount > 0) {
            String labels = matched.stream().map(Allergen::label).collect(Collectors.joining(", "));
            notes.add(new SafetyNote(SafetyNoteCode.ALLERGEN_MATCH, allergenCount, Map.of("allergens", labels),
                    "Đã ẩn " + allergenCount + " sản phẩm có thành phần trùng dị ứng đã khai báo: " + labels));
        }
        if (unknownCount > 0) {
            notes.add(new SafetyNote(SafetyNoteCode.INGREDIENTS_UNKNOWN, unknownCount, Map.of(),
                    "Đã ẩn " + unknownCount + " sản phẩm chưa có thông tin thành phần"));
        }
        return new Result(List.copyOf(kept), List.copyOf(notes));
    }
}

