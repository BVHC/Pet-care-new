package com.petcare.module.content.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.content.dto.CreateMyArticleRequest;
import com.petcare.module.content.dto.MyArticleResponse;
import com.petcare.module.content.dto.MyArticleSummaryResponse;
import com.petcare.module.content.dto.UpdateMyArticleRequest;
import com.petcare.module.content.entity.ArticleStatus;
import com.petcare.module.content.service.DoctorArticleService;
import com.petcare.platform.config.ApiErrorDoc;
import com.petcare.platform.model.ApiResponse;
import com.petcare.platform.model.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.validation.Valid;

/** Bài viết của bác sĩ (UC80, articlex-v1 #1–#6). Không chứa logic: mọi rule ở {@link DoctorArticleService}. */
@RestController
@RequestMapping("/api/me/articles")
@PreAuthorize(ContentAccess.VET)
public class MyArticleController {

    private final DoctorArticleService service;

    public MyArticleController(DoctorArticleService service) {
        this.service = service;
    }

    @Operation(operationId = "createMyArticle", tags = "Doctor Articles", summary = "Soạn bài viết (nháp)",
            description = "UC80 · BR-BV-05. Actor: A07 (VET). Chuyển trạng thái: — → DRAFT.")
    @ApiErrorDoc(status = 400, description = "`BR-BV-01` tiêu đề rỗng / quá dài, chuyên mục không tồn tại, nội dung trống")
    @ApiErrorDoc(status = 403)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MyArticleResponse> create(@Valid @RequestBody CreateMyArticleRequest request) {
        return ApiResponse.created(service.createMy(request), "Đã lưu bản nháp");
    }

    @Operation(operationId = "listMyArticles", tags = "Doctor Articles", summary = "Bài viết của tôi",
            description = "UC80 · BR-BV-05. Actor: A07 (VET). Mới sửa trước.",
            parameters = {@Parameter(name = "status", in = ParameterIn.QUERY, example = "DRAFT")})
    @ApiErrorDoc(status = 400)
    @ApiErrorDoc(status = 403)
    @GetMapping
    public ApiResponse<PageResponse<MyArticleSummaryResponse>> list(
            @RequestParam(required = false) ArticleStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.listMy(status, page, size), "Danh sách bài viết của tôi");
    }

    @Operation(operationId = "getMyArticle", tags = "Doctor Articles", summary = "Chi tiết bài viết của tôi",
            description = "UC80 · BR-BV-05. Actor: A07 (VET). Bài của người khác trả 404.",
            parameters = {@Parameter(name = "articleId", in = ParameterIn.PATH, example = "21")})
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @GetMapping("/{articleId}")
    public ApiResponse<MyArticleResponse> get(@PathVariable Long articleId) {
        return ApiResponse.ok(service.getMy(articleId), "Chi tiết bài viết");
    }

    @Operation(operationId = "updateMyArticle", tags = "Doctor Articles", summary = "Sửa bài viết của tôi",
            description = "UC80 · BR-BV-05, 06, 07. Actor: A07 (VET). Chỉ sửa được khi DRAFT hoặc REJECTED; sửa bài REJECTED đưa về DRAFT.",
            parameters = {@Parameter(name = "articleId", in = ParameterIn.PATH, example = "21")})
    @ApiErrorDoc(status = 400)
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409, description = "Bài đang PENDING_REVIEW hoặc đã PUBLISHED / HIDDEN")
    @PatchMapping("/{articleId}")
    public ApiResponse<MyArticleResponse> update(@PathVariable Long articleId,
            @Valid @RequestBody UpdateMyArticleRequest request) {
        return ApiResponse.ok(service.updateMy(articleId, request), "Đã cập nhật bài viết");
    }

    @Operation(operationId = "submitMyArticle", tags = "Doctor Articles", summary = "Gửi duyệt bài viết",
            description = "UC80 · BR-BV-06. Actor: A07 (VET). Chuyển trạng thái: DRAFT → PENDING_REVIEW.",
            parameters = {@Parameter(name = "articleId", in = ParameterIn.PATH, example = "21")})
    @ApiErrorDoc(status = 400, description = "`BR-BV-01` thiếu chuyên mục hoặc nội dung")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409)
    @PostMapping("/{articleId}/submit")
    public ApiResponse<MyArticleResponse> submit(@PathVariable Long articleId) {
        return ApiResponse.ok(service.submit(articleId), "Đã gửi duyệt bài viết");
    }

    @Operation(operationId = "withdrawMyArticle", tags = "Doctor Articles", summary = "Rút bài đang chờ duyệt",
            description = "UC80 · BR-BV-06. Actor: A07 (VET). Chuyển trạng thái: PENDING_REVIEW → DRAFT.",
            parameters = {@Parameter(name = "articleId", in = ParameterIn.PATH, example = "21")})
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409)
    @PostMapping("/{articleId}/withdraw")
    public ApiResponse<MyArticleResponse> withdraw(@PathVariable Long articleId) {
        return ApiResponse.ok(service.withdraw(articleId), "Đã rút bài về nháp");
    }
}

