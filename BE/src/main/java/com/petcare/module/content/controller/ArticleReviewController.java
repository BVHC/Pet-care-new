package com.petcare.module.content.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.content.dto.ApproveArticleRequest;
import com.petcare.module.content.dto.MyArticleResponse;
import com.petcare.module.content.dto.ReviewNoteRequest;
import com.petcare.module.content.service.DoctorArticleService;
import com.petcare.platform.config.ApiErrorDoc;
import com.petcare.platform.model.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.validation.Valid;

/** Duyệt và từ chối bài viết của bác sĩ (UC81 mở rộng, articlex-v1 #7–#8). */
@RestController
@RequestMapping("/api/articles")
@PreAuthorize(ContentAccess.SUPER_MANAGER)
public class ArticleReviewController {

    private final DoctorArticleService service;

    public ArticleReviewController(DoctorArticleService service) {
        this.service = service;
    }

    @Operation(operationId = "approveArticle", tags = "Articles", summary = "Duyệt bài của bác sĩ",
            description = "UC81 · BR-BV-06, BR-BV-02. Actor: A04. Quyền: Chỉ SUPER_MANAGER. Chuyển trạng thái: PENDING_REVIEW → PUBLISHED.",
            parameters = {@Parameter(name = "articleId", in = ParameterIn.PATH, example = "21")})
    @ApiErrorDoc(status = 400)
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409)
    @PostMapping("/{articleId}/approve")
    public ApiResponse<MyArticleResponse> approve(@PathVariable Long articleId,
            @Valid @RequestBody(required = false) ApproveArticleRequest request) {
        return ApiResponse.ok(service.approve(articleId, request), "Đã duyệt và xuất bản bài viết");
    }

    @Operation(operationId = "rejectArticle", tags = "Articles", summary = "Từ chối bài của bác sĩ",
            description = "UC81 · BR-BV-06. Actor: A04. Quyền: Chỉ SUPER_MANAGER. Chuyển trạng thái: PENDING_REVIEW → REJECTED.",
            parameters = {@Parameter(name = "articleId", in = ParameterIn.PATH, example = "21")})
    @ApiErrorDoc(status = 400, description = "`BR-BV-06` thiếu lý do từ chối")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409)
    @PostMapping("/{articleId}/reject")
    public ApiResponse<MyArticleResponse> reject(@PathVariable Long articleId,
            @Valid @RequestBody ReviewNoteRequest request) {
        return ApiResponse.ok(service.reject(articleId, request), "Đã từ chối bài viết");
    }
}

