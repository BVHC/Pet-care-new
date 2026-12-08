package com.petcare.module.ai.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.petcare.module.sales.api.OrderQueryApi.CoPurchaseStat;

/**
 * Thành phần đồng xuất hiện C của nhóm PRODUCT (UC92 S6, BR-AI-40, docs/adr/0169): với mỗi sản phẩm ứng viên
 * {@code other}, lấy giá trị {@code sharedOrders / anchorOrders} lớn nhất theo các sản phẩm {@code anchor} đã mua (cùng
 * loài hoặc chưa gắn loài) có {@code sharedOrders >= minSupport}.
 */
final class CoPurchaseScorer {

    private static final MathContext MC = MathContext.DECIMAL64;

    record Hit(long anchorId, String anchorName, BigDecimal c, long sharedOrders) {
    }

    private CoPurchaseScorer() {
    }

    static Map<Long, Hit> score(Set<Long> validAnchors, List<CoPurchaseStat> stats, Map<Long, String> anchorNames,
            int minSupport) {
        if (validAnchors.isEmpty() || stats.isEmpty() || minSupport < 1) {
            return Map.of();
        }
        Map<Long, Hit> best = new HashMap<>();
        for (CoPurchaseStat stat : stats) {
            Long anchorId = stat.anchorProductId();
            Long otherId = stat.otherProductId();
            if (anchorId == null || otherId == null || anchorId.equals(otherId)
                    || !validAnchors.contains(anchorId)) {
                continue;
            }
            if (stat.sharedOrders() < minSupport || stat.anchorOrders() <= 0) {
                continue;
            }
            String anchorName = anchorNames.get(anchorId);
            if (anchorName == null || anchorName.isBlank()) {
                continue;
            }
            BigDecimal c = BigDecimal.valueOf(stat.sharedOrders())
                    .divide(BigDecimal.valueOf(stat.anchorOrders()), MC);
            Hit candidate = new Hit(anchorId, anchorName, c, stat.sharedOrders());
            best.merge(otherId, candidate, CoPurchaseScorer::pickBetter);
        }
        return best;
    }

    private static Hit pickBetter(Hit current, Hit candidate) {
        int cmp = candidate.c().compareTo(current.c());
        if (cmp != 0) {
            return cmp > 0 ? candidate : current;
        }
        int supCmp = Long.compare(candidate.sharedOrders(), current.sharedOrders());
        if (supCmp != 0) {
            return supCmp > 0 ? candidate : current;
        }
        return candidate.anchorId() < current.anchorId() ? candidate : current;
    }
}

