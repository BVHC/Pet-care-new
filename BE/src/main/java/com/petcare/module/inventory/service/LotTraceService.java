package com.petcare.module.inventory.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.customer.api.PetQueryApi.PetSummary;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.inventory.api.StockQueryApi.LotMovement;
import com.petcare.module.inventory.dto.LotSummaryResponse;
import com.petcare.module.inventory.dto.LotTraceEventKind;
import com.petcare.module.inventory.dto.LotTraceEventResponse;
import com.petcare.module.inventory.dto.LotTraceResponse;
import com.petcare.module.inventory.entity.StockSources;
import com.petcare.module.inventory.repository.LotTraceQueryRepository;
import com.petcare.module.inventory.repository.LotTraceQueryRepository.LotRow;
import com.petcare.module.inventory.repository.LotTraceQueryRepository.OrderTraceRef;
import com.petcare.module.visit.api.VaccinationQueryApi;
import com.petcare.module.visit.api.VaccinationQueryApi.LotVaccination;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.AccessDeniedScopeException;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.model.PageResponse;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

/**
 * UC79 — truy vết lô hàng (stockops-v1 #12–13; BR-KO-13). {@code BRANCH_MANAGER} xem mọi lô chi nhánh; {@code VET}
 * chỉ xem lô thuốc và vaccine. Thông tin thú / chủ chỉ trả cho lô thuốc, vaccine; mọi lượt truy vết ghi audit.
 */
@Service
public class LotTraceService {

    static final int MAX_PAGE_SIZE = 100;
    private static final int BATCH_LIMIT = 100;

    private final LotTraceQueryRepository repo;
    private final StockQueryApi stockQuery;
    private final VaccinationQueryApi vaccinationQuery;
    private final PetQueryApi petQuery;
    private final CustomerQueryApi customerQuery;
    private final BranchScope branchScope;
    private final AuditRecorder audit;

