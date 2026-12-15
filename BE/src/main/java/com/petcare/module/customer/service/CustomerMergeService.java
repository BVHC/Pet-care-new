package com.petcare.module.customer.service;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.customer.api.CustomerMergedEvent;
import com.petcare.module.customer.dto.CustomerMergeRequest;
import com.petcare.module.customer.dto.CustomerMergeResultResponse;
import com.petcare.module.customer.dto.MergePreviewResponse;
import com.petcare.module.customer.entity.Address;
import com.petcare.module.customer.entity.Customer;
import com.petcare.module.customer.entity.CustomerMerge;
import com.petcare.module.customer.entity.Pet;
import com.petcare.module.customer.repository.AddressRepository;
import com.petcare.module.customer.repository.CustomerMergeQueryRepository;
import com.petcare.module.customer.repository.CustomerMergeRepository;
import com.petcare.module.customer.repository.CustomerRepository;
import com.petcare.module.customer.repository.PetRepository;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;

/**
 * UC27 — xem trước và gộp hồ sơ khách trùng ({@code custmerge-v1 #1–2}, BR-KH-11…14).
 */
@Service
public class CustomerMergeService {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");

    private final CustomerRepository customers;
    private final PetRepository pets;
    private final AddressRepository addresses;
    private final CustomerMergeRepository merges;
    private final CustomerMergeQueryRepository counts;
    private final ApplicationEventPublisher events;
    private final AuditRecorder audit;
    private final BranchScope scope;
    private final Clock clock;

