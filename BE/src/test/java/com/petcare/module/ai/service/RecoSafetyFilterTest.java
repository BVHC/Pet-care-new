package com.petcare.module.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.petcare.module.ai.dto.SafetyNote;
import com.petcare.module.ai.dto.SafetyNoteCode;
import com.petcare.module.ai.entity.ProfileCriteria;
import com.petcare.module.ai.service.RecoSafetyFilter.Verdict;
import com.petcare.module.customer.api.Allergen;

/**
 * Bộ lọc an toàn dị ứng (spec §0.3, BR-AI-36): kiểm vét cạn 392 cặp (8 tập dị nguyên × 49 hồ sơ sản phẩm) đối chiếu
 * oracle trực tiếp từ §0.3 và kiểm quy tắc dựng {@link SafetyNote}.
 */
class RecoSafetyFilterTest {

    private static final List<Allergen> UNIVERSE = List.of(Allergen.CHICKEN, Allergen.BEEF, Allergen.FISH);

    private static ProfileCriteria profile(Boolean edible, boolean verified, Set<Allergen> tags) {
        return new ProfileCriteria(null, null, null, null, null, List.of(), null, edible, verified, List.copyOf(tags));
    }

    /** Oracle chép từ spec §0.3, không gọi lớp đang kiểm. */
    private static boolean byAllergen(Set<Allergen> d, ProfileCriteria p) {
        return !d.isEmpty() && p != null && !Collections.disjoint(p.ingredientTags(), d);
    }

    private static boolean asUnknown(Set<Allergen> d, ProfileCriteria p) {
        return !d.isEmpty() && !byAllergen(d, p)
                && (p == null || !Boolean.FALSE.equals(p.edible()) && !p.ingredientsVerified());
    }

    private static List<Set<Allergen>> subsets(List<Allergen> items) {
        List<Set<Allergen>> out = new ArrayList<>();
        int total = 1 << items.size();
        for (int mask = 0; mask < total; mask++) {
            Set<Allergen> set = EnumSet.noneOf(Allergen.class);
            for (int i = 0; i < items.size(); i++) {
                if ((mask & (1 << i)) != 0) {
                    set.add(items.get(i));
                }
            }
            out.add(set);
        }
        return out;
    }

    @Test
    void everyAllergenSubsetTimesEveryProfileHasZeroViolationsAgainstTheOracle() {
        List<Set<Allergen>> tagSubsets = subsets(UNIVERSE);
        Map<Long, ProfileCriteria> profiles = new LinkedHashMap<>();
        List<Long> ids = new ArrayList<>();
        long nextId = 1L;
        ids.add(nextId);
        profiles.put(nextId++, null);
        for (Boolean edible : new Boolean[] {null, Boolean.TRUE, Boolean.FALSE}) {
            for (boolean verified : new boolean[] {true, false}) {
                for (Set<Allergen> tags : tagSubsets) {
                    ids.add(nextId);
                    profiles.put(nextId++, profile(edible, verified, tags));
                }
            }
        }
        assertThat(ids).hasSize(49);

        int checked = 0;
        int violations = 0;
        for (Set<Allergen> declared : tagSubsets) {
            RecoSafetyFilter.Result res = RecoSafetyFilter.apply(declared, ids, profiles);
            int expectedAllergen = 0;
            int expectedUnknown = 0;
            for (Long id : ids) {
                checked++;
                ProfileCriteria p = profiles.get(id);
                boolean expA = byAllergen(declared, p);
                boolean expU = asUnknown(declared, p);
                if (expA) {
                    expectedAllergen++;
                }
                if (expU) {
                    expectedUnknown++;
                }
                Verdict expVerdict = expA ? Verdict.HIDE_ALLERGEN : expU ? Verdict.HIDE_UNKNOWN : Verdict.SHOW;
                boolean expKeep = !(expA || expU);
                if (res.kept().contains(id) != expKeep || RecoSafetyFilter.verdict(declared, p) != expVerdict) {
                    violations++;
                }
            }
            int actualAllergen = res.notes().stream().filter(n -> n.code() == SafetyNoteCode.ALLERGEN_MATCH)
                    .mapToInt(SafetyNote::count).sum();
            int actualUnknown = res.notes().stream().filter(n -> n.code() == SafetyNoteCode.INGREDIENTS_UNKNOWN)
                    .mapToInt(SafetyNote::count).sum();
            boolean hasNoDeclared = res.notes().stream()
                    .anyMatch(n -> n.code() == SafetyNoteCode.NO_ALLERGY_DECLARED);
            if (actualAllergen != expectedAllergen || actualUnknown != expectedUnknown
                    || res.kept().size() + actualAllergen + actualUnknown != 49
                    || hasNoDeclared != declared.isEmpty()) {
                violations++;
            }
        }

        assertThat(checked).isEqualTo(392);
        assertThat(violations).isZero();
    }

