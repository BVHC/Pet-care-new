package com.petcare.module.content.dto;

import java.time.Instant;

import com.petcare.module.content.entity.ArticleCommentStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** articlex-v1 {@code Comment} (#10, #11, #13, #14). */
public record CommentResponse(
        @Schema(description = "Mã bình luận", example = "10")
        Long commentId,
        @Schema(description = "Mã bài viết", example = "21")
        Long articleId,
        @Schema(description = "Nội dung bình luận")
        String content,
        @Schema(description = "Trạng thái")
        ArticleCommentStatus status,
        @Schema(description = "Đăng lúc")
        Instant createdAt,
        @Schema(description = "Sửa lúc", nullable = true)
        Instant editedAt,
        @Schema(description = "Lý do ẩn", nullable = true)
        String hideReason) {
}

