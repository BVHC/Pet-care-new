package com.petcare.module.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.branch.api.BranchQueryApi.BranchStatus;
import com.petcare.module.branch.api.BranchQueryApi.BranchSummary;
import com.petcare.module.content.dto.CreateFeedbackRequest;
import com.petcare.module.content.dto.MyFeedbackResponse;
import com.petcare.module.content.entity.Feedback;
import com.petcare.module.content.entity.FeedbackTopic;
import com.petcare.module.content.repository.FeedbackRepository;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

/**
 * Khách gửi feedback (UC83; BR-DG-01, BR-DG-02, BR-TK-19). Thứ tự: hồ sơ → BR-TK-19 → nội dung / điểm / chi nhánh →
 * advisory 1003 theo khách → đếm trong ngày lịch giờ Việt Nam → ghi. Giới hạn lấy từ [CFG]
 * {@code feedback.max_per_day}.
 */
class FeedbackSubmitServiceTest {

    /** 21/12 17:30 UTC = 22/12 00:30 giờ Việt Nam: "hôm nay" là 22/12, không phải 21/12. */
    private static final Instant NOW = Instant.parse("2026-12-21T17:30:00Z");
    private static final Instant VN_DAY_START = Instant.parse("2026-12-21T17:00:00Z");
    private static final Instant VN_DAY_END = Instant.parse("2026-12-22T17:00:00Z");
    private static final long ACCOUNT = 40L;
    private static final long CUSTOMER = 400L;
    private static final long BRANCH = 1L;
    private static final String TEN_CHARS = "Rất hài lò"; // đúng 10 ký tự

    private final FeedbackRepository feedbacks = mock(FeedbackRepository.class);
    private final CustomerQueryApi customers = mock(CustomerQueryApi.class);
    private final BranchQueryApi branches = mock(BranchQueryApi.class);
    private final SystemConfigApi configs = mock(SystemConfigApi.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);