    public CustomerMergeService(CustomerRepository customers, PetRepository pets, AddressRepository addresses,
            CustomerMergeRepository merges, CustomerMergeQueryRepository counts,
            ApplicationEventPublisher events, AuditRecorder audit, BranchScope scope, Clock clock) {
        this.customers = customers;
        this.pets = pets;
        this.addresses = addresses;
        this.merges = merges;
        this.counts = counts;
        this.events = events;
        this.audit = audit;
        this.scope = scope;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MergePreviewResponse preview(Long targetCustomerId, Long sourceCustomerId) {
        validateDistinctPositiveIds(targetCustomerId, sourceCustomerId);
        Customer target = customers.findById(targetCustomerId)
                .orElseThrow(() -> notFound(targetCustomerId));
        Customer source = customers.findById(sourceCustomerId)
                .orElseThrow(() -> notFound(sourceCustomerId));

        List<Pet> sourcePets = pets.findByCustomer(sourceCustomerId);
        List<Pet> targetPets = pets.findByCustomer(targetCustomerId);
        List<Address> sourceAddresses = addresses.findOwnedBy(sourceCustomerId);
        List<Address> targetAddresses = addresses.findOwnedBy(targetCustomerId);
        List<Long> duplicateAddressIds = findDuplicateAddressIds(sourceAddresses, targetAddresses);

        return new MergePreviewResponse(
                targetCustomerId,
                sourceCustomerId,
                sourcePets.size(),
                sourceAddresses.size(),
                duplicateAddressIds.size(),
                counts.countAppointments(sourceCustomerId),
                counts.countBoardings(sourceCustomerId),
                counts.countOrders(sourceCustomerId),
                counts.countOnlineOrders(sourceCustomerId),
                counts.countFeedbacks(sourceCustomerId),
                counts.countCareTasks(sourceCustomerId),
                warningsOf(source, target, sourcePets, targetPets),
                blockersOf(source, target));
    }

    @Transactional
    public CustomerMergeResultResponse merge(CustomerMergeRequest request) {
        Long sourceId = request.sourceCustomerId();
        Long targetId = request.targetCustomerId();
        if (sourceId.equals(targetId)) {
            throw new BusinessRuleViolationException("BR-KH-11", "Hồ sơ nguồn phải khác hồ sơ đích");
        }

        // Khóa theo id tăng dần để tránh deadlock (04 nguyên tắc 6).
        long lowId = Math.min(sourceId, targetId);
        long highId = Math.max(sourceId, targetId);
        Customer low = customers.findByIdForUpdate(lowId).orElseThrow(() -> notFound(lowId));
        Customer high = customers.findByIdForUpdate(highId).orElseThrow(() -> notFound(highId));
        Customer source = sourceId.equals(lowId) ? low : high;
        Customer target = targetId.equals(lowId) ? low : high;

        List<String> blockers = blockersOf(source, target);
        if (!blockers.isEmpty()) {
            throw new BusinessRuleViolationException("BR-KH-11",
                    "Không gộp được: " + String.join("; ", blockers));
        }
        if (!Boolean.TRUE.equals(request.confirm())) {
            throw new BusinessRuleViolationException("BR-KH-14",
                    "Cần xem trước (merge-preview) và xác nhận trước khi gộp hồ sơ");
        }

        Instant now = clock.instant();
        int appointmentCount = counts.countAppointments(sourceId);
        int boardingCount = counts.countBoardings(sourceId);
        int orderCount = counts.countOrders(sourceId);
        int onlineOrderCount = counts.countOnlineOrders(sourceId);
        int feedbackCount = counts.countFeedbacks(sourceId);
        int careTaskCount = counts.countCareTasks(sourceId);

        int movedPets = pets.reassignCustomer(sourceId, targetId, now);
        int movedAddresses = moveAddresses(sourceId, targetId, now);

        source.markMergedInto(targetId);
        if (target.isLinkDecisionPending()
                && (target.getPhone() == null || !customers.existsUnlinkedCounterProfileWithPhone(target.getPhone()))) {
            target.clearLinkDecision();
        }
        customers.flush();

        events.publishEvent(new CustomerMergedEvent(sourceId, targetId));

        Map<String, Integer> moved = new LinkedHashMap<>();
        moved.put("pets", movedPets);
        moved.put("addresses", movedAddresses);
        moved.put("appointments", appointmentCount);
        moved.put("boardings", boardingCount);
        moved.put("orders", orderCount);
        moved.put("onlineOrders", onlineOrderCount);
        moved.put("feedbacks", feedbackCount);
        moved.put("careTasks", careTaskCount);

        CustomerMerge saved = merges.save(CustomerMerge.record(
                sourceId, targetId, scope.current().accountId(), moved, now));
        audit.record(AuditEntry.of(CustomerAuditActions.CUSTOMER_MERGED)
                .entity("customers", sourceId)
                .after(Map.of("targetCustomerId", targetId, "mergeId", saved.getId(), "moved", moved)));

        return new CustomerMergeResultResponse(saved.getId(), sourceId, targetId, moved, saved.getCreatedAt());
    }

    private int moveAddresses(Long sourceId, Long targetId, Instant now) {
        List<Address> sourceAddresses = addresses.findOwnedBy(sourceId);
        if (sourceAddresses.isEmpty()) {
            return 0;
        }
        List<Address> targetAddresses = addresses.findOwnedBy(targetId);
        boolean targetHasDefault = targetAddresses.stream().anyMatch(Address::isDefaultAddress);
        List<Long> duplicateIds = findDuplicateAddressIds(sourceAddresses, targetAddresses);

        // Xóa cờ mặc định trên sổ nguồn trước khi chuyển để tránh đụng uq_addresses_default_per_customer.
        addresses.clearDefault(sourceId, now);
        if (!duplicateIds.isEmpty()) {
            addresses.deleteByIdIn(duplicateIds);
        }
        int movedCount = addresses.reassignCustomerAsNonDefault(sourceId, targetId, now);
        if (!targetHasDefault && movedCount > 0) {
            List<Address> updatedTarget = addresses.findOwnedBy(targetId);
            if (!updatedTarget.isEmpty()) {
                addresses.markDefaultById(updatedTarget.getFirst().getId(), now);
            }
        }
        return movedCount;
    }

    private List<String> blockersOf(Customer source, Customer target) {
        List<String> blockers = new ArrayList<>();
        if (source.isMerged()) {
            blockers.add("hồ sơ nguồn #" + source.getId() + " (" + source.getFullName() + ") đã được gộp vào hồ sơ #"
                    + source.getMergedIntoId());
        }
        if (target.isMerged()) {
            blockers.add("hồ sơ đích #" + target.getId() + " (" + target.getFullName() + ") đã được gộp vào hồ sơ #"
                    + target.getMergedIntoId());
        }
        if (source.getAccountId() != null && target.getAccountId() != null) {
            blockers.add("cả hai hồ sơ đã liên kết tài khoản, mỗi hồ sơ chỉ có tối đa một tài khoản");
        }
        if (source.getAccountId() != null && target.getAccountId() == null) {
            blockers.add("hồ sơ nguồn có tài khoản nên hồ sơ đích phải là bên có tài khoản");
        }
        int openVisits = counts.countOpenVisits(source.getId());
        if (openVisits > 0) {
            blockers.add("hồ sơ nguồn còn " + openVisits + " lượt khám chưa kết thúc");
        }
        int activeBoardings = counts.countActiveBoardings(source.getId());
        if (activeBoardings > 0) {
            blockers.add("hồ sơ nguồn còn " + activeBoardings + " thú đang lưu trú");
        }
        int openOrders = counts.countOpenOrders(source.getId());
        if (openOrders > 0) {
            blockers.add("hồ sơ nguồn còn " + openOrders + " Order chưa thanh toán (OPEN / PENDING)");
        }
        return List.copyOf(blockers);
    }

    private static List<String> warningsOf(Customer source, Customer target, List<Pet> sourcePets, List<Pet> targetPets) {
        List<String> warnings = new ArrayList<>();
        if (!foldVi(source.getFullName()).equals(foldVi(target.getFullName()))) {
            warnings.add("Họ tên hai hồ sơ khác nhau (\"" + source.getFullName() + "\" và \""
                    + target.getFullName() + "\")");
        }
        if (!Objects.equals(source.getPhone(), target.getPhone())) {
            warnings.add("Số điện thoại hai hồ sơ khác nhau ("
                    + (source.getPhone() == null ? "không có" : source.getPhone()) + " và "
                    + (target.getPhone() == null ? "không có" : target.getPhone()) + ")");
        }
        if (target.isLinkDecisionPending()) {
            warnings.add("Hồ sơ đích đang chờ khách quyết định liên kết với hồ sơ tại quầy");
        }
        for (Pet sp : sourcePets) {
            String folded = foldVi(sp.getName());
            boolean hasTwin = targetPets.stream()
                    .anyMatch(tp -> tp.getSpecies() == sp.getSpecies() && foldVi(tp.getName()).equals(folded));
            if (hasTwin) {
                warnings.add("Thú \"" + sp.getName() + "\" có ở cả hai hồ sơ, nghi trùng; gộp xong lễ tân kiểm tra và xử lý sau");
            }
        }
        return List.copyOf(warnings);
    }

    private static List<Long> findDuplicateAddressIds(List<Address> sourceAddresses, List<Address> targetAddresses) {
        Set<AddressKey> seen = new HashSet<>();
        for (Address targetAddress : targetAddresses) {
            seen.add(AddressKey.of(targetAddress));
        }
        List<Long> duplicateIds = new ArrayList<>();
        for (Address sourceAddress : sourceAddresses) {
            if (!seen.add(AddressKey.of(sourceAddress))) {
                duplicateIds.add(sourceAddress.getId());
            }
        }
        return duplicateIds;
    }

    private record AddressKey(String line, String ward, String province) {
        static AddressKey of(Address address) {
            return new AddressKey(norm(address.getAddressLine()), norm(address.getWard()), norm(address.getProvince()));
        }

        private static String norm(String s) {
            return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        }
    }

    private static String foldVi(String input) {
        if (input == null) {
            return "";
        }
        String normalized = Normalizer.normalize(input.trim(), Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(normalized).replaceAll("")
                .replace('\u0111', 'd').replace('\u0110', 'D')
                .toLowerCase(Locale.ROOT);
    }

    private static void validateDistinctPositiveIds(Long targetCustomerId, Long sourceCustomerId) {
        if (targetCustomerId == null || targetCustomerId <= 0 || sourceCustomerId == null || sourceCustomerId <= 0) {
            throw new BusinessRuleViolationException("BR-KH-11", "Mã hồ sơ phải là số nguyên dương");
        }
        if (targetCustomerId.equals(sourceCustomerId)) {
            throw new BusinessRuleViolationException("BR-KH-11", "Hồ sơ nguồn phải khác hồ sơ đích");
        }
    }

    private static ResourceNotFoundException notFound(Long customerId) {
        return new ResourceNotFoundException("khách hàng", customerId);
    }
}

