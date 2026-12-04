package com.petcare.module.customer.dto;

import java.time.Instant;

import com.petcare.module.customer.api.Allergen;

import io.swagger.v3.oas.annotations.media.Schema;

/** Một dị ứng đang hiệu lực của thú (customer-v1 {@code PetAllergy}, BR-KH-15). Không có thông tin xóa mềm. */
public record PetAllergyResponse(
        @Schema(description = "Dị nguyên: CHICKEN, BEEF, PORK, FISH, LAMB, DAIRY, EGG, WHEAT, CORN, SOY",
                example = "CHICKEN")
        Allergen allergen,

        @Schema(description = "Ghi chú của người khai; null = không có", example = "Nổi mẩn khi ăn pate gà")
        String note,

        @Schema(description = "Thời điểm khai (UTC)", example = "2026-12-04T03:00:00Z")
        Instant recordedAt) {
}
