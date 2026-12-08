package com.petcare.module.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.petcare.module.sales.api.OrderQueryApi.CoPurchaseStat;

/**
 * S6 đồng xuất hiện C (BR-AI-40, docs/adr/0169): ngưỡng minSupport, loại self-pair & anchor ngoài tập hợp lệ, và tie-break.
 */
class CoPurchaseScorerTest {

    @Test
    void respectsMinSupportThresholdAndExcludesInvalidAnchors() {
        Set<Long> validAnchors = Set.of(10L, 11L);
        Map<Long, String> names = Map.of(10L, "Hạt A", 11L, "Hạt B", 12L, "Hạt Mèo");
        List<CoPurchaseStat> stats = List.of(
                new CoPurchaseStat(10L, 10L, 5L, 10L), // self-pair -> bỏ
                new CoPurchaseStat(12L, 20L, 4L, 4L), // anchor 12 ngoài validAnchors -> bỏ
                new CoPurchaseStat(10L, 21L, 2L, 10L), // shared 2 < minSupport 3 -> bỏ
                new CoPurchaseStat(10L, 22L, 3L, 6L) // shared 3 == minSupport 3 -> nhận (c = 0.5)
        );

        Map<Long, CoPurchaseScorer.Hit> hits = CoPurchaseScorer.score(validAnchors, stats, names, 3);

        assertThat(hits).containsOnlyKeys(22L);
        CoPurchaseScorer.Hit hit = hits.get(22L);
        assertThat(hit.anchorId()).isEqualTo(10L);
        assertThat(hit.anchorName()).isEqualTo("Hạt A");
        assertThat(hit.sharedOrders()).isEqualTo(3L);
        assertThat(hit.c()).isEqualByComparingTo(new BigDecimal("0.5"));
    }

    @Test
    void picksHighestRatioThenHigherSupportThenSmallerAnchorId() {
        Set<Long> validAnchors = Set.of(10L, 11L, 12L);
        Map<Long, String> names = Map.of(10L, "A10", 11L, "A11", 12L, "A12");

        // other=30: anchor 11 có c=0.6 (3/5) > anchor 10 có c=0.5 (4/8)
        // other=31: cùng c=0.5 -> ưu tiên sharedOrders cao hơn (12 có 6/12 > 10 có 3/6)
        // other=32: cùng c=0.5 và cùng sharedOrders=4 -> ưu tiên anchorId nhỏ hơn (10 < 11)
        List<CoPurchaseStat> stats = List.of(
                new CoPurchaseStat(10L, 30L, 4L, 8L),
                new CoPurchaseStat(11L, 30L, 3L, 5L),
                new CoPurchaseStat(10L, 31L, 3L, 6L),
                new CoPurchaseStat(12L, 31L, 6L, 12L),
                new CoPurchaseStat(11L, 32L, 4L, 8L),
                new CoPurchaseStat(10L, 32L, 4L, 8L));

        Map<Long, CoPurchaseScorer.Hit> hits = CoPurchaseScorer.score(validAnchors, stats, names, 3);

        assertThat(hits.get(30L).anchorId()).isEqualTo(11L);
        assertThat(hits.get(31L).anchorId()).isEqualTo(12L);
        assertThat(hits.get(32L).anchorId()).isEqualTo(10L);
    }

    @Test
    void returnsEmptyWhenNoValidAnchorsOrInvalidSupport() {
        assertThat(CoPurchaseScorer.score(Set.of(), List.of(new CoPurchaseStat(1L, 2L, 5L, 5L)), Map.of(1L, "A"), 3))
                .isEmpty();
        assertThat(CoPurchaseScorer.score(Set.of(1L), List.of(new CoPurchaseStat(1L, 2L, 5L, 5L)), Map.of(1L, "A"), 0))
                .isEmpty();
    }
}