    @Test
    void aNonFoodTaggedWithADeclaredAllergenIsStillHidden() {
        ProfileCriteria shampoo = profile(false, false, Set.of(Allergen.CHICKEN));
        assertThat(RecoSafetyFilter.verdict(Set.of(Allergen.CHICKEN), shampoo)).isEqualTo(Verdict.HIDE_ALLERGEN);
    }

    @Test
    void aToyMarkedNotEdibleIsShownWithoutVerifiedIngredients() {
        assertThat(RecoSafetyFilter.verdict(Set.of(Allergen.CHICKEN), profile(false, false, Set.of())))
                .isEqualTo(Verdict.SHOW);
    }

    @Test
    void aProductWithoutAProfileIsHiddenAsUnknownIngredients() {
        assertThat(RecoSafetyFilter.verdict(Set.of(Allergen.EGG), null)).isEqualTo(Verdict.HIDE_UNKNOWN);
    }

    @Test
    void notesListOnlyMatchedAllergensInEnumOrderAndCountEveryHiddenItem() {
        Map<Long, ProfileCriteria> profiles = new LinkedHashMap<>();
        profiles.put(1L, profile(true, true, Set.of(Allergen.FISH)));
        profiles.put(2L, profile(true, true, Set.of(Allergen.CHICKEN, Allergen.FISH)));
        profiles.put(3L, null);
        profiles.put(4L, profile(true, false, Set.of()));
        profiles.put(5L, profile(true, true, Set.of()));

        RecoSafetyFilter.Result r = RecoSafetyFilter.apply(
                Set.of(Allergen.FISH, Allergen.CHICKEN, Allergen.EGG),
                List.of(1L, 2L, 3L, 4L, 5L),
                profiles);

        assertThat(r.kept()).containsExactly(5L);
        assertThat(r.notes()).containsExactly(
                new SafetyNote(SafetyNoteCode.ALLERGEN_MATCH, 2, Map.of("allergens", "Gà, Cá"),
                        "Đã ẩn 2 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà, Cá"),
                new SafetyNote(SafetyNoteCode.INGREDIENTS_UNKNOWN, 2, Map.of(),
                        "Đã ẩn 2 sản phẩm chưa có thông tin thành phần"));
    }

    @Test
    void noDeclaredAllergyKeepsEverythingAndNeverClaimsSafety() {
        RecoSafetyFilter.Result r = RecoSafetyFilter.apply(Set.of(), List.of(1L, 2L), new HashMap<>());

        assertThat(r.kept()).containsExactly(1L, 2L);
        assertThat(r.notes()).containsExactly(new SafetyNote(SafetyNoteCode.NO_ALLERGY_DECLARED, 0, Map.of(),
                "Chưa có dị ứng nào được khai báo cho thú cưng này"));
        assertThat(r.notes()).allSatisfy(n -> assertThat(n.text().toLowerCase()).doesNotContain("an toàn"));
    }

    @Test
    void withAllergiesAndNothingHiddenThereIsNoNote() {
        Map<Long, ProfileCriteria> profiles = Map.of(1L, profile(true, true, Set.of()));

        RecoSafetyFilter.Result r = RecoSafetyFilter.apply(Set.of(Allergen.CHICKEN), List.of(1L), profiles);

        assertThat(r.kept()).containsExactly(1L);
        assertThat(r.notes()).isEmpty();
    }
}