    private final FeedbackSubmitService service = new FeedbackSubmitService(feedbacks, customers, branches, configs,
            scope, Clock.fixed(NOW, TimeConfig.BUSINESS_ZONE));

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.accountId()).thenReturn(ACCOUNT);
        when(customers.findCustomerIdByAccountId(ACCOUNT)).thenReturn(Optional.of(CUSTOMER));
        when(customers.findContact(CUSTOMER)).thenReturn(Optional.of(contact(false)));
        when(branches.findBranch(BRANCH)).thenReturn(Optional.of(branch(BRANCH, BranchStatus.ACTIVE)));
        when(configs.getInt(ConfigKey.FEEDBACK_MAX_PER_DAY)).thenReturn(5);
        when(feedbacks.saveAndFlush(any())).thenAnswer(inv -> {
            Feedback f = inv.getArgument(0);
            ReflectionTestUtils.setField(f, "id", 900L);
            return f;
        });
    }

    @Test
    @DisplayName("BR-TK-19: hồ sơ đang chờ quyết định liên kết → 400 trước mọi kiểm tra nội dung, không khóa, không ghi")
    void pendingLinkDecisionBlocksBeforeContentChecks() {
        when(customers.findContact(CUSTOMER)).thenReturn(Optional.of(contact(true)));

        assertThatThrownBy(() -> service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, 9, "ngắn")))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-TK-19"));
        assertNothingWritten();
    }

    @Test
    @DisplayName("BR-DG-01: nội dung 9 ký tự (sau strip) hoặc 2001 ký tự → 400, không khóa, không ghi")
    void contentOutsideTenToTwoThousandIsRejected() {
        for (String content : new String[] {"  Rất hài l  ", "a".repeat(2001)}) {
            assertThatThrownBy(() -> service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, null,
                    content))).isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                        assertThat(e.getRuleId()).isEqualTo("BR-DG-01");
                        assertThat(e.getMessage()).contains("từ 10 đến 2000 ký tự");
                    });
        }
        assertNothingWritten();
    }

    @Test
    @DisplayName("BR-DG-01: biên 10 và 2000 ký tự hợp lệ; ký tự ngoài BMP (emoji) đếm là 1")
    void contentBoundariesAreAccepted() {
        service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, null, TEN_CHARS));
        service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, null, "a".repeat(2000)));
        service.submit(new CreateFeedbackRequest(FeedbackTopic.OTHER, null, null, "Tốt lắm 😀😀"));

        verify(feedbacks, org.mockito.Mockito.times(3)).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6, -1})
    @DisplayName("BR-DG-01: mức hài lòng ngoài 1–5 → 400")
    void ratingOutsideOneToFiveIsRejected(int rating) {
        assertThatThrownBy(() -> service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, rating,
                TEN_CHARS))).isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getMessage()).contains("Mức hài lòng"));
        assertNothingWritten();
    }

    @Test
    @DisplayName("BR-DG-01: mức hài lòng 1 và 5 (biên) hợp lệ, bỏ trống cũng hợp lệ")
    void ratingBoundariesAreAccepted() {
        assertThat(service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, 1, TEN_CHARS)).rating())
                .isEqualTo(1);
        assertThat(service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, 5, TEN_CHARS)).rating())
                .isEqualTo(5);
        assertThat(service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, null, TEN_CHARS)).rating())
                .isNull();
    }

    @Test
    @DisplayName("BR-DG-01: chủ đề \"Dịch vụ tại chi nhánh\" bắt buộc chọn chi nhánh; chủ đề khác thì tùy chọn")
    void branchIsRequiredOnlyForBranchService() {
        assertThatThrownBy(() -> service.submit(new CreateFeedbackRequest(FeedbackTopic.BRANCH_SERVICE, null, null,
                TEN_CHARS))).isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getMessage()).contains("chọn chi nhánh"));

        MyFeedbackResponse withBranch = service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, BRANCH, null,
                TEN_CHARS));
        assertThat(withBranch.branchId()).isEqualTo(BRANCH);
    }

    @Test
    @DisplayName("BR-DG-01: chi nhánh không ACTIVE hoặc không có → 404, không khóa")
    void inactiveOrUnknownBranchIsNotFound() {
        when(branches.findBranch(2L)).thenReturn(Optional.of(branch(2L, BranchStatus.CLOSED)));
        when(branches.findBranch(3L)).thenReturn(Optional.empty());

        for (long branchId : new long[] {2L, 3L}) {
            assertThatThrownBy(() -> service.submit(new CreateFeedbackRequest(FeedbackTopic.BRANCH_SERVICE, branchId,
                    null, TEN_CHARS))).isInstanceOf(ResourceNotFoundException.class);
        }
        assertNothingWritten();
    }

    @Test
    @DisplayName("BR-DG-01: đã gửi đủ 5 feedback trong ngày VN → 400 nêu giờ gửi lại; đếm sau advisory 1003 theo khách")
    void dailyLimitIsCheckedAfterTheCustomerLock() {
        when(feedbacks.countByCustomerIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(CUSTOMER, VN_DAY_START,
                VN_DAY_END)).thenReturn(5L);

        assertThatThrownBy(() -> service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, null,
                TEN_CHARS))).isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                    assertThat(e.getRuleId()).isEqualTo("BR-DG-01");
                    assertThat(e.getMessage()).contains("đủ 5 feedback").contains("00:00 ngày 23/12/2026");
                });
        InOrder order = inOrder(feedbacks, configs);
        order.verify(feedbacks).acquireTransactionLock(1003, (int) CUSTOMER);
        order.verify(feedbacks).countByCustomerIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(CUSTOMER,
                VN_DAY_START, VN_DAY_END);
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-DG-01: feedback thứ 5 trong ngày (đã gửi 4, biên) được nhận; nội dung lưu đã strip")
    void fifthFeedbackOfTheDayIsAccepted() {
        when(feedbacks.countByCustomerIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(CUSTOMER, VN_DAY_START,
                VN_DAY_END)).thenReturn(4L);

        MyFeedbackResponse res = service.submit(new CreateFeedbackRequest(FeedbackTopic.WEBSITE, null, 4,
                "   " + TEN_CHARS + "  "));

        ArgumentCaptor<Feedback> saved = ArgumentCaptor.forClass(Feedback.class);
        verify(feedbacks).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getCustomerId()).isEqualTo(CUSTOMER);
        assertThat(saved.getValue().getContent()).isEqualTo(TEN_CHARS);
        assertThat(res.feedbackId()).isEqualTo(900L);
    }

    @Test
    @DisplayName("BR-DG-02: khách chỉ xem lại feedback của chính mình (lọc theo hồ sơ khách của tài khoản)")
    void listMineReadsOnlyTheCallersFeedback() {
        Feedback mine = new Feedback(CUSTOMER, FeedbackTopic.WEBSITE, null, (short) 4, TEN_CHARS);
        when(feedbacks.findByCustomerIdOrderByCreatedAtDescIdDesc(CUSTOMER)).thenReturn(List.of(mine));

        assertThat(service.listMine()).singleElement().satisfies(f -> assertThat(f.rating()).isEqualTo(4));
        verify(feedbacks).findByCustomerIdOrderByCreatedAtDescIdDesc(CUSTOMER);
    }

    private void assertNothingWritten() {
        verify(feedbacks, never()).acquireTransactionLock(anyInt(), anyInt());
        verify(feedbacks, never()).saveAndFlush(any());
    }

    private static CustomerContact contact(boolean linkDecisionPending) {
        return new CustomerContact(CUSTOMER, "Nguyễn Văn A", "0901111111", null, ACCOUNT, linkDecisionPending);
    }

    private static BranchSummary branch(long id, BranchStatus status) {
        return new BranchSummary(id, "CN" + id, "addr", "0900000000", status, false);
    }
}
