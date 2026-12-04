package com.petcare.module.ai.dto;

import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Ghi chú bộ lọc dị ứng trong phản hồi gợi ý sản phẩm (BR-AI-36, docs/adr/0165). Không bao giờ khẳng định "an toàn".
 */
public record SafetyNote(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        SafetyNoteCode code,

        @Schema(example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
        int count,

        @Schema(example = "{\"allergens\":\"Gà, Cá\"}",
                description = "ALLERGEN_MATCH: allergens = nhãn dị nguyên khớp; mã khác: rỗng",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, String> params,

        @Schema(example = "Đã ẩn 2 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà, Cá",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String text) {
}

