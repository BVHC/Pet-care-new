package com.petcare.module.ai.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** ai-v1 {@code RecommendationResponse} (UC92): {@code generatedAt} là lúc tính, kể cả khi lấy từ bộ nhớ đệm (BR-AI-23). */
public record RecommendationResponse(
        @Schema(example = "12", requiredMode = Schema.RequiredMode.REQUIRED) Long petId,

        @Schema(example = "2026-11-11T02:00:00Z", requiredMode = Schema.RequiredMode.REQUIRED) Instant generatedAt,

        @Schema(description = "Phiên bản thuật toán, vd reco-v2.0 (BR-AI-37)", example = "reco-v2.0",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String algorithmVersion,

        @Schema(description = "Trọng số hiệu lực lúc tính (BR-AI-37)", requiredMode = Schema.RequiredMode.REQUIRED)
        RecoWeightsSnapshot weights,

        @Schema(description = "Sắp theo nhóm rồi điểm giảm dần", requiredMode = Schema.RequiredMode.REQUIRED)
        List<RecommendedItem> items,

        @Schema(description = "Chỉ khi có nhóm PRODUCT (BR-AI-36)", requiredMode = Schema.RequiredMode.REQUIRED)
        List<SafetyNote> safetyNotes,

        @Schema(description = "Nhắc chăm sóc đúng thời điểm, không điểm, không cache (BR-AI-39)",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<CareReminder> reminders) {
}
