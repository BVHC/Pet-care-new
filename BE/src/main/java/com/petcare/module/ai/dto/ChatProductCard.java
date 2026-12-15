package com.petcare.module.ai.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Thẻ sản phẩm đính kèm trong câu trả lời chatbot. */
public record ChatProductCard(
        @Schema(example = "101", requiredMode = Schema.RequiredMode.REQUIRED) Long productId,
        @Schema(example = "Hạt Royal Canin Puppy", requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(example = "250000", requiredMode = Schema.RequiredMode.REQUIRED) long price,
        @Schema(nullable = true) String imageUrl,
        @Schema(nullable = true) String reason) {
}

