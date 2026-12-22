package com.petcare.module.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.catalog.api.CatalogQueryApi;
import com.petcare.module.catalog.api.CatalogQueryApi.ProductInfo;
import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.inventory.dto.CancelReceiptRequest;
import com.petcare.module.inventory.dto.ReceiptLineRequest;
import com.petcare.module.inventory.dto.StockReceiptRequest;
import com.petcare.module.inventory.entity.LockedLot;
import com.petcare.module.inventory.entity.MovementType;
import com.petcare.module.inventory.entity.StockReceipt;
import com.petcare.module.inventory.entity.StockReceiptLine;
import com.petcare.module.inventory.entity.StockReceiptStatus;
import com.petcare.module.inventory.entity.Supplier;
import com.petcare.module.inventory.fsm.StockReceiptTransitionHandler;
import com.petcare.module.inventory.mapper.StockReceiptMapper;
import com.petcare.module.inventory.repository.StockLotDao;
import com.petcare.module.inventory.repository.StockReceiptQueryRepository;
import com.petcare.module.inventory.repository.StockReceiptRepository;
import com.petcare.module.inventory.repository.SupplierRepository;
import com.petcare.platform.audit.AuditEntry;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.exception.AccessDeniedScopeException;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.InvalidStateTransitionException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;
import com.petcare.platform.sequence.DocumentCodeGenerator;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

/**
 * UC74 phiếu nhập kho (BR-KO-02, BR-KO-03, BR-KO-04; FSM #9): khóa phiếu → kiểm → ghi; lỗi thì không chạm tồn,
 * không audit. Thời gian cố định 21/12/2026 10:00 giờ Việt Nam.
 */
class StockReceiptServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
    private static final long BRANCH = 1L;
    private static final long ACTOR = 7L;
    private static final long SUPPLIER = 3L;
    private static final long RECEIPT = 50L;
    private static final long VACCINE = 10L;
    private static final long GOODS = 20L;

    private static final ValidatorFactory VALIDATION = Validation.buildDefaultValidatorFactory();

    private final StockReceiptRepository receipts = mock(StockReceiptRepository.class);
    private final SupplierRepository suppliers = mock(SupplierRepository.class);
    private final StockReceiptQueryRepository queries = mock(StockReceiptQueryRepository.class);
    private final StockLotDao lots = mock(StockLotDao.class);
    private final StockLedger ledger = mock(StockLedger.class);
    private final CatalogQueryApi catalog = mock(CatalogQueryApi.class);
    private final DocumentCodeGenerator codes = mock(DocumentCodeGenerator.class);
    private final StockReceiptMapper mapper = mock(StockReceiptMapper.class);
    private final BranchScope scope = mock(BranchScope.class);
    private final AuditRecorder audit = mock(AuditRecorder.class);
    private final SecurityPrincipal principal = mock(SecurityPrincipal.class);

    private final StockReceiptService service = new StockReceiptService(receipts, suppliers, queries, lots, ledger,
            catalog, codes, new StockReceiptTransitionHandler(), mapper, scope, audit, VALIDATION.getValidator(),
            Clock.fixed(NOW, TimeConfig.BUSINESS_ZONE));

    @AfterAll
    static void closeValidation() {
        VALIDATION.close();
    }

    @BeforeEach
    void setUp() {
        when(scope.current()).thenReturn(principal);
        when(principal.branchId()).thenReturn(BRANCH);
        when(principal.accountId()).thenReturn(ACTOR);
        when(suppliers.findByIdForShare(SUPPLIER)).thenReturn(Optional.of(supplier(true)));
        when(suppliers.findById(SUPPLIER)).thenReturn(Optional.of(supplier(true)));
        when(catalog.findProducts(any())).thenReturn(List.of(product(VACCINE, true), product(GOODS, false)));
        when(catalog.findProductForShare(VACCINE)).thenReturn(Optional.of(product(VACCINE, true)));
        when(catalog.findProductForShare(GOODS)).thenReturn(Optional.of(product(GOODS, false)));
        when(codes.next(anyString(), anyString(), any())).thenReturn("PN-261221-0001");
        when(receipts.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // ------------------------------------------------------------------ tạo, sửa nháp

    @Test
    @DisplayName("BR-KO-02: nhà cung cấp ngừng hợp tác không chọn được ở phiếu mới, không lấy mã, không lưu")
    void createRejectsInactiveSupplierBeforeAnyWrite() {
        when(suppliers.findByIdForShare(SUPPLIER)).thenReturn(Optional.of(supplier(false)));

        assertThatThrownBy(() -> service.createReceipt(request(TODAY, goodsLine(5))))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-KO-02"));
        verifyNoInteractions(codes);
        verify(receipts, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-KO-03: nhà cung cấp hoặc sản phẩm không tồn tại → 404, không lưu")
    void createRejectsUnknownSupplierOrProduct() {
        when(suppliers.findByIdForShare(SUPPLIER)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.createReceipt(request(TODAY, goodsLine(5))))
                .isInstanceOf(ResourceNotFoundException.class);

        when(suppliers.findByIdForShare(SUPPLIER)).thenReturn(Optional.of(supplier(true)));
        when(catalog.findProducts(any())).thenReturn(List.of(product(VACCINE, true)));
        assertThatThrownBy(() -> service.createReceipt(request(TODAY, goodsLine(5))))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(receipts, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BR-KO-03: phiếu mới là nháp của chi nhánh người gọi, số lô / hạn chưa bắt buộc, mã lấy sau cùng")
    void createStoresADraftAndTakesTheCodeLast() {
        service.createReceipt(request(TODAY, new ReceiptLineRequest(VACCINE, 5, 1000L, null, null)));

        ArgumentCaptor<StockReceipt> saved = ArgumentCaptor.forClass(StockReceipt.class);
        InOrder order = inOrder(suppliers, catalog, codes, receipts);
        order.verify(suppliers).findByIdForShare(SUPPLIER);
        order.verify(catalog).findProducts(List.of(VACCINE));
        order.verify(codes).next("stock_receipts", "PN", TODAY);
        order.verify(receipts).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(StockReceiptStatus.DRAFT);
        assertThat(saved.getValue().getBranchId()).isEqualTo(BRANCH);
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(ACTOR);
        verifyNoInteractions(ledger, lots, audit);
    }

    @Test
    @DisplayName("BR-KO-03: phiếu đã xác nhận không sửa được (409), không đọc nhà cung cấp")
    void updateConfirmedReceiptIsRejected() {
        StockReceipt receipt = confirmed(line(1L, GOODS, 5, null, null, 900L));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));

        assertThatThrownBy(() -> service.updateReceipt(RECEIPT, request(TODAY, goodsLine(9))))
                .isInstanceOf(InvalidStateTransitionException.class);
        verify(suppliers, never()).findByIdForShare(anyLong());
        assertThat(receipt.getLines()).extracting(StockReceiptLine::getQuantity).containsExactly(5);
    }

    @Test
    @DisplayName("BR-KO-03: sửa nháp thay toàn bộ dòng và ghi chú rỗng thành null")
    void updateDraftReplacesEveryLine() {
        StockReceipt receipt = draft(TODAY, line(1L, GOODS, 5, null, null, null));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));

        service.updateReceipt(RECEIPT, new StockReceiptRequest(SUPPLIER, TODAY.minusDays(1), "   ",
                List.of(goodsLine(2), new ReceiptLineRequest(VACCINE, 3, 500L, "L1", TODAY.plusYears(1)))));

        assertThat(receipt.getLines()).extracting(StockReceiptLine::getQuantity).containsExactly(2, 3);
        assertThat(receipt.getReceiptDate()).isEqualTo(TODAY.minusDays(1));
        assertThat(receipt.getNote()).isNull();
        verify(receipts).flush();
    }

    @Test
    @DisplayName("Phiếu của chi nhánh khác → 403 sau khóa, không sửa; phiếu không có → 404")
    void otherBranchOrMissingReceipt() {
        StockReceipt receipt = draft(TODAY, line(1L, GOODS, 5, null, null, null));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));
        doThrow(new AccessDeniedScopeException("branch:1", "branch:2")).when(scope).check(BRANCH);

        assertThatThrownBy(() -> service.updateReceipt(RECEIPT, request(TODAY, goodsLine(9))))
                .isInstanceOf(AccessDeniedScopeException.class);
        assertThat(receipt.getLines()).extracting(StockReceiptLine::getQuantity).containsExactly(5);

        when(receipts.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.confirmReceipt(99L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(ledger);
    }

    // ------------------------------------------------------------------ xác nhận

    @Test
    @DisplayName("BR-KO-03: ngày nhập ở tương lai → không xác nhận, không tạo lô, không cộng tồn")
    void confirmRejectsFutureReceiptDate() {
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(
                draft(TODAY.plusDays(1), line(1L, GOODS, 5, null, null, null))));

        assertThatThrownBy(() -> service.confirmReceipt(RECEIPT))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                    assertThat(e.getRuleId()).isEqualTo("BR-KO-03");
                    assertThat(e.getMessage()).contains("ngày nhập không được ở tương lai");
                });
        verifyNoInteractions(lots, ledger);
    }

    @Test
    @DisplayName("BR-KO-03: ngày nhập đúng hôm nay (biên) vẫn xác nhận được")
    void confirmAcceptsReceiptDateToday() {
        StockReceipt receipt = draft(TODAY, line(1L, GOODS, 5, null, null, null));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));
        stubLots(Map.of(1L, 900L), lockedLot(900L, GOODS, null, 0));

        service.confirmReceipt(RECEIPT);

        assertThat(receipt.getStatus()).isEqualTo(StockReceiptStatus.CONFIRMED);
    }

    @Test
    @DisplayName("BR-KO-03: mọi lỗi dòng gom vào một message (thiếu số lô, thiếu hạn, hạn không sau ngày nhập, hàng thường có lô)")
    void confirmCollectsEveryLineErrorInOneMessage() {
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(draft(TODAY,
                line(1L, VACCINE, 5, null, null, null),
                line(2L, VACCINE, 5, "L2", TODAY, null),
                line(3L, GOODS, 5, "X", null, null))));

        assertThatThrownBy(() -> service.confirmReceipt(RECEIPT))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                    assertThat(e.getRuleId()).isEqualTo("BR-KO-03");
                    assertThat(e.getMessage()).contains("dòng 1 (P10) thiếu số lô", "dòng 1 (P10) thiếu hạn dùng",
                            "dòng 2 (P10) có hạn dùng không sau ngày nhập",
                            "dòng 3 (P20) không quản lý hạn dùng nên không có số lô / hạn dùng");
                });
        verifyNoInteractions(lots, ledger);
    }

    @Test
    @DisplayName("BR-KO-03: hạn dùng sau ngày nhập đúng 1 ngày (biên) là hợp lệ")
    void confirmAcceptsExpiryOneDayAfterReceiptDate() {
        StockReceipt receipt = draft(TODAY, line(1L, VACCINE, 5, "L1", TODAY.plusDays(1), null));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));
        when(lots.ensureItem(BRANCH, VACCINE)).thenReturn(400L);
        when(lots.ensureLot(400L, "L1", TODAY.plusDays(1))).thenReturn(901L);
        when(lots.lockLots(any())).thenReturn(List.of(lockedLot(901L, VACCINE, TODAY.plusDays(1), 0)));

        service.confirmReceipt(RECEIPT);

        verify(ledger).apply(lockedLot(901L, VACCINE, TODAY.plusDays(1), 0), 5, MovementType.RECEIPT,
                "stock_receipts", RECEIPT, ACTOR);
        verify(lots, never()).ensureDefaultLot(anyLong());
    }

    @Test
    @DisplayName("BR-KO-02: nhà cung cấp ngừng hợp tác sau khi lập nháp thì không xác nhận được")
    void confirmRejectsSupplierDeactivatedAfterDraft() {
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(
                draft(TODAY, line(1L, GOODS, 5, null, null, null))));
        when(suppliers.findByIdForShare(SUPPLIER)).thenReturn(Optional.of(supplier(false)));

        assertThatThrownBy(() -> service.confirmReceipt(RECEIPT))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class,
                        e -> assertThat(e.getRuleId()).isEqualTo("BR-KO-02"));
        verifyNoInteractions(lots, ledger);
    }

    @Test
    @DisplayName("BR-KO-03: hai dòng cùng sản phẩm + số lô + hạn vào một lô, cộng một lần; thứ tự phiếu → NCC → sản phẩm → lô → sổ")
    void confirmMergesLinesOfTheSameLotAndKeepsTheLockOrder() {
        LocalDate expiry = TODAY.plusYears(1);
        StockReceiptLine first = line(1L, VACCINE, 4, "L1", expiry, null);
        StockReceiptLine second = line(2L, VACCINE, 6, "L1", expiry, null);
        StockReceiptLine goods = line(3L, GOODS, 2, null, null, null);
        StockReceipt receipt = draft(TODAY, first, second, goods);
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));
        when(lots.ensureItem(BRANCH, VACCINE)).thenReturn(400L);
        when(lots.ensureItem(BRANCH, GOODS)).thenReturn(401L);
        when(lots.ensureLot(400L, "L1", expiry)).thenReturn(901L);
        when(lots.ensureDefaultLot(401L)).thenReturn(902L);
        when(lots.lockLots(any())).thenReturn(List.of(lockedLot(901L, VACCINE, expiry, 3), lockedLot(902L, GOODS, null, 0)));

        service.confirmReceipt(RECEIPT);

        InOrder order = inOrder(receipts, suppliers, catalog, lots, ledger);
        order.verify(receipts).findByIdForUpdate(RECEIPT);
        order.verify(suppliers).findByIdForShare(SUPPLIER);
        order.verify(catalog).findProductForShare(VACCINE);
        order.verify(catalog).findProductForShare(GOODS);
        order.verify(lots).lockLots(Set.of(901L, 902L));
        order.verify(ledger).apply(lockedLot(901L, VACCINE, expiry, 3), 10, MovementType.RECEIPT, "stock_receipts",
                RECEIPT, ACTOR);
        order.verify(ledger).apply(lockedLot(902L, GOODS, null, 0), 2, MovementType.RECEIPT, "stock_receipts", RECEIPT,
                ACTOR);
        verify(lots).ensureItem(BRANCH, VACCINE);
        assertThat(List.of(first, second, goods)).extracting(StockReceiptLine::getStockLotId)
                .containsExactly(901L, 901L, 902L);
        assertThat(receipt.getStatus()).isEqualTo(StockReceiptStatus.CONFIRMED);
        assertThat(receipt.getConfirmedAt()).isEqualTo(NOW);
        assertThat(receipt.getConfirmedBy()).isEqualTo(ACTOR);
    }

    @Test
    @DisplayName("FSM #9: xác nhận lần hai → 409 trước mọi kiểm tra khác")
    void confirmTwiceIsRejectedByTheStateMachine() {
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(
                confirmed(line(1L, GOODS, 5, null, null, 900L))));

        assertThatThrownBy(() -> service.confirmReceipt(RECEIPT)).isInstanceOf(InvalidStateTransitionException.class);
        verify(suppliers, never()).findByIdForShare(anyLong());
        verifyNoInteractions(lots, ledger);
    }

    // ------------------------------------------------------------------ hủy

    @Test
    @DisplayName("BR-KO-03: hủy phiếu nháp không ảnh hưởng tồn, không audit, ghi lý do")
    void cancelDraftTouchesNoStock() {
        StockReceipt receipt = draft(TODAY, line(1L, GOODS, 5, null, null, null));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));

        service.cancelReceipt(RECEIPT, new CancelReceiptRequest("  Nhập nhầm  "));

        assertThat(receipt.getStatus()).isEqualTo(StockReceiptStatus.CANCELLED);
        assertThat(receipt.getCancelReason()).isEqualTo("Nhập nhầm");
        assertThat(receipt.getCancelledAt()).isEqualTo(NOW);
        verifyNoInteractions(lots, ledger, audit);
    }

    @Test
    @DisplayName("BR-KO-04: tồn của lô đúng bằng số lượng phiếu (biên) thì hủy được: trừ lại đúng lô + audit")
    void cancelConfirmedWithExactlyEnoughStockRevertsAndAudits() {
        StockReceipt receipt = confirmed(line(1L, GOODS, 3, null, null, 900L), line(2L, GOODS, 2, null, null, 900L));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));
        when(lots.lockLots(any())).thenReturn(List.of(lockedLot(900L, GOODS, null, 5)));

        service.cancelReceipt(RECEIPT, new CancelReceiptRequest("Sai giá"));

        InOrder order = inOrder(lots, ledger, receipts, audit);
        order.verify(lots).lockLots(Set.of(900L));
        order.verify(ledger).apply(lockedLot(900L, GOODS, null, 5), -5, MovementType.RECEIPT_CANCEL, "stock_receipts",
                RECEIPT, ACTOR);
        order.verify(receipts).flush();
        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        order.verify(audit).record(entry.capture());
        assertThat(entry.getValue().action()).isEqualTo("STOCK_RECEIPT_CANCELLED");
        assertThat(entry.getValue().entityId()).isEqualTo(RECEIPT);
        assertThat(entry.getValue().before()).isEqualTo(Map.of("status", "CONFIRMED"));
        assertThat(entry.getValue().after()).isEqualTo(Map.of("status", "CANCELLED"));
        assertThat(entry.getValue().reason()).isEqualTo("Sai giá");
        assertThat(receipt.getStatus()).isEqualTo(StockReceiptStatus.CANCELLED);
    }

    @Test
    @DisplayName("BR-KO-04: thiếu 1 đơn vị ở bất kỳ lô nào → từ chối, nêu đủ các lô thiếu, gợi ý BR-KO-06, không trừ gì")
    void cancelConfirmedWithoutEnoughStockListsEveryLackingLot() {
        StockReceipt receipt = confirmed(line(1L, VACCINE, 5, "L1", TODAY.plusYears(1), 901L),
                line(2L, GOODS, 4, null, null, 902L));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));
        when(lots.lockLots(any())).thenReturn(List.of(lockedLot(901L, VACCINE, TODAY.plusYears(1), 4),
                lockedLot(902L, GOODS, null, 3)));

        assertThatThrownBy(() -> service.cancelReceipt(RECEIPT, null))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> {
                    assertThat(e.getRuleId()).isEqualTo("BR-KO-04");
                    assertThat(e.getMessage()).contains("còn 4, cần trừ 5", "còn 3, cần trừ 4", "BR-KO-06");
                });
        verifyNoInteractions(ledger, audit);
        assertThat(receipt.getStatus()).isEqualTo(StockReceiptStatus.CONFIRMED);
    }

    @Test
    @DisplayName("FSM #9: phiếu đã hủy không hủy lại được; hủy không lý do thì lý do null")
    void cancelTwiceIsRejectedAndReasonIsOptional() {
        StockReceipt receipt = draft(TODAY, line(1L, GOODS, 5, null, null, null));
        when(receipts.findByIdForUpdate(RECEIPT)).thenReturn(Optional.of(receipt));

        service.cancelReceipt(RECEIPT, null);
        assertThat(receipt.getCancelReason()).isNull();

        assertThatThrownBy(() -> service.cancelReceipt(RECEIPT, new CancelReceiptRequest("lần 2")))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThat(receipt.getCancelReason()).isNull();
    }

    // ------------------------------------------------------------------ đọc

    @Test
    @DisplayName("Danh sách: from > to → 400 validation, không truy vấn; size kẹp 1–100, page âm = 0")
    void listValidatesTheRangeAndClampsPaging() {
        assertThatThrownBy(() -> service.listReceipts(null, TODAY, TODAY.minusDays(1), null, 0, 20))
                .isInstanceOf(ConstraintViolationException.class);
        verifyNoInteractions(queries);

        when(queries.findPage(any(), anyLong(), anyInt())).thenReturn(List.of());
        service.listReceipts(StockReceiptStatus.DRAFT, TODAY, TODAY, SUPPLIER, -3, 500);
        verify(queries).findPage(new StockReceiptQueryRepository.Filter(BRANCH, StockReceiptStatus.DRAFT, TODAY, TODAY,
                SUPPLIER), 0L, 100);
    }

    @Test
    @DisplayName("Xem phiếu của chi nhánh khác → 403")
    void getOtherBranchReceiptIsDenied() {
        when(receipts.findById(RECEIPT)).thenReturn(Optional.of(draft(TODAY, line(1L, GOODS, 5, null, null, null))));
        doThrow(new AccessDeniedScopeException("branch:1", "branch:2")).when(scope).check(eq(BRANCH));

        assertThatThrownBy(() -> service.getReceipt(RECEIPT)).isInstanceOf(AccessDeniedScopeException.class);
        verifyNoInteractions(mapper);
    }

    // ------------------------------------------------------------------ dựng dữ liệu

    private void stubLots(Map<Long, Long> lotByLine, LockedLot locked) {
        when(lots.ensureItem(eq(BRANCH), anyLong())).thenReturn(400L);
        when(lots.ensureDefaultLot(400L)).thenReturn(lotByLine.values().iterator().next());
        when(lots.lockLots(any())).thenReturn(List.of(locked));
    }

    private static Supplier supplier(boolean active) {
        Supplier supplier = Supplier.create("NCC Minh Long", "0901000000", null);
        ReflectionTestUtils.setField(supplier, "id", SUPPLIER);
        if (!active) {
            supplier.update("NCC Minh Long", "0901000000", null, false);
        }
        return supplier;
    }

    private static ProductInfo product(long id, boolean tracksExpiry) {
        return new ProductInfo(id, "P" + id, tracksExpiry ? ProductType.VACCINE : ProductType.GOODS, false,
                tracksExpiry, null, 1000L, true);
    }

    private static LockedLot lockedLot(long id, long productId, LocalDate expiry, int quantity) {
        return new LockedLot(id, 400L, BRANCH, productId, expiry == null ? null : "L1", expiry, quantity,
                expiry == null);
    }

    private static ReceiptLineRequest goodsLine(int quantity) {
        return new ReceiptLineRequest(GOODS, quantity, 1000L, null, null);
    }

    private static StockReceiptRequest request(LocalDate date, ReceiptLineRequest... lines) {
        return new StockReceiptRequest(SUPPLIER, date, null, List.of(lines));
    }

    private static StockReceiptLine line(long id, long productId, int quantity, String lotNumber, LocalDate expiry,
            Long lotId) {
        StockReceiptLine line = StockReceiptLine.of(productId, quantity, 1000L, lotNumber, expiry);
        ReflectionTestUtils.setField(line, "id", id);
        if (lotId != null) {
            line.assignLot(lotId);
        }
        return line;
    }

    private static StockReceipt draft(LocalDate date, StockReceiptLine... lines) {
        StockReceipt receipt = StockReceipt.draft("PN-261221-0001", BRANCH, SUPPLIER, date, null, ACTOR,
                new ArrayList<>(List.of(lines)));
        ReflectionTestUtils.setField(receipt, "id", RECEIPT);
        return receipt;
    }

    private static StockReceipt confirmed(StockReceiptLine... lines) {
        StockReceipt receipt = draft(TODAY.minusDays(2), lines);
        receipt.confirm(ACTOR, NOW.minusSeconds(3600));
        return receipt;
    }
}
