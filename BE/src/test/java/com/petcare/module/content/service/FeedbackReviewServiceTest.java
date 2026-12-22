package com.petcare.module.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.branch.api.BranchQueryApi.BranchStatus;
import com.petcare.module.branch.api.BranchQueryApi.BranchSummary;
import com.petcare.module.content.entity.Feedback;
import com.petcare.module.content.entity.FeedbackTopic;
import com.petcare.module.content.exception.ContentValidationException;
import com.petcare.module.content.repository.FeedbackRepository;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.platform.exception.AccessDeniedScopeException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.AccessScope;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

/**
 * Xem feedback (UC84; BR-DG-02, BR-DG-03): SUPER_MANAGER thấy mọi feedback; BRANCH_MANAGER chỉ feedback gắn chi nhánh
 * mình; feedback không gắn chi nhánh chỉ SUPER_MANAGER. Thứ tự lỗi 404 → 403, chưa nạp entity khi chưa qua phân quyền.
 */
@SuppressWarnings("unchecked")
class FeedbackReviewServiceTest {

    private static final long OWN_BRANCH = 1L;
    private static final long OTHER_BRANCH = 2L;

    private final FeedbackRepository feedbacks = mock(FeedbackRepository.class);
    private final CustomerQueryApi customers = mock(CustomerQueryApi.class);
    private final BranchQueryApi branches = mock(BranchQueryApi.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);
    private final FeedbackReviewService service = new FeedbackReviewService(feedbacks, customers, branches, scope);

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.accessScope()).thenReturn(AccessScope.BRANCH);
        doThrow(new AccessDeniedScopeException("branch:2", "branch:1")).when(scope).check(OTHER_BRANCH);
        when(customers.findContact(400L)).thenReturn(Optional.of(
                new CustomerContact(400L, "Nguyễn Văn A", "0901111111", null, 40L, false)));
        when(branches.findBranch(OWN_BRANCH)).thenReturn(Optional.of(
                new BranchSummary(OWN_BRANCH, "CN Quận 1", "addr", "0900000000", BranchStatus.ACTIVE, false)));
    }

    @Test
    @DisplayName("BR-DG-03: BRANCH_MANAGER xem feedback chi nhánh mình, có tên khách và tên chi nhánh")
    void branchManagerSeesOwnBranchFeedback() {
        stubFeedback(10L, OWN_BRANCH);

        var res = service.get(10L);

        assertThat(res.customerName()).isEqualTo("Nguyễn Văn A");
        assertThat(res.branchName()).isEqualTo("CN Quận 1");
        verify(scope).check(OWN_BRANCH);
    }

    @Test
    @DisplayName("BR-DG-03: BRANCH_MANAGER xem feedback chi nhánh khác → 403, không nạp nội dung feedback")
    void branchManagerCannotSeeAnotherBranch() {
        stubFeedback(11L, OTHER_BRANCH);

        assertThatThrownBy(() -> service.get(11L)).isInstanceOf(AccessDeniedScopeException.class);
        verify(feedbacks, never()).findById(any());
    }

    @ParameterizedTest
    @EnumSource(value = AccessScope.class, names = "CHAIN", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("BR-DG-03: feedback không gắn chi nhánh → 403 với mọi phạm vi ngoài CHAIN")
    void feedbackWithoutBranchIsChainOnly(AccessScope accessScope) {
        when(principal.accessScope()).thenReturn(accessScope);
        stubFeedback(12L, null);

        assertThatThrownBy(() -> service.get(12L)).isInstanceOf(AccessDeniedScopeException.class);
        verify(feedbacks, never()).findById(any());
    }

    @Test
    @DisplayName("BR-DG-03: SUPER_MANAGER (CHAIN) xem được feedback không gắn chi nhánh, tên chi nhánh null")
    void superManagerSeesFeedbackWithoutBranch() {
        when(principal.accessScope()).thenReturn(AccessScope.CHAIN);
        stubFeedback(13L, null);

        assertThat(service.get(13L).branchName()).isNull();
        verify(scope, never()).check(any());
    }

    @Test
    @DisplayName("BR-DG-03: feedback không có → 404 trước khi xét phạm vi")
    void unknownFeedbackIsNotFoundBeforeScope() {
        when(feedbacks.findBranchOnlyById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(ResourceNotFoundException.class);
        verify(scope, never()).current();
    }

    @Test
    @DisplayName("BR-DG-03: danh sách lấy chi nhánh từ BranchScope.resolve (BRANCH_MANAGER bị ép về chi nhánh mình)")
    void listUsesTheResolvedBranch() {
        when(scope.resolve(OTHER_BRANCH)).thenThrow(new AccessDeniedScopeException("branch:2", "branch:1"));
        assertThatThrownBy(() -> service.list(OTHER_BRANCH, null, null, null, 0, 20))
                .isInstanceOf(AccessDeniedScopeException.class);
        verify(feedbacks, never()).findAll(any(Specification.class), any(Pageable.class));

        when(scope.resolve(null)).thenReturn(OWN_BRANCH);
        Feedback f = feedback(14L, OWN_BRANCH);
        when(feedbacks.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(f), (Pageable) inv.getArgument(1), 1));
        when(customers.findContacts(List.of(400L))).thenReturn(List.of(
                new CustomerContact(400L, "Nguyễn Văn A", "0901111111", null, 40L, false)));

        var page = service.list(null, FeedbackTopic.BRANCH_SERVICE, null, null, -1, 500);

        assertThat(page.content()).singleElement().satisfies(r -> assertThat(r.branchName()).isEqualTo("CN Quận 1"));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(feedbacks).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    @DisplayName("Khoảng ngày đảo ngược → 400 trước khi xét phạm vi; cùng một ngày (biên) hợp lệ")
    void reversedDateRangeIsRejected() {
        LocalDate day = LocalDate.of(2026, 12, 21);
        assertThatThrownBy(() -> service.list(null, null, day, day.minusDays(1), 0, 20))
                .isInstanceOf(ContentValidationException.class);
        verify(scope, never()).resolve(any());

        when(feedbacks.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<Feedback>(List.of(), (Pageable) inv.getArgument(1), 0));
        assertThat(service.list(null, null, day, day, 0, 20).content()).isEmpty();
    }

    private void stubFeedback(long id, Long branchId) {
        when(feedbacks.findBranchOnlyById(id)).thenReturn(Optional.of(new FeedbackRepository.BranchOnly() {
            @Override
            public Long getId() {
                return id;
            }

            @Override
            public Long getBranchId() {
                return branchId;
            }
        }));
        when(feedbacks.findById(id)).thenReturn(Optional.of(feedback(id, branchId)));
    }

    private static Feedback feedback(long id, Long branchId) {
        Feedback f = new Feedback(400L, FeedbackTopic.BRANCH_SERVICE, branchId, (short) 5, "Dịch vụ rất tốt");
        ReflectionTestUtils.setField(f, "id", id);
        return f;
    }
}
