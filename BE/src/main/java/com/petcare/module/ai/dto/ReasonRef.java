package com.petcare.module.ai.dto;

import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/** Mã lý do kèm tham số gốc dùng để dựng câu giải thích (BR-AI-37, docs/adr/0166). */
public record ReasonRef(
        @Schema(example = "SPECIES_MATCH", requiredMode = Schema.RequiredMode.REQUIRED)
        ReasonCode code,

        @Schema(example = "{\"species\":\"chó\"}",
                description = "Tham số đã dùng để dựng câu lý do",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, String> params) {
}

