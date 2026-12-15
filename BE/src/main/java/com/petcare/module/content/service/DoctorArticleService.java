package com.petcare.module.content.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.care.api.NotificationApi;
import com.petcare.module.care.api.NotificationApi.Channel;
import com.petcare.module.care.api.NotificationApi.NotificationRequest;
import com.petcare.module.content.dto.ApproveArticleRequest;
import com.petcare.module.content.dto.CreateMyArticleRequest;
import com.petcare.module.content.dto.MyArticleResponse;
import com.petcare.module.content.dto.MyArticleSummaryResponse;
import com.petcare.module.content.dto.ReviewNoteRequest;
import com.petcare.module.content.dto.UpdateMyArticleRequest;
import com.petcare.module.content.entity.Article;
import com.petcare.module.content.entity.ArticleStatus;
import com.petcare.module.content.repository.ArticleCategoryRepository;
import com.petcare.module.content.repository.ArticleRepository;
import com.petcare.module.identity.api.NotificationTemplateCode;
import com.petcare.module.identity.api.StaffDirectoryApi;
import com.petcare.module.identity.api.StaffDirectoryApi.StaffSummary;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.model.PageResponse;
import com.petcare.platform.security.BranchScope;

import jakarta.persistence.criteria.Predicate;

/**
 * Bài viết của bác sĩ và duyệt bài (articlex-v1 #1–#8; UC80, UC81 mở rộng; BR-BV-01, 02, 05, 06, 07).
 */
@Service
public class DoctorArticleService {

    static final int TITLE_MAX = 200;
    static final int REVIEW_NOTE_MAX = 300;
    private static final int MAX_PAGE_SIZE = 100;

    private final ArticleRepository articles;
    private final ArticleCategoryRepository categories;
    private final StaffDirectoryApi staff;
    private final NotificationApi notifications;
    private final AuditRecorder audit;
    private final BranchScope scope;
    private final Clock clock;

