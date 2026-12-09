package com.petcare.module.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.care.api.NotificationApi;
import com.petcare.module.care.api.NotificationApi.NotificationRequest;
import com.petcare.module.content.dto.ApproveArticleRequest;
import com.petcare.module.content.dto.CreateMyArticleRequest;
import com.petcare.module.content.dto.MyArticleResponse;
import com.petcare.module.content.dto.ReviewNoteRequest;
import com.petcare.module.content.dto.UpdateMyArticleRequest;
import com.petcare.module.content.entity.Article;
import com.petcare.module.content.entity.ArticleStatus;
import com.petcare.module.content.repository.ArticleCategoryRepository;
import com.petcare.module.content.repository.ArticleRepository;
import com.petcare.module.identity.api.NotificationTemplateCode;
import com.petcare.module.identity.api.Role;
import com.petcare.module.identity.api.StaffDirectoryApi;
import com.petcare.module.identity.api.StaffDirectoryApi.StaffSummary;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

class DoctorArticleServiceTest {

    private static final long VET_ID = 6L;
    private static final long MANAGER_ID = 2L;
    private static final long ARTICLE_ID = 55L;
    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ArticleCategoryRepository categories = mock(ArticleCategoryRepository.class);
    private final StaffDirectoryApi staff = mock(StaffDirectoryApi.class);
    private final NotificationApi notifications = mock(NotificationApi.class);
    private final AuditRecorder audit = mock(AuditRecorder.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);

