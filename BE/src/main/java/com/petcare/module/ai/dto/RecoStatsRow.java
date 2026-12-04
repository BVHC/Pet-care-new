package com.petcare.module.ai.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/** Một dòng thống kê hiệu quả gợi ý theo nhóm và phiên bản thuật toán (BR-AI-38, docs/adr/0167). */
public record RecoStatsRow(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RecoGroup group,

        @Schema(example = "reco-v2.0", requiredMode = Schema.RequiredMode.REQUIRED) String algorithmVersion,

        @Schema(example = "20", requiredMode = Schema.RequiredMode.REQUIRED) long shown,

        @Schema(example = "5", requiredMode = Schema.RequiredMode.REQUIRED) long clicked,

        @Schema(example = "2", requiredMode = Schema.RequiredMode.REQUIRED) long dismissed,

        @Schema(example = "3", requiredMode = Schema.RequiredMode.REQUIRED) long addedToCart,

        @Schema(description = "clicked / shown, làm tròn 4 chữ số thập phân", example = "0.25",
                requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal ctr,

        @Schema(description = "dismissed / shown, làm tròn 4 chữ số thập phân", example = "0.1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal dismissRate,

        @Schema(description = "addedToCart / shown (0 cho GROOMING / BOARDING)", example = "0.15",
                requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal addToCartRate) {
}