    public DoctorArticleService(ArticleRepository articles, ArticleCategoryRepository categories,
            StaffDirectoryApi staff, NotificationApi notifications, AuditRecorder audit, BranchScope scope,
            Clock clock) {
        this.articles = articles;
        this.categories = categories;
        this.staff = staff;
        this.notifications = notifications;
        this.audit = audit;
        this.scope = scope;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<MyArticleSummaryResponse> listMy(ArticleStatus status, int page, int size) {
        Long me = scope.current().accountId();
        Specification<Article> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("authorAccountId"), me));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        var result = articles.findAll(spec, PageRequest.of(Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE), Sort.by(Sort.Direction.DESC, "updatedAt", "id")));
        return PageResponse.of(result.map(DoctorArticleService::toSummary));
    }

    @Transactional(readOnly = true)
    public MyArticleResponse getMy(Long articleId) {
        Long me = scope.current().accountId();
        return toResponse(articles.findByIdAndAuthorAccountId(articleId, me).orElseThrow(() -> notFound(articleId)));
    }

    @Transactional
    public MyArticleResponse createMy(CreateMyArticleRequest request) {
        Long me = scope.current().accountId();
        String title = checkedTitle(request.title());
        String content = cleanContent(request.content());
        if (request.categoryId() != null) {
            categories.lockForShare(request.categoryId())
                    .orElseThrow(() -> new BusinessRuleViolationException("BR-BV-01", "Chuyên mục không tồn tại"));
        }
        String authorName = staff.findStaff(me).map(StaffSummary::fullName).orElse("Bác sĩ");
        String slug = uniqueSlug(title, null);
        Article draft = Article.doctorDraft(request.categoryId(), title, slug, blankToNull(request.coverImageUrl()),
                blankToNull(ContentText.normalize(request.summary())), content, authorName, me);
        return toResponse(articles.saveAndFlush(draft));
    }

    @Transactional
    public MyArticleResponse updateMy(Long articleId, UpdateMyArticleRequest request) {
        Long me = scope.current().accountId();
        if (request.categoryId() != null) {
            categories.lockForShare(request.categoryId())
                    .orElseThrow(() -> new BusinessRuleViolationException("BR-BV-01", "Chuyên mục không tồn tại"));
        }
        Article article = articles.findByIdAndAuthorAccountIdForUpdate(articleId, me)
                .orElseThrow(() -> notFound(articleId));
        if (article.getStatus() != ArticleStatus.DRAFT && article.getStatus() != ArticleStatus.REJECTED) {
            throw new InvalidStateTransitionException("Article", article.getStatus().name(),
                    ArticleStatus.DRAFT.name());
        }
        if (request.categoryId() != null) {
            article.setCategoryId(request.categoryId());
        }
        if (request.title() != null) {
            String title = checkedTitle(request.title());
            if (!title.equals(article.getTitle()) && article.getFirstPublishedAt() == null) {
                article.setSlug(uniqueSlug(title, articleId));
            }
            article.setTitle(title);
        }
        if (request.summary() != null) {
            article.setSummary(blankToNull(ContentText.normalize(request.summary())));
        }
        if (request.coverImageUrl() != null) {
            article.setCoverImageUrl(blankToNull(request.coverImageUrl()));
        }
        if (request.content() != null) {
            article.setContent(cleanContent(request.content()));
        }
        if (article.getStatus() == ArticleStatus.REJECTED) {
            article.setStatus(ArticleStatus.DRAFT);
            article.setReviewNote(null);
            article.setSubmittedAt(null);
            article.setReviewedBy(null);
            article.setReviewedAt(null);
        }
        return toResponse(articles.saveAndFlush(article));
    }

    @Transactional
    public MyArticleResponse submit(Long articleId) {
        Long me = scope.current().accountId();
        Article article = articles.findByIdAndAuthorAccountIdForUpdate(articleId, me)
                .orElseThrow(() -> notFound(articleId));
        if (article.getStatus() != ArticleStatus.DRAFT) {
            throw new InvalidStateTransitionException("Article", article.getStatus().name(),
                    ArticleStatus.PENDING_REVIEW.name());
        }
        if (article.getCategoryId() == null) {
            throw new BusinessRuleViolationException("BR-BV-01", "Bài viết còn thiếu chuyên mục");
        }
        checkedTitle(article.getTitle());
        cleanContent(article.getContent());
        String authorName = staff.findStaff(me).map(StaffSummary::fullName).orElse(article.getAuthorDisplayName());
        article.setAuthorDisplayName(authorName);
        article.setStatus(ArticleStatus.PENDING_REVIEW);
        article.setSubmittedAt(now());
        article.setReviewNote(null);
        Article saved = articles.saveAndFlush(article);

        for (Long managerId : staff.findActiveSuperManagerIds()) {
            notifications.enqueue(new NotificationRequest(NotificationTemplateCode.ARTICLE_REVIEW_SUBMITTED_APP,
                    Channel.IN_APP, managerId, null,
                    Map.of("ten_tac_gia", saved.getAuthorDisplayName(), "tieu_de_bai", saved.getTitle()),
                    "/admin/articles/review"));
        }
        return toResponse(saved);
    }

    @Transactional
    public MyArticleResponse withdraw(Long articleId) {
        Long me = scope.current().accountId();
        Article article = articles.findByIdAndAuthorAccountIdForUpdate(articleId, me)
                .orElseThrow(() -> notFound(articleId));
        if (article.getStatus() != ArticleStatus.PENDING_REVIEW) {
            throw new InvalidStateTransitionException("Article", article.getStatus().name(),
                    ArticleStatus.DRAFT.name());
        }
        article.setStatus(ArticleStatus.DRAFT);
        article.setSubmittedAt(null);
        return toResponse(articles.saveAndFlush(article));
    }

    @Transactional
    public MyArticleResponse approve(Long articleId, ApproveArticleRequest request) {
        Long requestedCategory = request != null ? request.categoryId() : null;
        if (requestedCategory != null) {
            categories.lockForShare(requestedCategory)
                    .orElseThrow(() -> new ResourceNotFoundException("chuyên mục", requestedCategory));
        }
        Article article = articles.findByIdForUpdate(articleId).orElseThrow(() -> notFound(articleId));
        if (article.getStatus() != ArticleStatus.PENDING_REVIEW) {
            throw new InvalidStateTransitionException("Article", article.getStatus().name(),
                    ArticleStatus.PUBLISHED.name());
        }
        Long effectiveCategory = requestedCategory != null ? requestedCategory : article.getCategoryId();
        if (effectiveCategory == null) {
            throw new BusinessRuleViolationException("BR-BV-01", "Bài viết còn thiếu chuyên mục");
        }
        String beforeStatus = article.getStatus().name();
        Long beforeCategory = article.getCategoryId();
        Instant now = now();
        if (article.getAuthorAccountId() != null) {
            staff.findStaff(article.getAuthorAccountId()).map(StaffSummary::fullName)
                    .ifPresent(article::setAuthorDisplayName);
        }
        article.setCategoryId(effectiveCategory);
        article.setStatus(ArticleStatus.PUBLISHED);
        if (article.getFirstPublishedAt() == null) {
            article.setFirstPublishedAt(now);
        }
        article.setReviewedBy(scope.current().accountId());
        article.setReviewedAt(now);
        article.setReviewNote(null);
        Article saved = articles.saveAndFlush(article);

        Map<String, Object> beforeSnapshot = beforeCategory != null
                ? Map.of("status", beforeStatus, "categoryId", beforeCategory)
                : Map.of("status", beforeStatus);
        audit.record(AuditEntry.of("ARTICLE_APPROVED").entity("articles", saved.getId())
                .before(beforeSnapshot)
                .after(Map.of("status", saved.getStatus().name(), "categoryId", saved.getCategoryId())));
        if (saved.getAuthorAccountId() != null) {
            notifications.enqueue(new NotificationRequest(NotificationTemplateCode.ARTICLE_REVIEW_APPROVED_APP,
                    Channel.IN_APP, saved.getAuthorAccountId(), null, Map.of("tieu_de_bai", saved.getTitle()),
                    "/admin/my-articles"));
        }
        return toResponse(saved);
    }

    @Transactional
    public MyArticleResponse reject(Long articleId, ReviewNoteRequest request) {
        String note = ContentText.normalize(request != null ? request.reviewNote() : null);
        if (note == null || note.isEmpty()) {
            throw new BusinessRuleViolationException("BR-BV-06", "Vui lòng nhập lý do từ chối");
        }
        if (ContentText.codePoints(note) > REVIEW_NOTE_MAX) {
            throw new BusinessRuleViolationException("BR-BV-06", "Lý do từ chối tối đa " + REVIEW_NOTE_MAX + " ký tự");
        }
        Article article = articles.findByIdForUpdate(articleId).orElseThrow(() -> notFound(articleId));
        if (article.getStatus() != ArticleStatus.PENDING_REVIEW) {
            throw new InvalidStateTransitionException("Article", article.getStatus().name(),
                    ArticleStatus.REJECTED.name());
        }
        String beforeStatus = article.getStatus().name();
        article.setStatus(ArticleStatus.REJECTED);
        article.setReviewNote(note);
        article.setReviewedBy(scope.current().accountId());
        article.setReviewedAt(now());
        Article saved = articles.saveAndFlush(article);

        audit.record(AuditEntry.of("ARTICLE_REJECTED").entity("articles", saved.getId())
                .before(Map.of("status", beforeStatus))
                .after(Map.of("status", saved.getStatus().name()))
                .reason(note));
        if (saved.getAuthorAccountId() != null) {
            notifications.enqueue(new NotificationRequest(NotificationTemplateCode.ARTICLE_REVIEW_REJECTED_APP,
                    Channel.IN_APP, saved.getAuthorAccountId(), null,
                    Map.of("tieu_de_bai", saved.getTitle(), "ghi_chu_duyet", note), "/admin/my-articles"));
        }
        return toResponse(saved);
    }

    private String uniqueSlug(String title, Long excludeId) {
        String base = ContentText.slugify(title);
        String candidate = base;
        int suffix = 2;
        while (excludeId == null ? articles.existsBySlug(candidate)
                : articles.existsBySlugAndIdNot(candidate, excludeId)) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static String checkedTitle(String raw) {
        String title = ContentText.normalize(raw);
        if (title == null || title.isEmpty()) {
            throw new BusinessRuleViolationException("BR-BV-01", "Vui lòng nhập tiêu đề bài viết");
        }
        if (ContentText.codePoints(title) > TITLE_MAX) {
            throw new BusinessRuleViolationException("BR-BV-01", "Tiêu đề tối đa " + TITLE_MAX + " ký tự");
        }
        return title;
    }

    private static String cleanContent(String raw) {
        String normalized = ContentText.normalize(raw);
        if (normalized == null || normalized.isEmpty()) {
            throw new BusinessRuleViolationException("BR-BV-01", "Vui lòng nhập nội dung bài viết");
        }
        String cleaned = ArticleHtml.clean(normalized);
        if (!ArticleHtml.hasText(cleaned)) {
            throw new BusinessRuleViolationException("BR-BV-01", "Nội dung bài viết trống sau khi lọc");
        }
        return cleaned;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    private static ResourceNotFoundException notFound(Long articleId) {
        return new ResourceNotFoundException("bài viết", articleId);
    }

    private static MyArticleSummaryResponse toSummary(Article a) {
        return new MyArticleSummaryResponse(a.getId(), a.getTitle(), a.getStatus(),
                ArticleService.micros(a.getSubmittedAt()), ArticleService.micros(a.getFirstPublishedAt()),
                ArticleService.micros(a.getUpdatedAt()));
    }

    private static MyArticleResponse toResponse(Article a) {
        return new MyArticleResponse(a.getId(), a.getTitle(), a.getSlug(), a.getCategoryId(), a.getSummary(),
                a.getContent(), a.getCoverImageUrl(), a.getStatus(), a.getReviewNote(),
                ArticleService.micros(a.getSubmittedAt()), ArticleService.micros(a.getFirstPublishedAt()),
                ArticleService.micros(a.getUpdatedAt()));
    }
}
