package com.petcare.module.branch.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;

/** UC13 — xem trước tồn đọng, tạm ngừng, mở lại, đóng cửa chi nhánh (BR-CN-06…10, FSM #20). */
@Service
public class BranchLifecycleService {

    private static final LocalDate ALL_BOOKINGS_FROM = LocalDate.of(1970, 1, 1);

    private final BranchRepository branches;
    private final OpeningHoursRepository openingHours;
    private final BranchTransitionHandler transitions;
    private final AppointmentQueryApi appointments;
    private final BoardingQueryApi boardings;
    private final VisitQueryApi visits;
    private final CashierShiftQueryApi shifts;
    private final OrderQueryApi orders;
    private final OnlineOrderQueryApi onlineOrders;
    private final CareTaskApi careTasks;
    private final StockQueryApi stock;
    private final StaffDirectoryApi staff;
    private final ApplicationEventPublisher events;
    private final AuditRecorder audit;
    private final BranchScope scope;
    private final Clock clock;

    public BranchLifecycleService(BranchRepository branches, OpeningHoursRepository openingHours,
            BranchTransitionHandler transitions, AppointmentQueryApi appointments, BoardingQueryApi boardings,
            VisitQueryApi visits, CashierShiftQueryApi shifts, OrderQueryApi orders,
            OnlineOrderQueryApi onlineOrders, CareTaskApi careTasks, StockQueryApi stock,
            StaffDirectoryApi staff, ApplicationEventPublisher events, AuditRecorder audit,
            BranchScope scope, Clock clock) {
        this.branches = branches;
        this.openingHours = openingHours;
        this.transitions = transitions;
        this.appointments = appointments;
        this.boardings = boardings;
        this.visits = visits;
        this.shifts = shifts;
        this.orders = orders;
        this.onlineOrders = onlineOrders;
        this.careTasks = careTasks;
        this.stock = stock;
        this.staff = staff;
        this.events = events;
        this.audit = audit;
        this.scope = scope;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ClosureImpactResponse getClosureImpact(Long branchId) {
        if (!branches.existsById(branchId)) {
            throw notFound(branchId);
        }
        return computeImpact(branchId);
    }

    @Transactional
    public BranchLifecycleResponse suspendBranch(Long branchId, SuspendBranchRequest request) {
        Long targetId = request.careTaskTargetBranchId();
        Branch branch = lockBranchesForLeave(branchId, targetId);
        BranchStatus before = branch.getStatus();
        transitions.validateTransition(before, BranchStatus.SUSPENDED);

        ClosureImpactResponse impact = computeImpact(branchId);
        if (!impact.suspendBlockers().isEmpty()) {
            throw new BusinessRuleViolationException("BR-CN-08",
                    "Không tạm ngừng được chi nhánh: " + String.join("; ", impact.suspendBlockers()));
        }

        List<Long> apptIds = appointments.findBookedFrom(branchId, ALL_BOOKINGS_FROM).stream()
                .map(BookedSlot::appointmentId).toList();
        List<Long> stayIds = boardings.findBookedFrom(branchId, ALL_BOOKINGS_FROM).stream()
                .map(BookedStay::bookingId).toList();
        int totalBooked = apptIds.size() + stayIds.size();
        if (totalBooked > 0 && !Boolean.TRUE.equals(request.cancelBookings())) {
            throw new BusinessRuleViolationException("BR-CN-09",
                    "Chi nhánh còn " + totalBooked + " lịch hẹn và đặt chỗ lưu trú đang chờ; hãy chọn hủy hàng loạt để tiếp tục");
        }

        String reason = request.reason().trim();
        branch.suspend(Instant.now(clock), reason, request.expectedResumeOn());
        branches.saveAndFlush(branch);

        if (totalBooked > 0) {
            events.publishEvent(new BranchClinicCancellationEvent(branchId, Cause.BRANCH_SUSPENDED,
                    apptIds, stayIds, scope.current().accountId()));
        }
        handleOpenCareTasks(branchId, targetId, "Chi nhánh tạm ngừng: " + reason);
        audit.record(AuditEntry.of(BranchAuditActions.BRANCH_SUSPENDED).entity("branches", branchId)
                .before(Map.of("status", before.name()))
                .after(Map.of("status", branch.getStatus().name(), "reason", reason)));

        return new BranchLifecycleResponse(branch.getId(), branch.getStatus(), branch.getSuspendedAt(),
                branch.getExpectedResumeOn(), branch.getClosedAt(), branch.getSuspendReason());
    }

    @Transactional
    public BranchLifecycleResponse resumeBranch(Long branchId) {
        Branch branch = branches.findByIdForUpdate(branchId).orElseThrow(() -> notFound(branchId));
        BranchStatus before = branch.getStatus();
        // FSM cũng cho phép DRAFT -> ACTIVE (dùng cho /activate); mở lại chỉ nhận SUSPENDED.
        if (before != BranchStatus.SUSPENDED) {
            throw new InvalidStateTransitionException("Chi nhánh", before.name(), BranchStatus.ACTIVE.name());
        }
        transitions.validateTransition(before, BranchStatus.ACTIVE);

        boolean noManager = staff.countBranchManagers(branchId) < 1;
        boolean noHours = !openingHours.existsByBranchIdAndOpen1IsNotNull(branchId);
        if (noManager || noHours) {
            List<String> missing = new ArrayList<>();
            if (noManager) {
                missing.add("chưa có BRANCH_MANAGER đang hoạt động");
            }
            if (noHours) {
                missing.add("chưa cấu hình giờ mở cửa");
            }
            throw new BusinessRuleViolationException(noManager ? "BR-QT-04" : "BR-CN-01",
                    "Không mở lại được chi nhánh: " + String.join(", ", missing));
        }

        branch.resume();
        branches.saveAndFlush(branch);
        audit.record(AuditEntry.of(BranchAuditActions.BRANCH_RESUMED).entity("branches", branchId)
                .before(Map.of("status", before.name()))
                .after(Map.of("status", branch.getStatus().name())));

        return new BranchLifecycleResponse(branch.getId(), branch.getStatus(), null, null, null, null);
    }

    @Transactional
    public BranchLifecycleResponse closeBranch(Long branchId, CloseBranchRequest request) {
        Long targetId = request.careTaskTargetBranchId();
        Branch branch = lockBranchesForLeave(branchId, targetId);
        BranchStatus before = branch.getStatus();
        transitions.validateTransition(before, BranchStatus.CLOSED);

        ClosureImpactResponse impact = computeImpact(branchId);
        if (!impact.closeBlockers().isEmpty()) {
            throw new BusinessRuleViolationException("BR-CN-08",
                    "Không đóng cửa được chi nhánh: " + String.join("; ", impact.closeBlockers()));
        }

        List<Long> apptIds = appointments.findBookedFrom(branchId, ALL_BOOKINGS_FROM).stream()
                .map(BookedSlot::appointmentId).toList();
        List<Long> stayIds = boardings.findBookedFrom(branchId, ALL_BOOKINGS_FROM).stream()
                .map(BookedStay::bookingId).toList();
        int totalBooked = apptIds.size() + stayIds.size();
        if (totalBooked > 0 && !Boolean.TRUE.equals(request.cancelBookings())) {
            throw new BusinessRuleViolationException("BR-CN-09",
                    "Chi nhánh còn " + totalBooked + " lịch hẹn và đặt chỗ lưu trú đang chờ; hãy chọn hủy hàng loạt để tiếp tục");
        }

        String reason = request.reason().trim();
        branch.close(Instant.now(clock), reason);
        branches.saveAndFlush(branch);

        if (totalBooked > 0) {
            events.publishEvent(new BranchClinicCancellationEvent(branchId, Cause.BRANCH_CLOSED,
                    apptIds, stayIds, scope.current().accountId()));
        }
        handleOpenCareTasks(branchId, targetId, "Chi nhánh đóng cửa: " + reason);
        audit.record(AuditEntry.of(BranchAuditActions.BRANCH_CLOSED).entity("branches", branchId)
                .before(Map.of("status", before.name()))
                .after(Map.of("status", branch.getStatus().name(), "reason", reason)));

        return new BranchLifecycleResponse(branch.getId(), branch.getStatus(), branch.getSuspendedAt(),
                branch.getExpectedResumeOn(), branch.getClosedAt(), branch.getCloseReason());
    }

    private Branch lockBranchesForLeave(Long branchId, Long targetBranchId) {
        if (targetBranchId == null) {
            return branches.findByIdForUpdate(branchId).orElseThrow(() -> notFound(branchId));
        }
        if (targetBranchId.equals(branchId)) {
            throw new BusinessRuleViolationException("BR-CN-09",
                    "Chi nhánh nhận Care Task phải là chi nhánh khác đang hoạt động");
        }
        Branch source = null;
        Branch target = null;
        if (branchId < targetBranchId) {
            source = branches.findByIdForUpdate(branchId).orElseThrow(() -> notFound(branchId));
            target = branches.findByIdForUpdate(targetBranchId).orElse(null);
        } else {
            target = branches.findByIdForUpdate(targetBranchId).orElse(null);
            source = branches.findByIdForUpdate(branchId).orElseThrow(() -> notFound(branchId));
        }
        if (target == null || target.getStatus() != BranchStatus.ACTIVE) {
            throw new BusinessRuleViolationException("BR-CN-09",
                    "Chi nhánh nhận Care Task phải là chi nhánh khác đang hoạt động");
        }
        return source;
    }

    private void handleOpenCareTasks(Long branchId, Long targetId, String cancelReason) {
        if (targetId != null) {
            careTasks.reassignBranch(branchId, targetId);
        } else {
            careTasks.cancelOpenByBranch(branchId, truncate300(cancelReason));
        }
    }

    private ClosureImpactResponse computeImpact(Long branchId) {
        int bookedAppointments = toInt(appointments.countBookedByBranch(branchId) + boardings.countBookedByBranch(branchId));
        int activeBoardingStays = toInt(boardings.countActiveStaysByBranch(branchId));
        int openVisits = toInt(visits.countOpenByBranch(branchId));
        int openCashierShifts = toInt(shifts.countOpenShifts(branchId));
        int openOrders = toInt(orders.countOpenByBranch(branchId));
        int unfinishedOnlineOrders = toInt(onlineOrders.countUnfinishedByBranch(branchId));
        int openCareTasks = toInt(careTasks.countOpenByBranch(branchId));
        int inTransitTransfers = toInt(stock.countInTransitTransfersByBranch(branchId));
        int openStockCounts = toInt(stock.countOpenStockCountsByBranch(branchId));
        StockTotals totals = stock.sumQuantityByBranch(branchId);
        int stockItemCount = totals == null ? 0 : toInt(totals.productCount());
        int stockTotalQuantity = totals == null ? 0 : toInt(totals.totalQuantity());
        int activeStaff = staff.countActiveByBranch(branchId);

        List<String> suspendBlockers = new ArrayList<>();
        if (openVisits > 0) {
            suspendBlockers.add("còn " + openVisits + " lượt khám đang mở");
        }
        if (activeBoardingStays > 0) {
            suspendBlockers.add("còn " + activeBoardingStays + " thú đang trong chuồng lưu trú");
        }
        if (openCashierShifts > 0) {
            suspendBlockers.add("còn " + openCashierShifts + " ca thu ngân đang mở");
        }

        List<String> closeBlockers = new ArrayList<>(suspendBlockers);
        if (openOrders > 0) {
            closeBlockers.add("còn " + openOrders + " Order chưa thanh toán (OPEN / PENDING)");
        }
        if (unfinishedOnlineOrders > 0) {
            closeBlockers.add("còn " + unfinishedOnlineOrders + " đơn online chưa hoàn tất hoặc hủy");
        }
        if (inTransitTransfers > 0) {
            closeBlockers.add("còn " + inTransitTransfers + " phiếu chuyển kho đang vận chuyển");
        }
        if (openStockCounts > 0) {
            closeBlockers.add("còn " + openStockCounts + " phiên kiểm kê đang mở");
        }
        if (stockTotalQuantity > 0) {
            closeBlockers.add("còn tồn kho " + stockTotalQuantity + " đơn vị của " + stockItemCount
                    + " mặt hàng (chuyển kho hoặc điều chỉnh giảm trước)");
        }
        if (activeStaff > 0) {
            closeBlockers.add("còn " + activeStaff + " nhân viên đang hoạt động gắn chi nhánh (điều chuyển hoặc vô hiệu hóa trước)");
        }

        return new ClosureImpactResponse(bookedAppointments, activeBoardingStays, openVisits, openCashierShifts,
                openOrders, unfinishedOnlineOrders, openCareTasks, inTransitTransfers, openStockCounts,
                stockItemCount, stockTotalQuantity, activeStaff, List.copyOf(suspendBlockers), List.copyOf(closeBlockers));
    }

    private static int toInt(long value) {
        return Math.toIntExact(Math.min(value, Integer.MAX_VALUE));
    }

    private static String truncate300(String text) {
        return text.length() <= 300 ? text : text.substring(0, 300);
    }

    private static ResourceNotFoundException notFound(Long branchId) {
        return new ResourceNotFoundException("Chi nhánh", branchId);
    }
}

