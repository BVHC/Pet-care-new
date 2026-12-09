package com.petcare.module.content.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.content.dto.CommentContentRequest;
import com.petcare.module.content.dto.CommentResponse;
import com.petcare.module.content.dto.HideCommentRequest;
import com.petcare.module.content.dto.PublicCommentResponse;
import com.petcare.module.content.entity.Article;
import com.petcare.module.content.entity.ArticleComment;
import com.petcare.module.content.entity.ArticleCommentStatus;
import com.petcare.module.content.entity.ArticleStatus;
import com.petcare.module.content.repository.ArticleCommentRepository;
import com.petcare.module.content.repository.ArticleRepository;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.platform.exception.AccessDeniedScopeException;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.exception.TooManyRequestsException;
import com.petcare.platform.model.PageResponse;
import com.petcare.platform.security.BranchScope;

/** Bình luận bài viết (articlex-v1 #9–#14; UC81, UC82; BR-BV-03, BR-BV-08). */
@Service
public class ArticleCommentService {

    static final int CONTENT_MAX = 1000;
    static final int REASON_MAX = 300;
    private static final int MAX_PAGE_SIZE = 100;

    private final ArticleCommentRepository comments;
    private final ArticleRepository articles;
    private final CustomerQueryApi customers;
    private final SystemConfigApi config;
    private final BranchScope scope;
    private final Clock clock;

    public ArticleCommentService(ArticleCommentRepository comments, ArticleRepository articles,
            CustomerQueryApi customers, SystemConfigApi config, BranchScope scope, Clock clock) {
        this.comments = comments;
        this.articles = articles;
        this.customers = customers;
        this.config = config;
        this.scope = scope;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<PublicCommentResponse> listPublic(String slug, int page, int size) {
        Article article = articles.findBySlug(slug)
                .filter(a -> a.getStatus() == ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("bài viết", slug));
        Page<ArticleComment> found = comments.findByArticleIdAndStatus(article.getId(), ArticleCommentStatus.ACTIVE,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                        Sort.by(Sort.Direction.ASC, "createdAt", "id")));
        List<Long> customerIds = found.getContent().stream().map(ArticleComment::getCustomerId).distinct().toList();
        Map<Long, String> names = customerIds.isEmpty() ? Map.of()
                : customers.findContacts(customerIds).stream().collect(Collectors.toMap(
                        CustomerContact::customerId, c -> ContentText.abbreviateAuthorName(c.fullName()), (a, b) -> a));
        return PageResponse.of(found.map(c -> new PublicCommentResponse(c.getId(),
                names.getOrDefault(c.getCustomerId(), "Khách hàng"), c.getContent(),
                ArticleService.micros(c.getCreatedAt()), ArticleService.micros(c.getEditedAt()))));
    }

    @Transactional
    public CommentResponse create(Long articleId, CommentContentRequest request) {
        Long customerId = requireCustomerId();
        String content = checkedContent(request != null ? request.content() : null);
        Article article = articles.findById(articleId)
                .filter(a -> a.getStatus() == ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("bài viết", articleId));
        Instant now = now();
        int limit = config.getInt(ConfigKey.CONTENT_COMMENT_PER_HOUR);
        long recent = comments.countByCustomerIdAndCreatedAtGreaterThanEqual(customerId, now.minus(Duration.ofHours(1)));
        if (recent >= limit) {
            throw new TooManyRequestsException(60);
        }
        ArticleComment saved = comments.saveAndFlush(new ArticleComment(article.getId(), customerId, content));
        return toResponse(saved);
    }

    @Transactional
    public CommentResponse update(Long commentId, CommentContentRequest request) {
        Long customerId = requireCustomerId();
        String content = checkedContent(request != null ? request.content() : null);
        ArticleComment comment = comments.findByIdForUpdate(commentId).orElseThrow(() -> notFound(commentId));
        checkOwner(comment, customerId);
        if (comment.getStatus() != ArticleCommentStatus.ACTIVE) {
            throw new InvalidStateTransitionException("ArticleComment", comment.getStatus().name(),
                    ArticleCommentStatus.ACTIVE.name());
        }
        comment.setContent(content);
        comment.setEditedAt(now());
        return toResponse(comments.saveAndFlush(comment));
    }