    public LotTraceService(LotTraceQueryRepository repo, StockQueryApi stockQuery,
            VaccinationQueryApi vaccinationQuery, PetQueryApi petQuery, CustomerQueryApi customerQuery,
            BranchScope branchScope, AuditRecorder audit) {
        this.repo = repo;
        this.stockQuery = stockQuery;
        this.vaccinationQuery = vaccinationQuery;
        this.petQuery = petQuery;
        this.customerQuery = customerQuery;
        this.branchScope = branchScope;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<LotSummaryResponse> searchLots(String lotNumber, Long productId, int page, int size) {
        String needle = lotNumber == null || lotNumber.isBlank() ? null : lotNumber.strip();
        if (needle == null && productId == null) {
            throw new BusinessRuleViolationException("BR-KO-13",
                    "Vui lòng nhập số lô hoặc chọn sản phẩm để tìm lô");
        }
        SecurityPrincipal principal = branchScope.current();
        long branchId = requireBranch(principal);
        boolean medicalOnly = "VET".equals(principal.role());
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        long total = repo.countLots(branchId, needle, productId, medicalOnly);
        List<LotSummaryResponse> rows = repo.findLotsPage(branchId, needle, productId, medicalOnly,
                pageable.getOffset(), pageable.getPageSize()).stream().map(LotTraceService::toSummary).toList();
        return PageResponse.of(new PageImpl<>(rows, pageable, total));
    }

    @Transactional
    public LotTraceResponse traceLot(Long lotId) {
        LotRow lot = repo.findLotById(lotId)
                .orElseThrow(() -> new ResourceNotFoundException("lô hàng", lotId));
        SecurityPrincipal principal = branchScope.current();
        branchScope.check(lot.branchId());
        if ("VET".equals(principal.role()) && lot.productType() == ProductType.GOODS) {
            throw new AccessDeniedScopeException("productType:DRUG|VACCINE", "productType:GOODS");
        }

        List<LotMovement> movements = stockQuery.findMovementsOfLot(lotId);
        List<LotTraceEventResponse> events = buildEvents(lot, movements);

        audit.record(AuditEntry.of(InventoryAuditActions.STOCK_LOT_TRACED)
                .entity("stock_lots", lotId)
                .after(Map.of("lotId", lotId, "productId", lot.productId(), "branchId", lot.branchId())));

        return new LotTraceResponse(toSummary(lot), events, lot.quantity());
    }

    private List<LotTraceEventResponse> buildEvents(LotRow lot, List<LotMovement> movements) {
        if (movements.isEmpty()) {
            return List.of();
        }
        Set<Long> receiptIds = new LinkedHashSet<>();
        Set<Long> adjustmentIds = new LinkedHashSet<>();
        Set<Long> transferIds = new LinkedHashSet<>();
        Set<Long> orderIds = new LinkedHashSet<>();
        boolean hasVaccination = false;

        for (LotMovement m : movements) {
            switch (m.sourceType()) {
                case StockSources.STOCK_RECEIPTS -> receiptIds.add(m.sourceId());
                case StockSources.STOCK_ADJUSTMENTS -> adjustmentIds.add(m.sourceId());
                case "stock_transfers" -> transferIds.add(m.sourceId());
                case StockSources.ORDERS -> orderIds.add(m.sourceId());
                case StockSources.VACCINATIONS -> hasVaccination = true;
                default -> {
                }
            }
        }

        Map<Long, String> receiptCodes = repo.findReceiptCodes(receiptIds);
        Map<Long, String> adjustmentCodes = repo.findAdjustmentCodes(adjustmentIds);
        Map<Long, String> transferCodes = repo.findTransferCodes(transferIds);
        Map<Long, OrderTraceRef> orderRefs = repo.findOrderRefs(orderIds);
        Map<Long, LotVaccination> vaccinations = hasVaccination
                ? vaccinationQuery.findByStockLot(lot.lotId()).stream()
                        .collect(Collectors.toMap(LotVaccination::vaccinationId, Function.identity(), (a, b) -> a))
                : Map.of();
        Set<Long> visitIds = vaccinations.values().stream()
                .map(LotVaccination::visitId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, String> visitCodes = repo.findVisitCodes(visitIds);

        boolean withContact = lot.productType() != ProductType.GOODS;
        Map<Long, PetSummary> pets = Map.of();
        Map<Long, CustomerContact> customers = Map.of();
        if (withContact) {
            Set<Long> petIds = new LinkedHashSet<>();
            vaccinations.values().forEach(v -> {
                if (v.petId() != null) {
                    petIds.add(v.petId());
                }
            });
            orderRefs.values().forEach(o -> {
                if (o.petId() != null) {
                    petIds.add(o.petId());
                }
            });
            pets = chunked(petIds, petQuery::findPets).stream()
                    .collect(Collectors.toMap(PetSummary::petId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

            Set<Long> customerIds = new LinkedHashSet<>();
            pets.values().forEach(p -> {
                if (p.customerId() != null) {
                    customerIds.add(p.customerId());
                }
            });
            orderRefs.values().forEach(o -> {
                if (o.customerId() != null) {
                    customerIds.add(o.customerId());
                }
            });
            customers = chunked(customerIds, customerQuery::findContacts).stream()
                    .collect(Collectors.toMap(CustomerContact::customerId, Function.identity(), (a, b) -> a,
                            LinkedHashMap::new));
        }

        List<LotTraceEventResponse> events = new ArrayList<>(movements.size());
        for (LotMovement m : movements) {
            String docCode = switch (m.sourceType()) {
                case StockSources.STOCK_RECEIPTS -> receiptCodes.get(m.sourceId());
                case StockSources.STOCK_ADJUSTMENTS -> adjustmentCodes.get(m.sourceId());
                case "stock_transfers" -> transferCodes.get(m.sourceId());
                case StockSources.ORDERS -> {
                    OrderTraceRef o = orderRefs.get(m.sourceId());
                    yield o == null ? null : o.code();
                }
                case StockSources.VACCINATIONS -> {
                    LotVaccination v = vaccinations.get(m.sourceId());
                    yield v == null ? null : visitCodes.get(v.visitId());
                }
                default -> null;
            };

            String petName = null;
            String customerName = null;
            if (withContact) {
                Long petId = null;
                Long customerId = null;
                if (StockSources.VACCINATIONS.equals(m.sourceType())) {
                    LotVaccination v = vaccinations.get(m.sourceId());
                    if (v != null) {
                        petId = v.petId();
                    }
                } else if (StockSources.ORDERS.equals(m.sourceType())) {
                    OrderTraceRef o = orderRefs.get(m.sourceId());
                    if (o != null) {
                        petId = o.petId();
                        customerId = o.customerId();
                    }
                }
                PetSummary pet = petId == null ? null : pets.get(petId);
                if (pet != null) {
                    petName = pet.name();
                    if (customerId == null) {
                        customerId = pet.customerId();
                    }
                }
                CustomerContact contact = customerId == null ? null : customers.get(customerId);
                if (contact != null) {
                    customerName = contact.fullName();
                }
            }

            events.add(new LotTraceEventResponse(
                    m.createdAt(),
                    mapKind(m.movementType()),
                    m.quantityDelta(),
                    docCode,
                    lot.branchId(),
                    petName,
                    customerName));
        }
        return events;
    }

    private static LotTraceEventKind mapKind(String movementType) {
        return switch (movementType) {
            case "RECEIPT", "RECEIPT_CANCEL" -> LotTraceEventKind.RECEIPT;
            case "TRANSFER_IN" -> LotTraceEventKind.TRANSFER_IN;
            case "TRANSFER_OUT" -> LotTraceEventKind.TRANSFER_OUT;
            case "TRANSFER_CANCEL" -> LotTraceEventKind.TRANSFER_CANCEL;
            case "SALE" -> LotTraceEventKind.ORDER_ISSUE;
            case "VACCINATION", "VACCINATION_REVERT" -> LotTraceEventKind.VACCINATION;
            case "ADJUSTMENT" -> LotTraceEventKind.ADJUSTMENT;
            default -> throw new IllegalStateException("Loại biến động kho không hỗ trợ truy vết: " + movementType);
        };
    }

    private static <T> List<T> chunked(Collection<Long> ids, Function<Collection<Long>, List<T>> fetcher) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Long> all = new ArrayList<>(ids);
        if (all.size() <= BATCH_LIMIT) {
            return fetcher.apply(all);
        }
        List<T> result = new ArrayList<>();
        for (int i = 0; i < all.size(); i += BATCH_LIMIT) {
            result.addAll(fetcher.apply(all.subList(i, Math.min(i + BATCH_LIMIT, all.size()))));
        }
        return result;
    }

    private static LotSummaryResponse toSummary(LotRow row) {
        return new LotSummaryResponse(row.lotId(), row.productId(), row.productName(), row.lotNumber(),
                row.expiryDate(), row.branchId(), row.quantity());
    }

    private static long requireBranch(SecurityPrincipal principal) {
        Long branchId = principal.branchId();
        if (branchId == null) {
            throw new IllegalStateException("Inventory staff without a branch");
        }
        return branchId;
    }
}

