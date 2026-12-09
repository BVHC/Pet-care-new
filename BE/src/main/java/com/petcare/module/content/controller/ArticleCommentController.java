package com.petcare.module.content.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.content.dto.CommentContentRequest;
import com.petcare.module.content.dto.CommentResponse;
import com.petcare.module.content.dto.HideCommentRequest;
import com.petcare.module.content.dto.PublicCommentResponse;
import com.petcare.module.content.service.ArticleCommentService;
import com.petcare.platform.config.ApiErrorDoc;
import com.petcare.platform.model.ApiResponse;
import com.petcare.platform.model.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.validation.Valid;

/** Bình luận bài viết (UC81 mở rộng, UC82, articlex-v1 #9–#14). Không chứa logic: mọi rule ở {@link ArticleCommentService}. */
@RestController
@RequestMapping("/api")
public class ArticleCommentController {

    private final ArticleCommentService service;

    public ArticleCommentController(ArticleCommentService service) {
        this.service = service;
    }

    @Operation(operationId = "listArticleComments", tags = "Article Comments", summary = "Bình luận của một bài viết",
            description = "UC82 · BR-BV-03, 08. Actor: A01, A02. Quyền: Public. Chỉ ACTIVE của bài PUBLISHED, cũ nhất trước.",
            parameters = {@Parameter(name = "slug", in = ParameterIn.PATH, example = "tiem-phong-cho-cho")})
    @ApiErrorDoc(status = 404)
    @GetMapping("/public/articles/{slug}/comments")
    public ApiResponse<PageResponse<PublicCommentResponse>> listPublic(@PathVariable String slug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.listPublic(slug, page, size), "Danh sách bình luận");
    }

    @Operation(operationId = "createComment", tags = "Article Comments", summary = "Đăng bình luận",
            description = "UC82 · BR-BV-08. Actor: A02 (CUSTOMER).",
            parameters = {@Parameter(name = "articleId", in = ParameterIn.PATH, example = "21")})
    @ApiErrorDoc(status = 400, description = "`BR-BV-08` nội dung rỗng / quá 1 000 ký tự")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 429)
    @PostMapping("/me/articles/{articleId}/comments")
    @PreAuthorize(ContentAccess.CUSTOMER)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CommentResponse> create(@PathVariable Long articleId,
            @Valid @RequestBody CommentContentRequest request) {
        return ApiResponse.created(service.create(articleId, request), "Đã đăng bình luận");
    }

    @Operation(operationId = "updateMyComment", tags = "Article Comments", summary = "Sửa bình luận của tôi",
            description = "UC82 · BR-BV-08. Actor: A02 (CUSTOMER).",
            parameters = {@Parameter(name = "commentId", in = ParameterIn.PATH, example = "10")})
    @ApiErrorDoc(status = 400)
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409)
    @PatchMapping("/me/comments/{commentId}")
    @PreAuthorize(ContentAccess.CUSTOMER)
    public ApiResponse<CommentResponse> update(@PathVariable Long commentId,
            @Valid @RequestBody CommentContentRequest request) {
        return ApiResponse.ok(service.update(commentId, request), "Đã cập nhật bình luận");
    }

    @Operation(operationId = "deleteMyComment", tags = "Article Comments", summary = "Xóa bình luận của tôi",
            description = "UC82 · BR-BV-08. Actor: A02 (CUSTOMER). Xóa mềm, idempotent.",
            parameters = {@Parameter(name = "commentId", in = ParameterIn.PATH, example = "10")})
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @DeleteMapping("/me/comments/{commentId}")
    @PreAuthorize(ContentAccess.CUSTOMER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long commentId) {
        service.delete(commentId);
    }

    @Operation(operationId = "hideComment", tags = "Article Comments", summary = "Ẩn bình luận",
            description = "UC81 · BR-BV-08. Actor: A04 (SUPER_MANAGER). Chuyển trạng thái: ACTIVE → HIDDEN.",
            parameters = {@Parameter(name = "commentId", in = ParameterIn.PATH, example = "10")})
    @ApiErrorDoc(status = 400, description = "`BR-BV-08` thiếu lý do ẩn")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409)
    @PostMapping("/comments/{commentId}/hide")
    @PreAuthorize(ContentAccess.SUPER_MANAGER)
    public ApiResponse<CommentResponse> hide(@PathVariable Long commentId,
            @Valid @RequestBody HideCommentRequest request) {
        return ApiResponse.ok(service.hide(commentId, request), "Đã ẩn bình luận");
    }

    @Operation(operationId = "unhideComment", tags = "Article Comments", summary = "Bỏ ẩn bình luận",
            description = "UC81 · BR-BV-08. Actor: A04 (SUPER_MANAGER). Chuyển trạng thái: HIDDEN → ACTIVE.",
            parameters = {@Parameter(name = "commentId", in = ParameterIn.PATH, example = "10")})
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409)
    @PostMapping("/comments/{commentId}/unhide")
    @PreAuthorize(ContentAccess.SUPER_MANAGER)
    public ApiResponse<CommentResponse> unhide(@PathVariable Long commentId) {
        return ApiResponse.ok(service.unhide(commentId), "Đã bỏ ẩn bình luận");
    }
}

