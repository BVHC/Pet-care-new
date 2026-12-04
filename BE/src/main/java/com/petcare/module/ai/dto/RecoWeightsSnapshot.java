package com.petcare.module.ai.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/** Ảnh chụp trọng số hiệu lực lúc tính điểm gợi ý (BR-AI-37, docs/adr/0166). */
public record RecoWeightsSnapshot(
        @Schema(example = "0.5", requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal wA,

        @Schema(example = "0.3", requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal wH,

        @Schema(example = "0.2", requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal wP,

        @Schema(description = "Chỉ có khi áp thành phần mua chung", example = "0.2", nullable = true) BigDecimal wC) {
}

