package com.petcare.module.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.catalog.api.CatalogQueryApi;
import com.petcare.module.catalog.api.CatalogQueryApi.ProductInfo;
import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.inventory.dto.AdjustmentLineRequest;
import com.petcare.module.inventory.dto.StockAdjustmentRequest;
import com.petcare.module.inventory.entity.LockedLot;
import com.petcare.module.inventory.entity.MovementType;
import com.petcare.module.inventory.entity.StockAdjustment;
import com.petcare.module.inventory.entity.StockAdjustmentReason;
import com.petcare.module.inventory.mapper.StockAdjustmentMapper;
import com.petcare.module.inventory.repository.StockAdjustmentLookupRepository;
import com.petcare.module.inventory.repository.StockAdjustmentLookupRepository.LotInfo;
import com.petcare.module.inventory.repository.StockAdjustmentRepository;
import com.petcare.module.inventory.repository.StockLotDao;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.exception.AccessDeniedScopeException;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;
import com.petcare.platform.sequence.DocumentCodeGenerator;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

/**
 * UC76 điều chỉnh tồn (BR-KO-01, BR-KO-06; BR-QT-15): kiểm hình thức → khóa lô một câu, chỉ lô của chi nhánh → kiểm
 * số dư → mã phiếu → lưu → sổ kho → audit. Lỗi thì không lưu phiếu, không ghi sổ, không audit.
 */
class StockAdjustmentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
    private static final long BRANCH = 1L;
    private static final long ACTOR = 7L;
    private static final long ADJUSTMENT = 60L;

    private static final ValidatorFactory VALIDATION = Validation.buildDefaultValidatorFactory();

    private final StockAdjustmentRepository adjustments = mock(StockAdjustmentRepository.class);
    private final StockAdjustmentLookupRepository lookup = mock(StockAdjustmentLookupRepository.class);
    private final StockLotDao lots = mock(StockLotDao.class);
    private final StockLedger ledger = mock(StockLedger.class);
    private final CatalogQueryApi catalog = mock(CatalogQueryApi.class);
    private final DocumentCodeGenerator codes = mock(DocumentCodeGenerator.class);
    private final StockAdjustmentMapper mapper = mock(StockAdjustmentMapper.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final AuditRecorder audit = mock(AuditRecorder.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);

    private final StockAdjustmentService service = new StockAdjustmentService(adjustments, lookup, lots, ledger, catalog,
            codes, mapper, scope, audit, VALIDATION.getValidator(), Clock.fixed(NOW, TimeConfig.BUSINESS_ZONE));

    @AfterAll
    static void closeValidation() {
        VALIDATION.close();
    }

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.branchId()).thenReturn(BRANCH);
        when(principal.accountId()).thenReturn(ACTOR);
        when(codes.next(anyString(), anyString(), any())).thenReturn("DC-2612-00001");
        when(adjustments.saveAndFlush(any())).thenAnswer(inv -> {
            StockAdjustment saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", ADJUSTMENT);
            return saved;
        });
        when(ledger.apply(any(), org.mockito.ArgumentMatchers.anyInt(), any(), anyString(), anyLong(), anyLong()))
                .thenAnswer(inv -> ((LockedLot) inv.getArgument(0))
                        .withQuantity(((LockedLot) inv.getArgument(0)).quantity() + (int) inv.getArgument(1)));
        when(lookup.lotInfo(any())).thenReturn(Map.of(901L, new LotInfo(10L, "L1"), 902L, new LotInfo(20L, null)));
        when(catalog.findProducts(any())).thenReturn(List.of(
                new ProductInfo(10L, "Vaccine 5 bệnh", ProductType.VACCINE, false, true, 1L, 150000L, true),
                new ProductInfo(20L, "Pate mèo", ProductType.GOODS, false, false, null, 30000L, true)));
    }

    @ParameterizedTest(name = "ghi chú [{0}]")
    @NullSource
    @ValueSource(strings = {"", "   ", "\t\n"})
    @DisplayName("BR-KO-06: lý do \"Khác\" thiếu ghi chú (null, rỗng, toàn khoảng trắng) → 400 trước khi khóa lô")
    void otherReasonNeedsANote(String note) {
        StockAdjustmentRequest request = new StockAdjustmentRequest(StockAdjustmentReason.OTHER, note,
                List.of(new AdjustmentLineRequest(901L, -1)));

        assertThatThrownBy(() -> service.createAdjustment(request))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-KO-06"));
        verifyNoInteractions(lots, ledger, codes, audit);
    }

    @ParameterizedTest
    @EnumSource(value = StockAdjustmentReason.class, names = "OTHER", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("BR-KO-06: lý do trong danh sách (hỏng, hết hạn, lệch kiểm đếm) không cần ghi chú")
    void listedReasonsNeedNoNote(StockAdjustmentReason reason) {
        when(lots.lockLotsInBranch(any(), eq(BRANCH))).thenReturn(List.of(lot(901L, 5)));

        service.createAdjustment(new StockAdjustmentRequest(reason, null, List.of(new AdjustmentLineRequest(901L, -1))));

        verify(ledger).apply(lot(901L, 5), -1, MovementType.ADJUSTMENT, "stock_adjustments", ADJUSTMENT, ACTOR);
    }

    @Test
    @DisplayName("Lô không thuộc chi nhánh người gọi (hoặc không có) → 404, không lộ, không ghi")
    void lotOutsideTheBranchIsNotFound() {
        when(lots.lockLotsInBranch(any(), eq(BRANCH))).thenReturn(List.of(lot(901L, 5)));

        assertThatThrownBy(() -> service.createAdjustment(new StockAdjustmentRequest(StockAdjustmentReason.DAMAGED,
                null, List.of(new AdjustmentLineRequest(901L, -1), new AdjustmentLineRequest(999L, -1)))))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(ledger, codes, audit);
        verify(lots).lockLotsInBranch(Set.of(901L, 999L), BRANCH);
    }

    @Test
    @DisplayName("BR-KO-06: giảm đúng bằng tồn của lô (về 0, biên) là hợp lệ")
    void decreaseToZeroIsAllowed() {
        when(lots.lockLotsInBranch(any(), eq(BRANCH))).thenReturn(List.of(lot(901L, 5)));

        service.createAdjustment(new StockAdjustmentRequest(StockAdjustmentReason.EXPIRED, null,
                List.of(new AdjustmentLineRequest(901L, -5))));

        verify(ledger).apply(lot(901L, 5), -5, MovementType.ADJUSTMENT, "stock_adjustments", ADJUSTMENT, ACTOR);
    }

    @Test
    @DisplayName("BR-KO-06: giảm quá tồn ở bất kỳ lô nào → 400 nêu đủ các lô, không lấy mã, không lưu, không ghi sổ")
    void decreaseBeyondBalanceListsEveryLotAndWritesNothing() {
        when(lots.lockLotsInBranch(any(), eq(BRANCH))).thenReturn(List.of(lot(901L, 5), lot(902L, 0)));

        assertThatThrownBy(() -> service.createAdjustment(new StockAdjustmentRequest(StockAdjustmentReason.COUNT_MISMATCH,
                null, List.of(new AdjustmentLineRequest(901L, -6), new AdjustmentLineRequest(902L, -1)))))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                    assertThat(e.getRuleId()).isEqualTo("BR-KO-06");
                    assertThat(e.getMessage()).contains("còn 5, giảm 6", "còn 0, giảm 1");
                });
        verifyNoInteractions(ledger, codes, audit);
        verify(adjustments, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-KO-06: tăng tồn cho lô đã hết hạn / đang 0 được phép (không kiểm số dư khi tăng)")
    void increaseNeedsNoBalanceCheck() {
        when(lots.lockLotsInBranch(any(), eq(BRANCH))).thenReturn(List.of(lot(901L, 0)));

        service.createAdjustment(new StockAdjustmentRequest(StockAdjustmentReason.COUNT_MISMATCH, null,
                List.of(new AdjustmentLineRequest(901L, 4))));

        verify(ledger).apply(lot(901L, 0), 4, MovementType.ADJUSTMENT, "stock_adjustments", ADJUSTMENT, ACTOR);
    }

    @Test
    @DisplayName("BR-KO-06 + BR-QT-15: khóa → mã → lưu → sổ kho từng lô → audit có lý do, ghi chú và số dư sau")
    void happyPathKeepsTheOrderAndAuditsBalancesAfter() {
        when(lots.lockLotsInBranch(any(), eq(BRANCH))).thenReturn(List.of(lot(901L, 5), lot(902L, 2)));

        service.createAdjustment(new StockAdjustmentRequest(StockAdjustmentReason.OTHER, "  Rơi vỡ  ",
                List.of(new AdjustmentLineRequest(902L, 3), new AdjustmentLineRequest(901L, -2))));

        InOrder order = inOrder(lots, codes, adjustments, ledger, audit);
        order.verify(lots).lockLotsInBranch(Set.of(901L, 902L), BRANCH);
        order.verify(codes).next("stock_adjustments", "DC", TODAY);
        ArgumentCaptor<StockAdjustment> saved = ArgumentCaptor.forClass(StockAdjustment.class);
        order.verify(adjustments).saveAndFlush(saved.capture());
        order.verify(ledger).apply(lot(901L, 5), -2, MovementType.ADJUSTMENT, "stock_adjustments", ADJUSTMENT, ACTOR);
        order.verify(ledger).apply(lot(902L, 2), 3, MovementType.ADJUSTMENT, "stock_adjustments", ADJUSTMENT, ACTOR);
        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        order.verify(audit).record(entry.capture());

        assertThat(saved.getValue().getBranchId()).isEqualTo(BRANCH);
        assertThat(saved.getValue().getNote()).isEqualTo("Rơi vỡ");
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(ACTOR);
        assertThat(entry.getValue().action()).isEqualTo("STOCK_ADJUSTED");
        assertThat(entry.getValue().entityId()).isEqualTo(ADJUSTMENT);
        assertThat(entry.getValue().reason()).isEqualTo("Rơi vỡ");
        assertThat(entry.getValue().after()).isEqualTo(Map.of("reason", "OTHER", "lines", List.of(
                Map.of("stockLotId", 902L, "quantityDelta", 3, "balanceAfter", 5),
                Map.of("stockLotId", 901L, "quantityDelta", -2, "balanceAfter", 3))));
    }

    @Test
    @DisplayName("BR-KO-06: hai dòng cùng lô bị DTO chặn (mỗi lô một dòng)")
    void duplicateLotIsRejectedByTheRequestValidation() {
        StockAdjustmentRequest request = new StockAdjustmentRequest(StockAdjustmentReason.DAMAGED, null,
                List.of(new AdjustmentLineRequest(901L, -1), new AdjustmentLineRequest(901L, -2)));

        assertThat(VALIDATION.getValidator().validate(request)).extracting(v -> v.getMessage())
                .contains("Mỗi lô chỉ được xuất hiện một lần trong phiếu");
        assertThat(VALIDATION.getValidator().validate(new AdjustmentLineRequest(901L, 0)))
                .extracting(v -> v.getMessage()).contains("Số lượng điều chỉnh phải khác 0");
    }

    @Test
    @DisplayName("Danh sách: from > to → 400 validation, không truy vấn; size kẹp 1–100, page âm = 0")
    @SuppressWarnings("unchecked")
    void listValidatesTheRangeAndClampsPaging() {
        assertThatThrownBy(() -> service.listAdjustments(TODAY, TODAY.minusDays(1), 0, 20))
                .isInstanceOf(ConstraintViolationException.class);
        verifyNoInteractions(adjustments);

        when(adjustments.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<StockAdjustment>(List.of(), inv.getArgument(1), 0));
        service.listAdjustments(null, null, -1, 1000);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(adjustments).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    @DisplayName("Xem phiếu của chi nhánh khác → 403; không có → 404")
    void getChecksTheBranch() {
        StockAdjustment other = StockAdjustment.create("DC-2612-00009", 2L, StockAdjustmentReason.DAMAGED, null, 9L,
                List.of());
        when(adjustments.findById(ADJUSTMENT)).thenReturn(Optional.of(other));
        doThrow(new AccessDeniedScopeException("branch:2", "branch:1")).when(scope).check(2L);

        assertThatThrownBy(() -> service.getAdjustment(ADJUSTMENT)).isInstanceOf(AccessDeniedScopeException.class);

        when(adjustments.findById(61L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getAdjustment(61L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(lookup);
    }

    private static LockedLot lot(long id, int quantity) {
        return new LockedLot(id, 400L, BRANCH, id == 901L ? 10L : 20L, id == 901L ? "L1" : null,
                id == 901L ? LocalDate.of(2026, 12, 1) : null, quantity, id != 901L);
    }
}
