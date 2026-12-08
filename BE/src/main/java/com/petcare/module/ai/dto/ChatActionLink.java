package com.petcare.module.ai.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Nút điều hướng theo ngữ cảnh trả lời của chatbot. */
public record ChatActionLink(
        @Schema(example = "Xem tất cả gợi ý", requiredMode = Schema.RequiredMode.REQUIRED) String label,
        @Schema(example = "/recommend", requiredMode = Schema.RequiredMode.REQUIRED) String path) {
}

