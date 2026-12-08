package com.petcare.module.ai.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** ai-v1 #15 — ghi lô sự kiện gợi ý cho một thú của khách (BR-AI-38, docs/adr/0167). */
public record RecordRecoEventsRequest(
        @NotNull(message = "petId không được thiếu")
        @Positive(message = "petId phải dương")
        @Schema(example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        Long petId,

        @NotNull(message = "algorithmVersion không được thiếu")
        @Size(max = 30, message = "algorithmVersion tối đa 30 ký tự")
        @Schema(example = "reco-v2.0", requiredMode = Schema.RequiredMode.REQUIRED)
        String algorithmVersion,

        @Schema(description = "Ảnh chụp trọng số lúc gợi ý", nullable = true)
        RecoWeightsSnapshot weights,

        @NotEmpty(message = "events không được rỗng")
        @Size(max = 18, message = "Tối đa 18 sự kiện mỗi lần gửi")
        @Valid
        @Schema(description = "Tối đa 18 sự kiện một lượt gửi (BR-AI-38)", requiredMode = Schema.RequiredMode.REQUIRED)
        List<RecoEventInput> events) {
}

