package com.petcare.module.branch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.appointment.api.AppointmentQueryApi;
import com.petcare.module.appointment.api.AppointmentQueryApi.BookedSlot;
import com.petcare.module.boarding.api.BoardingQueryApi;
import com.petcare.module.boarding.api.BoardingQueryApi.BookedStay;
import com.petcare.module.branch.api.BranchClinicCancellationEvent;
import com.petcare.module.branch.api.BranchClinicCancellationEvent.Cause;
import com.petcare.module.branch.dto.BranchLifecycleResponse;
import com.petcare.module.branch.dto.CloseBranchRequest;
import com.petcare.module.branch.dto.ClosureImpactResponse;
import com.petcare.module.branch.dto.SuspendBranchRequest;
import com.petcare.module.branch.entity.Branch;
import com.petcare.module.branch.entity.BranchStatus;
import com.petcare.module.branch.fsm.BranchTransitionHandler;
import com.petcare.module.branch.repository.BranchRepository;
import com.petcare.module.branch.repository.OpeningHoursRepository;
import com.petcare.module.care.api.CareTaskApi;
import com.petcare.module.identity.api.StaffDirectoryApi;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.inventory.api.StockQueryApi.StockTotals;
import com.petcare.module.sales.api.CashierShiftQueryApi;
import com.petcare.module.sales.api.OrderQueryApi;
import com.petcare.module.shop.api.OnlineOrderQueryApi;
import com.petcare.module.visit.api.VisitQueryApi;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

