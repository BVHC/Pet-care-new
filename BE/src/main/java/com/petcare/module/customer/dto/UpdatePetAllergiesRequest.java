package com.petcare.module.customer.dto;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.petcare.module.customer.api.Allergen;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Thân {@code PUT /api/pets/{petId}/allergies} (BR-KH-15): toàn bộ tập dị ứng đang hiệu lực của thú, thay tập cũ; rỗng
 * hợp lệ (bỏ hết). Tối đa 10 mục (số dị nguyên), mỗi dị nguyên một lần.
 */
public record UpdatePetAllergiesRequest(
        @ArraySchema(arraySchema = @Schema(description = "Toàn bộ dị ứng của thú, thay tập hiện có; [] = bỏ hết; mỗi "
                + "dị nguyên một lần", requiredMode = Schema.RequiredMode.REQUIRED), maxItems = 10)
        @NotNull(message = "Vui lòng gửi danh sách dị ứng")
        @Size(max = 10, message = "Tối đa 10 dị nguyên")
        List<@NotNull(message = "Mục dị ứng không được để trống") @Valid PetAllergyInput> allergies) {

    /** An toàn với null (danh sách, phần tử hay {@code allergen}): để {@code @NotNull} báo lỗi thay vì NPE. */
    @Schema(hidden = true)
    @AssertTrue(message = "Mỗi dị nguyên chỉ khai một lần")
    public boolean isEachAllergenOnce() {
        if (allergies == null) {
            return true;
        }
        Set<Allergen> seen = EnumSet.noneOf(Allergen.class);
        return allergies.stream().filter(Objects::nonNull).map(PetAllergyInput::allergen).filter(Objects::nonNull)
                .allMatch(seen::add);
    }
}