    @Transactional
    public void delete(Long commentId) {
        Long customerId = requireCustomerId();
        ArticleComment comment = comments.findByIdForUpdate(commentId).orElseThrow(() -> notFound(commentId));
        checkOwner(comment, customerId);
        if (comment.getStatus() == ArticleCommentStatus.DELETED) {
            return;
        }
        comment.setStatus(ArticleCommentStatus.DELETED);
        comment.setHiddenBy(null);
        comment.setHideReason(null);
        comment.setHiddenAt(null);
        comments.saveAndFlush(comment);
    }

    @Transactional
    public CommentResponse hide(Long commentId, HideCommentRequest request) {
        String reason = checkedReason(request != null ? request.reason() : null);
        ArticleComment comment = comments.findByIdForUpdate(commentId).orElseThrow(() -> notFound(commentId));
        if (comment.getStatus() != ArticleCommentStatus.ACTIVE) {
            throw new InvalidStateTransitionException("ArticleComment", comment.getStatus().name(),
                    ArticleCommentStatus.HIDDEN.name());
        }
        comment.setStatus(ArticleCommentStatus.HIDDEN);
        comment.setHiddenBy(scope.current().accountId());
        comment.setHideReason(reason);
        comment.setHiddenAt(now());
        return toResponse(comments.saveAndFlush(comment));
    }

    @Transactional
    public CommentResponse unhide(Long commentId) {
        ArticleComment comment = comments.findByIdForUpdate(commentId).orElseThrow(() -> notFound(commentId));
        if (comment.getStatus() != ArticleCommentStatus.HIDDEN) {
            throw new InvalidStateTransitionException("ArticleComment", comment.getStatus().name(),
                    ArticleCommentStatus.ACTIVE.name());
        }
        comment.setStatus(ArticleCommentStatus.ACTIVE);
        comment.setHiddenBy(null);
        comment.setHideReason(null);
        comment.setHiddenAt(null);
        return toResponse(comments.saveAndFlush(comment));
    }

    private Long requireCustomerId() {
        Long accountId = scope.current().accountId();
        return customers.findCustomerIdByAccountId(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("hồ sơ khách hàng", accountId));
    }

    private static void checkOwner(ArticleComment comment, Long customerId) {
        if (!comment.getCustomerId().equals(customerId)) {
            throw new AccessDeniedScopeException("customer:" + comment.getCustomerId(), "customer:" + customerId);
        }
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static String checkedContent(String raw) {
        String content = ContentText.normalize(raw);
        if (content == null || content.isEmpty()) {
            throw new BusinessRuleViolationException("BR-BV-08", "Vui lòng nhập nội dung bình luận");
        }
        if (ContentText.codePoints(content) > CONTENT_MAX) {
            throw new BusinessRuleViolationException("BR-BV-08", "Bình luận tối đa " + CONTENT_MAX + " ký tự");
        }
        return content;
    }

    private static String checkedReason(String raw) {
        String reason = ContentText.normalize(raw);
        if (reason == null || reason.isEmpty()) {
            throw new BusinessRuleViolationException("BR-BV-08", "Vui lòng nhập lý do ẩn bình luận");
        }
        if (ContentText.codePoints(reason) > REASON_MAX) {
            throw new BusinessRuleViolationException("BR-BV-08", "Lý do ẩn tối đa " + REASON_MAX + " ký tự");
        }
        return reason;
    }

    private static ResourceNotFoundException notFound(Long commentId) {
        return new ResourceNotFoundException("bình luận", commentId);
    }

    private static CommentResponse toResponse(ArticleComment c) {
        return new CommentResponse(c.getId(), c.getArticleId(), c.getContent(), c.getStatus(),
                ArticleService.micros(c.getCreatedAt()), ArticleService.micros(c.getEditedAt()), c.getHideReason());
    }
}