@ExtendWith(MockitoExtension.class)
class BranchLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");

    @Mock BranchRepository branches;
    @Mock OpeningHoursRepository openingHours;
    @Mock AppointmentQueryApi appointments;
    @Mock BoardingQueryApi boardings;
    @Mock VisitQueryApi visits;
    @Mock CashierShiftQueryApi shifts;
    @Mock OrderQueryApi orders;
    @Mock OnlineOrderQueryApi onlineOrders;
    @Mock CareTaskApi careTasks;
    @Mock StockQueryApi stock;
    @Mock StaffDirectoryApi staff;
    @Mock ApplicationEventPublisher events;
    @Mock AuditRecorder audit;
    @Mock BranchScope scope;
    @Mock SecurityPrincipal principal;

    BranchLifecycleService service;

    @BeforeEach
    void setUp() {
        lenient().when(scope.current()).thenReturn(principal);
        lenient().when(principal.accountId()).thenReturn(99L);
        lenient().when(stock.sumQuantityByBranch(any())).thenReturn(new StockTotals(0, 0));
        service = new BranchLifecycleService(branches, openingHours, new BranchTransitionHandler(), appointments,
                boardings, visits, shifts, orders, onlineOrders, careTasks, stock, staff, events, audit, scope,
                Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh")));
    }

    private static Branch branch(Long id, BranchStatus status) {
        Branch b = new Branch("CN Test", "Địa chỉ", "0281234567", new BigDecimal("10.7"), new BigDecimal("106.7"), false);
        ReflectionTestUtils.setField(b, "id", id);
        ReflectionTestUtils.setField(b, "status", status);
        return b;
    }

    @Test
    void closureImpactComputesBlockersCorrectly() {
        when(branches.existsById(1L)).thenReturn(true);
        when(appointments.countBookedByBranch(1L)).thenReturn(2L);
        when(boardings.countBookedByBranch(1L)).thenReturn(1L);
        when(visits.countOpenByBranch(1L)).thenReturn(1L);
        when(orders.countOpenByBranch(1L)).thenReturn(3L);
        when(stock.sumQuantityByBranch(1L)).thenReturn(new StockTotals(2, 15));
        when(staff.countActiveByBranch(1L)).thenReturn(4);

        ClosureImpactResponse impact = service.getClosureImpact(1L);

        assertThat(impact.bookedAppointments()).isEqualTo(3);
        assertThat(impact.suspendBlockers()).hasSize(1);
        assertThat(impact.closeBlockers()).hasSize(4);
    }

    @Test
    void suspendCancelsBookedReassignsCareTasksAndAudits() {
        Branch b = branch(1L, BranchStatus.ACTIVE);
        Branch target = branch(2L, BranchStatus.ACTIVE);
        when(branches.findByIdForUpdate(1L)).thenReturn(Optional.of(b));
        when(branches.findByIdForUpdate(2L)).thenReturn(Optional.of(target));
        when(branches.saveAndFlush(any(Branch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(appointments.findBookedFrom(any(), any())).thenReturn(List.of(
                new BookedSlot(10L, "LH-1", 1L, 5L, 6L, LocalDate.of(2026, 12, 10), LocalTime.of(9, 0))));
        when(boardings.findBookedFrom(any(), any())).thenReturn(List.of(
                new BookedStay(20L, "LT-1", 5L, 6L, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 12))));

        BranchLifecycleResponse res = service.suspendBranch(1L,
                new SuspendBranchRequest(" Sửa chữa ", LocalDate.of(2026, 12, 20), true, 2L));

        assertThat(res.status()).isEqualTo(BranchStatus.SUSPENDED);
        assertThat(res.reason()).isEqualTo("Sửa chữa");
        assertThat(res.suspendedAt()).isEqualTo(NOW);
        ArgumentCaptor<BranchClinicCancellationEvent> captor = ArgumentCaptor.forClass(BranchClinicCancellationEvent.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().cause()).isEqualTo(Cause.BRANCH_SUSPENDED);
        assertThat(captor.getValue().appointmentIds()).containsExactly(10L);
        assertThat(captor.getValue().boardingBookingIds()).containsExactly(20L);
        verify(careTasks).reassignBranch(1L, 2L);
        verify(audit).record(any());
    }

    @Test
    void suspendRejectsBookedWhenCancelBookingsFalse_BR_CN_09() {
        Branch b = branch(1L, BranchStatus.ACTIVE);
        when(branches.findByIdForUpdate(1L)).thenReturn(Optional.of(b));
        when(appointments.findBookedFrom(any(), any())).thenReturn(List.of(
                new BookedSlot(10L, "LH-1", 1L, 5L, 6L, LocalDate.of(2026, 12, 10), LocalTime.of(9, 0))));
        when(boardings.findBookedFrom(any(), any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.suspendBranch(1L, new SuspendBranchRequest("Bảo trì", null, false, null)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-CN-09"));
    }

    @Test
    void suspendRejectsOpenVisits_BR_CN_08() {
        Branch b = branch(1L, BranchStatus.ACTIVE);
        when(branches.findByIdForUpdate(1L)).thenReturn(Optional.of(b));
        when(visits.countOpenByBranch(1L)).thenReturn(2L);

        assertThatThrownBy(() -> service.suspendBranch(1L, new SuspendBranchRequest("Bảo trì", null, true, null)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-CN-08"));
    }

    @Test
    void suspendRejectsSelfOrNonActiveTarget_BR_CN_09() {
        Branch b = branch(1L, BranchStatus.ACTIVE);
        Branch draftTarget = branch(2L, BranchStatus.DRAFT);
        when(branches.findByIdForUpdate(1L)).thenReturn(Optional.of(b));
        when(branches.findByIdForUpdate(2L)).thenReturn(Optional.of(draftTarget));

        assertThatThrownBy(() -> service.suspendBranch(1L, new SuspendBranchRequest("Bảo trì", null, true, 1L)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-CN-09"));
        assertThatThrownBy(() -> service.suspendBranch(1L, new SuspendBranchRequest("Bảo trì", null, true, 2L)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-CN-09"));
    }

    @Test
    void resumeRejectsDraftBranchWith409() {
        Branch draft = branch(1L, BranchStatus.DRAFT);
        when(branches.findByIdForUpdate(1L)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.resumeBranch(1L)).isInstanceOf(InvalidStateTransitionException.class);
        verify(branches, never()).saveAndFlush(any());
    }

    @Test
    void resumeRequiresManagerAndOpeningHoursAndClearsSuspendFields() {
        Branch suspended = branch(1L, BranchStatus.SUSPENDED);
        suspended.suspend(NOW.minusSeconds(60), "Tạm nghỉ", LocalDate.of(2026, 12, 15));
        when(branches.findByIdForUpdate(1L)).thenReturn(Optional.of(suspended));
        when(staff.countBranchManagers(1L)).thenReturn(0);
        when(openingHours.existsByBranchIdAndOpen1IsNotNull(1L)).thenReturn(false);

        assertThatThrownBy(() -> service.resumeBranch(1L))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-QT-04"));

        when(staff.countBranchManagers(1L)).thenReturn(1);
        when(openingHours.existsByBranchIdAndOpen1IsNotNull(1L)).thenReturn(true);
        when(branches.saveAndFlush(any(Branch.class))).thenAnswer(inv -> inv.getArgument(0));

        BranchLifecycleResponse res = service.resumeBranch(1L);
        assertThat(res.status()).isEqualTo(BranchStatus.ACTIVE);
        assertThat(res.suspendedAt()).isNull();
        assertThat(suspended.getSuspendReason()).isNull();
        assertThat(suspended.getExpectedResumeOn()).isNull();
    }

    @Test
    void closeAllowedFromSuspendedAndBlocksOnStockOrStaff() {
        Branch suspended = branch(1L, BranchStatus.SUSPENDED);
        suspended.suspend(NOW.minusSeconds(120), "Tạm ngừng", null);
        when(branches.findByIdForUpdate(1L)).thenReturn(Optional.of(suspended));
        when(stock.sumQuantityByBranch(1L)).thenReturn(new StockTotals(1, 5));

        assertThatThrownBy(() -> service.closeBranch(1L, new CloseBranchRequest("Đóng hẳn", true, null)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-CN-08"));

        when(stock.sumQuantityByBranch(1L)).thenReturn(new StockTotals(0, 0));
        when(branches.saveAndFlush(any(Branch.class))).thenAnswer(inv -> inv.getArgument(0));

        BranchLifecycleResponse res = service.closeBranch(1L, new CloseBranchRequest("Đóng hẳn", true, null));
        assertThat(res.status()).isEqualTo(BranchStatus.CLOSED);
        assertThat(res.closedAt()).isEqualTo(NOW);
        verify(careTasks).cancelOpenByBranch(1L, "Chi nhánh đóng cửa: Đóng hẳn");
    }
}

