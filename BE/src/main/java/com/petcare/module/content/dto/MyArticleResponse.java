package com.petcare.module.content.dto;

import java.time.Instant;

import com.petcare.module.content.entity.ArticleStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** articlex-v1 {@code MyArticle} (#1, #3–#8). */
public record MyArticleResponse(
        @Schema(description = "Mã bài viết", example = "21")
        Long articleId,
        @Schema(description = "Tiêu đề", example = "5 thói quen chăm sóc răng miệng cho chó")
        String title,
        @Schema(description = "Đường dẫn bài viết", example = "5-thoi-quen-cham-soc-rang-mieng-cho-cho", nullable = true)
        String slug,
        @Schema(description = "Mã chuyên mục", example = "1", nullable = true)
        Long categoryId,
        @Schema(description = "Tóm tắt", nullable = true)
        String summary,
        @Schema(description = "Nội dung HTML đã lọc")
        String content,
        @Schema(description = "Ảnh bìa (https)", nullable = true)
        String coverImageUrl,
        @Schema(description = "Trạng thái", example = "DRAFT")
        ArticleStatus status,
        @Schema(description = "Lý do từ chối (khi REJECTED)", nullable = true)
        String reviewNote,
        @Schema(description = "Thời điểm gửi duyệt", nullable = true)
        Instant submittedAt,
        @Schema(description = "Lần xuất bản đầu", nullable = true)
        Instant publishedAt,
        @Schema(description = "Sửa lúc")
        Instant updatedAt) {
}

