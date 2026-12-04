package com.petcare.module.ai.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Một sự kiện trong lô gửi phản hồi gợi ý (BR-AI-38, docs/adr/0167). */
public record RecoEventInput(
        @NotNull(message = "eventType không được thiếu")
        @Schema(example = "CLICKED", requiredMode = Schema.RequiredMode.REQUIRED)
        RecoEventType eventType,

        @NotNull(message = "group không được thiếu")
        @Schema(example = "PRODUCT", requiredMode = Schema.RequiredMode.REQUIRED)
        RecoGroup group,

        @NotNull(message = "itemType không được thiếu")
        @Schema(example = "PRODUCT", requiredMode = Schema.RequiredMode.REQUIRED)
        ItemType itemType,

        @NotNull(message = "itemId không được thiếu")
        @Positive(message = "itemId phải dương")
        @Schema(example = "101", requiredMode = Schema.RequiredMode.REQUIRED)
        Long itemId,

        @Schema(description = "Điểm 0–100 lúc gợi ý (BR-AI-38)", example = "92.0", nullable = true)
        BigDecimal score,

        @Valid
        @Size(max = 10, message = "reasonCodes tối đa 10 phần tử")
        @Schema(description = "Mã lý do lúc gợi ý", nullable = true)
        List<ReasonRef> reasonCodes) {
}

