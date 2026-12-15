package com.petcare.module.content.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** articlex-v1 {@code PublicComment} (#9). */
public record PublicCommentResponse(
        @Schema(description = "Mã bình luận", example = "10")
        Long commentId,
        @Schema(description = "Tên tác giả rút gọn", example = "N. V. An")
        String authorName,
        @Schema(description = "Nội dung bình luận")
        String content,
        @Schema(description = "Đăng lúc")
        Instant createdAt,
        @Schema(description = "Sửa lúc", nullable = true)
        Instant editedAt) {
}

