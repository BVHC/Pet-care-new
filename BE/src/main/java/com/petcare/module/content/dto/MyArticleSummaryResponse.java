package com.petcare.module.content.dto;

import java.time.Instant;

import com.petcare.module.content.entity.ArticleStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** articlex-v1 {@code MyArticleSummary} (#2). */
public record MyArticleSummaryResponse(
        @Schema(description = "Mã bài viết", example = "21")
        Long articleId,
        @Schema(description = "Tiêu đề", example = "5 thói quen chăm sóc răng miệng cho chó")
        String title,
        @Schema(description = "Trạng thái", example = "DRAFT")
        ArticleStatus status,
        @Schema(description = "Thời điểm gửi duyệt", nullable = true)
        Instant submittedAt,
        @Schema(description = "Lần xuất bản đầu", nullable = true)
        Instant publishedAt,
        @Schema(description = "Sửa lúc")
        Instant updatedAt) {
}

