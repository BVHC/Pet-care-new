package com.petcare.module.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi.CustomerContact;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.customer.api.PetQueryApi.PetSummary;
import com.petcare.module.customer.api.Species;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.inventory.api.StockQueryApi.LotMovement;
import com.petcare.module.inventory.dto.LotSummaryResponse;
import com.petcare.module.inventory.dto.LotTraceEventKind;
import com.petcare.module.inventory.dto.LotTraceResponse;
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

class LotTraceServiceTest {

    private static final long BRANCH = 1L;
    private static final long LOT_ID = 204L;

    private final LotTraceQueryRepository repo = mock(LotTraceQueryRepository.class);
    private final StockQueryApi stockQuery = mock(StockQueryApi.class);
    private final VaccinationQueryApi vaccinationQuery = mock(VaccinationQueryApi.class);
    private final PetQueryApi petQuery = mock(PetQueryApi.class);
    private final CustomerQueryApi customerQuery = mock(CustomerQueryApi.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final AuditRecorder audit = mock(AuditRecorder.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);

    private final LotTraceService service = new LotTraceService(
            repo, stockQuery, vaccinationQuery, petQuery, customerQuery, scope, audit);

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.branchId()).thenReturn(BRANCH);
        when(principal.role()).thenReturn("BRANCH_MANAGER");
    }

    @Test
    @DisplayName("BR-KO-13: tìm lô với bộ lọc rỗng / toàn khoảng trắng = mọi lô của chi nhánh")
    void searchLotsAllowsEmptyFilters() {
        LotRow row = new LotRow(LOT_ID, 6L, "Vaccine Dại Rabisin", ProductType.VACCINE,
                "RAB-EXP-2612", LocalDate.of(2026, 12, 29), BRANCH, 9);
        when(repo.countLots(BRANCH, null, null, false)).thenReturn(1L);
        when(repo.findLotsPage(BRANCH, null, null, false, 0L, 20)).thenReturn(List.of(row));

        PageResponse<LotSummaryResponse> res = service.searchLots("  ", null, 0, 20);
        assertThat(res.content()).hasSize(1);
        verify(repo).findLotsPage(BRANCH, null, null, false, 0L, 20);
    }

    @Test
    @DisplayName("BR-KO-13: VET chỉ tìm được lô thuốc / vaccine, BRANCH_MANAGER tìm mọi lô; số lô được strip")
    void searchLotsRestrictsVetToMedicalAndAllowsManagerAll() {
        LotRow row = new LotRow(LOT_ID, 6L, "Vaccine Dại Rabisin", ProductType.VACCINE,
                "RAB-EXP-2612", LocalDate.of(2026, 12, 29), BRANCH, 9);
        when(repo.countLots(BRANCH, "RAB", null, true)).thenReturn(1L);
        when(repo.findLotsPage(BRANCH, "RAB", null, true, 0L, 20)).thenReturn(List.of(row));
        when(principal.role()).thenReturn("VET");

        PageResponse<LotSummaryResponse> vetRes = service.searchLots(" RAB ", null, 0, 20);
        assertThat(vetRes.content()).hasSize(1);
        assertThat(vetRes.content().get(0).lotNumber()).isEqualTo("RAB-EXP-2612");

        when(principal.role()).thenReturn("BRANCH_MANAGER");
        when(repo.countLots(BRANCH, null, 1L, false)).thenReturn(0L);
        when(repo.findLotsPage(BRANCH, null, 1L, false, 0L, 20)).thenReturn(List.of());
        service.searchLots(null, 1L, 0, 20);
        verify(repo).findLotsPage(BRANCH, null, 1L, false, 0L, 20);
    }

    @Test
    @DisplayName("BR-KO-13: lô không có → 404; lô chi nhánh khác → 403; VET xem lô hàng thường → 403")
    void traceLotThrows404WhenMissingAnd403OnWrongBranchOrVetGoods() {
        when(repo.findLotById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.traceLot(999L)).isInstanceOf(ResourceNotFoundException.class);

        LotRow otherBranchLot = new LotRow(10L, 6L, "Vaccine", ProductType.VACCINE, "L1", null, 3L, 5);
        when(repo.findLotById(10L)).thenReturn(Optional.of(otherBranchLot));
        doThrow(new AccessDeniedScopeException("branch:3", "branch:1")).when(scope).check(3L);
        assertThatThrownBy(() -> service.traceLot(10L)).isInstanceOf(AccessDeniedScopeException.class);

        LotRow goodsLot = new LotRow(11L, 1L, "Hạt", ProductType.GOODS, "G1", null, BRANCH, 5);
        when(repo.findLotById(11L)).thenReturn(Optional.of(goodsLot));
        when(principal.role()).thenReturn("VET");
        assertThatThrownBy(() -> service.traceLot(11L)).isInstanceOf(AccessDeniedScopeException.class);
    }

    @Test
    @DisplayName("BR-KO-13: đường đi lô vaccine nhập → tiêm → bán, có tên thú / khách, mọi lượt xem ghi audit")
    void traceLotMapsVaccineEventsWithPetAndCustomerAndRecordsAudit() {
        LotRow vaccineLot = new LotRow(LOT_ID, 6L, "Vaccine Dại Rabisin", ProductType.VACCINE,
                "RAB-EXP-2612", LocalDate.of(2026, 12, 29), BRANCH, 8);
        when(repo.findLotById(LOT_ID)).thenReturn(Optional.of(vaccineLot));

        Instant t1 = Instant.parse("2026-12-09T09:00:00Z");
        Instant t2 = Instant.parse("2026-12-09T10:00:00Z");
        Instant t3 = Instant.parse("2026-12-09T11:00:00Z");
        when(stockQuery.findMovementsOfLot(LOT_ID)).thenReturn(List.of(
                new LotMovement(1L, "RECEIPT", 10, 10, "stock_receipts", 21L, 3L, t1),
                new LotMovement(2L, "VACCINATION", -1, 9, "vaccinations", 6L, 6L, t2),
                new LotMovement(3L, "SALE", -1, 8, "orders", 55L, 4L, t3)));
        when(repo.findReceiptCodes(Set.of(21L))).thenReturn(Map.of(21L, "PN-2612-00008"));
        when(repo.findAdjustmentCodes(Set.of())).thenReturn(Map.of());
        when(repo.findTransferCodes(Set.of())).thenReturn(Map.of());
        when(repo.findOrderRefs(Set.of(55L))).thenReturn(Map.of(55L, new OrderTraceRef("DH-2612-00055", 12L, null)));
        when(vaccinationQuery.findByStockLot(LOT_ID))
                .thenReturn(List.of(new LotVaccination(6L, 3L, 19L, LocalDate.of(2026, 12, 9))));
        when(repo.findVisitCodes(Set.of(19L))).thenReturn(Map.of(19L, "TN-2612-00010"));
        when(petQuery.findPets(any())).thenReturn(
                List.of(new PetSummary(3L, 2L, "Lu", Species.DOG, null, null, null)));
        when(customerQuery.findContacts(any())).thenReturn(List.of(
                new CustomerContact(2L, "Trần Văn An", "0901111111", null, null, false),
                new CustomerContact(12L, "Lê Thị Bình", "0902222222", null, null, false)));

        LotTraceResponse res = service.traceLot(LOT_ID);

        assertThat(res.remaining()).isEqualTo(8);
        assertThat(res.events()).hasSize(3);
        assertThat(res.events().get(0).kind()).isEqualTo(LotTraceEventKind.RECEIPT);
        assertThat(res.events().get(0).documentCode()).isEqualTo("PN-2612-00008");
        assertThat(res.events().get(0).petName()).isNull();
        assertThat(res.events().get(1).kind()).isEqualTo(LotTraceEventKind.VACCINATION);
        assertThat(res.events().get(1).documentCode()).isEqualTo("TN-2612-00010");
        assertThat(res.events().get(1).petName()).isEqualTo("Lu");
        assertThat(res.events().get(1).customerName()).isEqualTo("Trần Văn An");
        assertThat(res.events().get(2).kind()).isEqualTo(LotTraceEventKind.ORDER_ISSUE);
        assertThat(res.events().get(2).documentCode()).isEqualTo("DH-2612-00055");
        assertThat(res.events().get(2).customerName()).isEqualTo("Lê Thị Bình");

        ArgumentCaptor<AuditEntry> captor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(audit).record(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo(InventoryAuditActions.STOCK_LOT_TRACED);
        assertThat(captor.getValue().entityType()).isEqualTo("stock_lots");
        assertThat(captor.getValue().entityId()).isEqualTo(LOT_ID);
    }

    @Test
    @DisplayName("BR-KO-13 (A3): lô hàng thường không hiện tên thú / khách, vẫn ghi audit")
    void traceLotHidesPetAndCustomerForGoods() {
        LotRow goodsLot = new LotRow(11L, 1L, "Hạt Royal Canin", ProductType.GOODS, "G1", null, BRANCH, 4);
        when(repo.findLotById(11L)).thenReturn(Optional.of(goodsLot));
        when(stockQuery.findMovementsOfLot(11L)).thenReturn(List.of(
                new LotMovement(9L, "SALE", -1, 4, "orders", 70L, 4L, Instant.parse("2026-12-09T11:00:00Z"))));
        when(repo.findReceiptCodes(Set.of())).thenReturn(Map.of());
        when(repo.findAdjustmentCodes(Set.of())).thenReturn(Map.of());
        when(repo.findTransferCodes(Set.of())).thenReturn(Map.of());
        when(repo.findOrderRefs(Set.of(70L))).thenReturn(Map.of(70L, new OrderTraceRef("DH-2612-00070", 12L, 3L)));
        when(repo.findVisitCodes(Set.of())).thenReturn(Map.of());

        LotTraceResponse res = service.traceLot(11L);
        assertThat(res.events()).hasSize(1);
        assertThat(res.events().get(0).petName()).isNull();
        assertThat(res.events().get(0).customerName()).isNull();
        verify(audit).record(any());
    }

    @Test
    @DisplayName("BR-KO-13: lô chưa có biến động nào → đường đi rỗng, không tra chứng từ, vẫn ghi audit")
    void traceLotWithoutMovementsHasNoEvents() {
        when(repo.findLotById(12L)).thenReturn(Optional.of(new LotRow(12L, 6L, "Vaccine", ProductType.VACCINE, "L9",
                LocalDate.of(2027, 1, 1), BRANCH, 0)));
        when(stockQuery.findMovementsOfLot(12L)).thenReturn(List.of());

        LotTraceResponse res = service.traceLot(12L);

        assertThat(res.events()).isEmpty();
        assertThat(res.remaining()).isZero();
        verify(repo, org.mockito.Mockito.never()).findReceiptCodes(any());
        verify(audit).record(any());
    }

    @Test
    @DisplayName("BR-KO-13: hủy nhập, điều chỉnh, chuyển kho và hoàn mũi tiêm ánh xạ đúng loại sự kiện và mã chứng từ")
    void traceLotMapsReceiptCancelAdjustmentTransferAndVaccinationRevert() {
        when(repo.findLotById(13L)).thenReturn(Optional.of(new LotRow(13L, 6L, "Vaccine", ProductType.VACCINE, "L9",
                LocalDate.of(2027, 1, 1), BRANCH, 3)));
        Instant t = Instant.parse("2026-12-10T02:00:00Z");
        when(stockQuery.findMovementsOfLot(13L)).thenReturn(List.of(
                new LotMovement(1L, "RECEIPT_CANCEL", -2, 0, "stock_receipts", 21L, 3L, t),
                new LotMovement(2L, "ADJUSTMENT", 5, 5, "stock_adjustments", 31L, 3L, t),
                new LotMovement(3L, "TRANSFER_OUT", -2, 3, "stock_transfers", 41L, 3L, t),
                new LotMovement(4L, "TRANSFER_IN", 2, 5, "stock_transfers", 42L, 3L, t),
                new LotMovement(5L, "TRANSFER_CANCEL", 2, 7, "stock_transfers", 43L, 3L, t),
                new LotMovement(6L, "VACCINATION_REVERT", 1, 8, "vaccinations", 6L, 6L, t)));
        when(repo.findReceiptCodes(Set.of(21L))).thenReturn(Map.of(21L, "PN-2612-00001"));
        when(repo.findAdjustmentCodes(Set.of(31L))).thenReturn(Map.of(31L, "DC-2612-00001"));
        when(repo.findTransferCodes(Set.of(41L, 42L, 43L))).thenReturn(Map.of(41L, "CK-1", 42L, "CK-2", 43L, "CK-3"));
        when(repo.findOrderRefs(Set.of())).thenReturn(Map.of());
        when(vaccinationQuery.findByStockLot(13L)).thenReturn(List.of());
        when(repo.findVisitCodes(Set.of())).thenReturn(Map.of());

        LotTraceResponse res = service.traceLot(13L);

        assertThat(res.events()).extracting(e -> e.kind()).containsExactly(LotTraceEventKind.RECEIPT,
                LotTraceEventKind.ADJUSTMENT, LotTraceEventKind.TRANSFER_OUT, LotTraceEventKind.TRANSFER_IN,
                LotTraceEventKind.TRANSFER_CANCEL, LotTraceEventKind.VACCINATION);
        assertThat(res.events()).extracting(e -> e.documentCode()).containsExactly("PN-2612-00001", "DC-2612-00001",
                "CK-1", "CK-2", "CK-3", null);
        assertThat(res.events()).extracting(e -> e.quantity()).containsExactly(-2, 5, -2, 2, 2, 1);
    }

    @Test
    @DisplayName("BR-KO-13: loại biến động không truy vết được → lỗi lập trình, không ghi audit")
    void traceLotRejectsAnUnknownMovementTypeWithoutAuditing() {
        when(repo.findLotById(14L)).thenReturn(Optional.of(new LotRow(14L, 1L, "Hạt", ProductType.GOODS, null, null,
                BRANCH, 1)));
        when(stockQuery.findMovementsOfLot(14L)).thenReturn(List.of(
                new LotMovement(1L, "MYSTERY", 1, 1, "somewhere", 1L, 3L, Instant.parse("2026-12-10T02:00:00Z"))));
        when(repo.findReceiptCodes(Set.of())).thenReturn(Map.of());
        when(repo.findAdjustmentCodes(Set.of())).thenReturn(Map.of());
        when(repo.findTransferCodes(Set.of())).thenReturn(Map.of());
        when(repo.findOrderRefs(Set.of())).thenReturn(Map.of());
        when(repo.findVisitCodes(Set.of())).thenReturn(Map.of());

        assertThatThrownBy(() -> service.traceLot(14L)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MYSTERY");
        verify(audit, org.mockito.Mockito.never()).record(any());
    }

    @Test
    @DisplayName("BR-KO-13: hơn 100 thú trên một lô thuốc → tra thú theo lô 100 id một lần (không vượt giới hạn IN)")
    void traceLotFetchesPetsInChunksOfAHundred() {
        when(repo.findLotById(15L)).thenReturn(Optional.of(new LotRow(15L, 6L, "Vaccine", ProductType.VACCINE, "L9",
                LocalDate.of(2027, 1, 1), BRANCH, 0)));
        Instant t = Instant.parse("2026-12-10T02:00:00Z");
        List<LotMovement> movements = new java.util.ArrayList<>();
        List<LotVaccination> shots = new java.util.ArrayList<>();
        for (long i = 1; i <= 150; i++) {
            movements.add(new LotMovement(i, "VACCINATION", -1, 0, "vaccinations", i, 6L, t));
            shots.add(new LotVaccination(i, 1000L + i, 19L, LocalDate.of(2026, 12, 10)));
        }
        when(stockQuery.findMovementsOfLot(15L)).thenReturn(movements);
        when(vaccinationQuery.findByStockLot(15L)).thenReturn(shots);
        when(repo.findReceiptCodes(Set.of())).thenReturn(Map.of());
        when(repo.findAdjustmentCodes(Set.of())).thenReturn(Map.of());
        when(repo.findTransferCodes(Set.of())).thenReturn(Map.of());
        when(repo.findOrderRefs(Set.of())).thenReturn(Map.of());
        when(repo.findVisitCodes(Set.of(19L))).thenReturn(Map.of(19L, "TN-2612-00010"));
        when(petQuery.findPets(any())).thenReturn(List.of());

        service.traceLot(15L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<Long>> batches = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(petQuery, org.mockito.Mockito.times(2)).findPets(batches.capture());
        assertThat(batches.getAllValues()).extracting(java.util.Collection::size).containsExactly(100, 50);
        verify(customerQuery, org.mockito.Mockito.never()).findContacts(any());
    }
}
