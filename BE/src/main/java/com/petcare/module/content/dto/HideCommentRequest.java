package com.petcare.module.content.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** articlex-v1 {@code HideCommentRequest} (#13): kiểm BR-BV-08 trong service. */
public record HideCommentRequest(
        @Schema(description = "Lý do ẩn bình luận (1–300 ký tự)", example = "Nội dung quảng cáo, không liên quan",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String reason) {
}

