package com.petcare.module.branch.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.branch.entity.Branch;
import com.petcare.module.branch.entity.BranchServiceSettingId;
import com.petcare.module.branch.entity.SlotQuota;
import com.petcare.module.branch.repository.BranchQuotaDefaultRepository;
import com.petcare.module.branch.entity.BranchQuotaDefaultId;
import com.petcare.module.branch.repository.BranchRepository;
import com.petcare.module.branch.repository.BranchServiceSettingRepository;
import com.petcare.module.branch.repository.SlotQuotaRepository;
import com.petcare.module.branch.repository.HolidayRepository;
import com.petcare.module.catalog.api.ServiceGroup;

/** Cài đặt {@link BranchQueryApi} (CN): chỉ đọc, cho identity, appointment, visit, sales, content (06 §2). */
@Service
@Transactional(readOnly = true)
public class BranchQueryService implements BranchQueryApi {

    /** Quota khi không có quota riêng của khung lẫn quota mặc định của nhóm (BR-LH-03). */
    static final int FALLBACK_QUOTA = 1;

    private final BranchRepository branches;
    private final HolidayRepository holidays;
    private final BranchServiceSettingRepository serviceSettings;
    private final BranchQuotaDefaultRepository quotaDefaults;
    private final SlotQuotaRepository slotQuotas;
    private final ScheduleLoader scheduleLoader;

    public BranchQueryService(BranchRepository branches, HolidayRepository holidays,
            BranchServiceSettingRepository serviceSettings, BranchQuotaDefaultRepository quotaDefaults,
            SlotQuotaRepository slotQuotas, ScheduleLoader scheduleLoader) {
        this.branches = branches;
        this.holidays = holidays;
        this.serviceSettings = serviceSettings;
        this.quotaDefaults = quotaDefaults;
        this.slotQuotas = slotQuotas;
        this.scheduleLoader = scheduleLoader;
    }

    @Override
    public Optional<BranchSummary> findBranch(Long branchId) {
        return branches.findById(branchId).map(BranchQueryService::toSummary);
    }

    @Override
    public List<BranchSummary> listActiveBranches() {
        return branches.findAll((root, query, cb) -> cb.equal(root.get("status"),
                        com.petcare.module.branch.entity.BranchStatus.ACTIVE), Sort.by("name"))
                .stream().map(BranchQueryService::toSummary).toList();
    }

    @Override
    public List<TimeRange> openingRangesOn(Long branchId, LocalDate date) {
        return scheduleLoader.load(branchId).rangesOn(date);
    }

    @Override
    public boolean isHoliday(Long branchId, LocalDate date) {
        return holidays.existsByBranchIdAndHolidayDate(branchId, date);
    }

    @Override
    public boolean isOpenAt(Long branchId, LocalDateTime at) {
        return scheduleLoader.load(branchId).isOpenAt(at);
    }

    @Override
    public Optional<LocalDateTime> nextOpeningStart(Long branchId, LocalDateTime after) {
        return scheduleLoader.load(branchId).nextOpeningStart(after);
    }

    @Override
    public boolean isServiceEnabled(Long branchId, Long serviceId) {
        return serviceSettings.findById(new BranchServiceSettingId(branchId, serviceId))
                .map(setting -> setting.isEnabled()).orElse(false);
    }

    @Override
    public List<Long> findActiveBranchIdsEnablingService(Long serviceId) {
        return serviceSettings.findActiveBranchIdsEnabling(serviceId);
    }

    @Override
    public Map<Long, List<Long>> findActiveBranchIdsEnablingServices(Collection<Long> serviceIds) {
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        if (serviceIds.isEmpty()) {
            return result;
        }
        serviceIds.forEach(id -> result.put(id, new ArrayList<>()));
        for (Object[] pair : serviceSettings.findActiveBranchPairsEnabling(serviceIds)) {
            result.get((Long) pair[0]).add((Long) pair[1]);
        }
        return result;
    }

    /** Quota theo khung chỉ có với Khám/Tiêm và Thẩm mỹ; Lưu trú không có khung giờ nên là lỗi lập trình. */
    @Override
    public int quotaFor(Long branchId, ServiceGroup group, LocalDate slotDate, LocalTime slotStart) {
        requireSlotGroup(group);
        return slotQuotas.findByBranchIdAndServiceGroupAndSlotDateAndSlotStart(branchId, group, slotDate, slotStart)
                .map(slot -> slot.getQuota())
                .or(() -> quotaDefaults.findById(new BranchQuotaDefaultId(branchId, group))
                        .map(entry -> entry.getDefaultQuota()))
                .orElse(FALLBACK_QUOTA);
    }

    /**
     * Cả ngày trong hai câu (docs/adr/0177): quota riêng của ngày (index {@code uq_slot_quotas_slot}) và quota mặc định
     * của nhóm. Cùng thứ tự BR-LH-03 với {@link #quotaFor}.
     */
    @Override
    public DayQuotas quotasOn(Long branchId, ServiceGroup group, LocalDate slotDate) {
        requireSlotGroup(group);
        Map<LocalTime, Integer> overrides = new HashMap<>();
        for (SlotQuota slot : slotQuotas.findByBranchIdAndServiceGroupAndSlotDateBetweenOrderBySlotDateAscSlotStartAsc(
                branchId, group, slotDate, slotDate)) {
            overrides.put(slot.getSlotStart(), slot.getQuota());
        }
        int defaultQuota = quotaDefaults.findById(new BranchQuotaDefaultId(branchId, group))
                .map(entry -> entry.getDefaultQuota())
                .orElse(FALLBACK_QUOTA);
        return new DayQuotas(defaultQuota, overrides);
    }

    private static void requireSlotGroup(ServiceGroup group) {
        if (group == ServiceGroup.BOARDING) {
            throw new IllegalArgumentException("Nhóm Lưu trú không có quota theo khung giờ");
        }
    }

    /** I-4 (UC90, UC92): chi nhánh {@code ACTIVE} nhận cấp cứu ngoài giờ (BR-CN-05), theo tên. */
    @Override
    public List<BranchSummary> findEmergencyBranches() {
        return branches.findAll((root, query, cb) -> cb.and(
                        cb.equal(root.get("status"), com.petcare.module.branch.entity.BranchStatus.ACTIVE),
                        cb.isTrue(root.get("acceptsAfterHoursEmergency"))), Sort.by("name", "id"))
                .stream().map(BranchQueryService::toSummary).toList();
    }

    /** I-4 (UC92): dịch vụ (kể cả loại chuồng) đang bật ở ít nhất một chi nhánh {@code ACTIVE}. */
    @Override
    public Set<Long> findServiceIdsEnabledAnywhere() {
        return new LinkedHashSet<>(serviceSettings.findServiceIdsEnabledInActiveBranches());
    }

    /** {@code BranchStatus} ở đây là enum của {@link BranchQueryApi}, không phải enum của entity. */
    private static BranchSummary toSummary(Branch b) {
        return new BranchSummary(b.getId(), b.getName(), b.getAddress(), b.getPhone(),
                BranchStatus.valueOf(b.getStatus().name()), b.isAcceptsAfterHoursEmergency());
    }
}
