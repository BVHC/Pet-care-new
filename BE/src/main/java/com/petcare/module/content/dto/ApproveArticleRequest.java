package com.petcare.module.content.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;

/** articlex-v1 {@code ApproveArticleRequest} (#7): bỏ trống để giữ chuyên mục bác sĩ đã chọn. */
public record ApproveArticleRequest(
        @Schema(description = "Chuyên mục mới nếu quản lý đổi khi duyệt", example = "2", nullable = true)
        @Positive(message = "Mã chuyên mục phải là số dương")
        Long categoryId) {
}

