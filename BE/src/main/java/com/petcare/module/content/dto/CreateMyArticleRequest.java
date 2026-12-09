package com.petcare.module.content.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** articlex-v1 {@code CreateMyArticleRequest} (#1): tiêu đề / nội dung kiểm thêm BR-BV-01 trong service. */
public record CreateMyArticleRequest(
        @Schema(description = "Tiêu đề (1–200 ký tự)", example = "5 thói quen chăm sóc răng miệng cho chó",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Chuyên mục đề xuất (tùy chọn khi lưu nháp, bắt buộc khi gửi duyệt)", example = "1",
                nullable = true)
        @Positive(message = "Mã chuyên mục phải là số dương")
        Long categoryId,
        @Schema(description = "Tóm tắt", example = "Những thói quen giúp hạn chế cao răng.", nullable = true)
        @Size(max = 500, message = "Tóm tắt tối đa 500 ký tự")
        String summary,
        @Schema(description = "Nội dung HTML (được lọc khi lưu)", example = "<p>Đánh răng định kỳ cho bé.</p>",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String content,
        @Schema(description = "Ảnh bìa (https)", example = "https://cdn.petcare.vn/anh/bia.jpg", nullable = true)
        @Size(max = 500, message = "Địa chỉ ảnh bìa tối đa 500 ký tự")
        @Pattern(regexp = "^https://\\S+$", message = "Ảnh bìa phải là địa chỉ https")
        String coverImageUrl) {
}

