package com.petcare.module.customer.dto;

import com.petcare.module.customer.api.Allergen;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Một dị ứng trong thân {@code PUT /api/pets/{petId}/allergies} (BR-KH-15). Ghi chú được {@code strip}, rỗng thành
 * null.
 */
public record PetAllergyInput(
        @Schema(description = "Dị nguyên: CHICKEN, BEEF, PORK, FISH, LAMB, DAIRY, EGG, WHEAT, CORN, SOY",
                example = "CHICKEN", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "Vui lòng chọn dị nguyên")
        Allergen allergen,

        @Schema(description = "Ghi chú, tối đa 200 ký tự; rỗng = không có", example = "Nổi mẩn khi ăn pate gà")
        @Size(max = 200, message = "Ghi chú tối đa 200 ký tự")
        String note) {
}
