package com.petcare.module.content.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** articlex-v1 {@code ReviewNoteRequest} (#8): lý do từ chối (1–300 ký tự, kiểm BR-BV-06 trong service). */
public record ReviewNoteRequest(
        @Schema(description = "Lý do từ chối", example = "Cần bổ sung hướng dẫn liều lượng theo cân nặng",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String reviewNote) {
}