    private DoctorArticleService service;

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.accountId()).thenReturn(VET_ID);
        when(articles.saveAndFlush(any(Article.class))).thenAnswer(call -> {
            Article a = call.getArgument(0);
            if (a.getId() == null) {
                ReflectionTestUtils.setField(a, "id", ARTICLE_ID);
            }
            return a;
        });
        when(staff.findStaff(VET_ID))
                .thenReturn(Optional.of(new StaffSummary(VET_ID, "BS. Võ Minh Khôi", Role.VET, 1L, true, true)));
        service = new DoctorArticleService(articles, categories, staff, notifications, audit, scope,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Article doctorArticle(ArticleStatus status, Long categoryId) {
        Article article = Article.doctorDraft(categoryId, "Chăm sóc răng miệng", "cham-soc-rang-mieng", null, null,
                "<p>Đánh răng mỗi tuần.</p>", "BS. Võ Minh Khôi", VET_ID);
        ReflectionTestUtils.setField(article, "id", ARTICLE_ID);
        article.setStatus(status);
        if (status == ArticleStatus.PENDING_REVIEW) {
            article.setSubmittedAt(NOW);
        }
        if (status == ArticleStatus.REJECTED) {
            article.setReviewNote("Cần dẫn nguồn");
        }
        when(articles.findByIdAndAuthorAccountIdForUpdate(ARTICLE_ID, VET_ID)).thenReturn(Optional.of(article));
        when(articles.findByIdForUpdate(ARTICLE_ID)).thenReturn(Optional.of(article));
        return article;
    }

    @Test
    void createMyDraftAllowsNullCategoryAndGeneratesUniqueSlug() {
        when(articles.existsBySlug("cham-soc-rang-mieng-cho-meo")).thenReturn(true);
        when(articles.existsBySlug("cham-soc-rang-mieng-cho-meo-2")).thenReturn(false);

        MyArticleResponse created = service.createMy(new CreateMyArticleRequest("Chăm sóc răng miệng cho mèo", null,
                "Tóm tắt", "<p onclick=\"x()\">Nội dung</p><script>alert(1)</script>", null));

        assertThat(created.status()).isEqualTo(ArticleStatus.DRAFT);
        assertThat(created.categoryId()).isNull();
        assertThat(created.slug()).isEqualTo("cham-soc-rang-mieng-cho-meo-2");
        assertThat(created.content()).isEqualTo("<p>Nội dung</p>");
    }

    @Test
    void createMyWithUnknownCategoryThrowsBrBv01() {
        when(categories.lockForShare(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createMy(
                new CreateMyArticleRequest("Tiêu đề", 99L, null, "<p>Nội dung</p>", null)))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("BR-BV-01");
    }

    @Test
    void updateRejectedArticleMovesBackToDraftAndClearsReviewNote() {
        Article article = doctorArticle(ArticleStatus.REJECTED, 1L);

        MyArticleResponse updated = service.updateMy(ARTICLE_ID,
                new UpdateMyArticleRequest(null, null, null, "<p>Đã bổ sung nguồn tham khảo.</p>", null));

        assertThat(updated.status()).isEqualTo(ArticleStatus.DRAFT);
        assertThat(updated.reviewNote()).isNull();
        assertThat(article.getSubmittedAt()).isNull();
    }

    @Test
    void updatePendingReviewArticleThrows409() {
        doctorArticle(ArticleStatus.PENDING_REVIEW, 1L);

        assertThatThrownBy(() -> service.updateMy(ARTICLE_ID,
                new UpdateMyArticleRequest("Sửa", null, null, null, null)))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void submitWithoutCategoryThrowsBrBv01() {
        doctorArticle(ArticleStatus.DRAFT, null);

        assertThatThrownBy(() -> service.submit(ARTICLE_ID))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("BR-BV-01");
        verifyNoInteractions(notifications);
    }

    @Test
    void submitNotifiesActiveSuperManagers() {
        doctorArticle(ArticleStatus.DRAFT, 1L);
        when(staff.findActiveSuperManagerIds()).thenReturn(List.of(MANAGER_ID));

        MyArticleResponse submitted = service.submit(ARTICLE_ID);

        assertThat(submitted.status()).isEqualTo(ArticleStatus.PENDING_REVIEW);
        assertThat(submitted.submittedAt()).isEqualTo(NOW);
        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notifications).enqueue(captor.capture());
        assertThat(captor.getValue().templateCode()).isEqualTo(NotificationTemplateCode.ARTICLE_REVIEW_SUBMITTED_APP);
        assertThat(captor.getValue().recipientAccountId()).isEqualTo(MANAGER_ID);
        assertThat(captor.getValue().linkUrl()).isEqualTo("/admin/articles/review");
    }

    @Test
    void withdrawPendingMovesToDraft() {
        doctorArticle(ArticleStatus.PENDING_REVIEW, 1L);

        MyArticleResponse withdrawn = service.withdraw(ARTICLE_ID);

        assertThat(withdrawn.status()).isEqualTo(ArticleStatus.DRAFT);
        assertThat(withdrawn.submittedAt()).isNull();
    }

    @Test
    void approvePublishesArticleAuditsAndNotifiesVet() {
        when(principal.accountId()).thenReturn(MANAGER_ID);
        Article article = doctorArticle(ArticleStatus.PENDING_REVIEW, 1L);
        when(categories.lockForShare(2L)).thenReturn(Optional.of(2L));

        MyArticleResponse approved = service.approve(ARTICLE_ID, new ApproveArticleRequest(2L));

        assertThat(approved.status()).isEqualTo(ArticleStatus.PUBLISHED);
        assertThat(approved.categoryId()).isEqualTo(2L);
        assertThat(approved.publishedAt()).isEqualTo(NOW);
        assertThat(article.getReviewedBy()).isEqualTo(MANAGER_ID);
        verify(audit).record(any(AuditEntry.class));
        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notifications).enqueue(captor.capture());
        assertThat(captor.getValue().templateCode()).isEqualTo(NotificationTemplateCode.ARTICLE_REVIEW_APPROVED_APP);
        assertThat(captor.getValue().recipientAccountId()).isEqualTo(VET_ID);
    }

    @Test
    void rejectWithoutReasonThrowsBrBv06AndWithReasonNotifiesVet() {
        when(principal.accountId()).thenReturn(MANAGER_ID);
        doctorArticle(ArticleStatus.PENDING_REVIEW, 1L);

        assertThatThrownBy(() -> service.reject(ARTICLE_ID, new ReviewNoteRequest("   ")))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("BR-BV-06");

        MyArticleResponse rejected = service.reject(ARTICLE_ID, new ReviewNoteRequest("Cần thêm ảnh minh họa"));

        assertThat(rejected.status()).isEqualTo(ArticleStatus.REJECTED);
        assertThat(rejected.reviewNote()).isEqualTo("Cần thêm ảnh minh họa");
        verify(audit).record(any(AuditEntry.class));
        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notifications).enqueue(captor.capture());
        assertThat(captor.getValue().templateCode()).isEqualTo(NotificationTemplateCode.ARTICLE_REVIEW_REJECTED_APP);
        assertThat(captor.getValue().payload()).containsEntry("ghi_chu_duyet", "Cần thêm ảnh minh họa");
    }
}

