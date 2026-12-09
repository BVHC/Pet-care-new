package com.petcare.module.ai.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Sản phẩm thường mua kèm hoặc tương tự hiển thị tại trang chi tiết sản phẩm ({@code /shop/:id}).
 */
public record RelatedProductItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long productId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long price,
        @Schema(nullable = true) String unit,
        @Schema(nullable = true) String imageUrl,
        @Schema(description = "CO_PURCHASE | SIMILAR", requiredMode = Schema.RequiredMode.REQUIRED) String relationType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason) {
}

