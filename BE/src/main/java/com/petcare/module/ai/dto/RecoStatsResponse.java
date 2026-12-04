package com.petcare.module.ai.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** ai-v1 #16 — thống kê phản hồi gợi ý trong N ngày (BR-AI-38, docs/adr/0167). */
public record RecoStatsResponse(
        @Schema(example = "30", requiredMode = Schema.RequiredMode.REQUIRED) int days,

        @Schema(example = "2026-11-04T00:00:00Z", requiredMode = Schema.RequiredMode.REQUIRED) Instant from,

        @Schema(example = "2026-12-04T00:00:00Z", requiredMode = Schema.RequiredMode.REQUIRED) Instant to,

        @Schema(description = "Sắp theo phiên bản mới nhất rồi nhóm", requiredMode = Schema.RequiredMode.REQUIRED)
        List<RecoStatsRow> rows) {
}

