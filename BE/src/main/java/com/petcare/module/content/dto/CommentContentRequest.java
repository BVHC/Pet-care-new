package com.petcare.module.content.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** articlex-v1 {@code CreateCommentRequest} / {@code UpdateCommentRequest} (#10, #11): kiểm BR-BV-08 trong service. */
public record CommentContentRequest(
        @Schema(description = "Nội dung bình luận (1–1000 ký tự)", example = "Bài viết rất hữu ích, cảm ơn bác sĩ!",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String content) {
}

