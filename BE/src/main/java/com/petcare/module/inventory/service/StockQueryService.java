package com.petcare.module.inventory.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.module.inventory.repository.InventoryQueryRepository;

/**
 * {@link StockQueryApi} thật (thay {@code StockQueryApiPlaceholder}, docs/adr/0042). Chỉ đọc, không khóa: bên quyết định
 * trừ kho dùng {@code StockApi} để khóa và kiểm lại. Tồn khả dụng = tổng lô chưa hết hạn (BR-KO-01) trừ phần HELD của đơn online (BR-BH-09);
 * {@code hasStockAnywhere} tính cả lô đã hết hạn còn số dư (BR-SP-05).
 */
@Service
@Transactional(readOnly = true)
public class StockQueryService implements StockQueryApi {

    private final InventoryQueryRepository inventory;
    private final Clock clock;

    public StockQueryService(InventoryQueryRepository inventory, Clock clock) {
        this.inventory = inventory;
        this.clock = clock;
    }

    @Override
    public int availableQuantity(Long branchId, Long productId) {
        return inventory.availableQuantity(branchId, productId, LocalDate.now(clock));
    }
    @Override
    public Map<Long, Integer> availableQuantities(Long branchId, Collection<Long> productIds) {
        return inventory.availableQuantities(branchId, productIds, LocalDate.now(clock));
    }

    @Override
    public Map<Long, Integer> findAvailableQuantity(Long branchId, Collection<Long> productIds) {
        return inventory.availableQuantities(branchId, productIds, LocalDate.now(clock));
    }

    @Override
    public Map<Long, Long> findChainAvailableQuantity(Collection<Long> productIds) {
        return inventory.chainAvailableQuantities(productIds, LocalDate.now(clock));
    }

    @Override
    public List<Long> branchIdsWithAvailableStock(Long productId) {
        return inventory.branchIdsWithAvailableStock(productId, LocalDate.now(clock));
    }

    @Override
    public Map<Long, List<Long>> branchIdsWithAvailableStock(Collection<Long> productIds) {
        return inventory.branchIdsWithAvailableStock(productIds, LocalDate.now(clock));
    }

    @Override
    public Set<Long> productIdsWithAvailableStock(Long branchId) {
        return inventory.productIdsWithAvailableStock(branchId, LocalDate.now(clock));
    }

    @Override
    public boolean hasStockAnywhere(Long productId) {
        return inventory.hasStockAnywhere(productId);
    }

    @Override
    public Set<Long> findProductIdsInStockAnywhere(Collection<Long> productIds) {
        return inventory.productIdsInStockAnywhere(productIds, LocalDate.now(clock));
    }

    @Override
    public List<LotMovement> findMovementsOfLot(Long lotId) {
        return inventory.findMovementsOfLot(lotId);
    }

    @Override
    public StockTotals sumQuantityByBranch(Long branchId) {
        return inventory.sumQuantityByBranch(branchId);
    }

    @Override
    public long countInTransitTransfersByBranch(Long branchId) {
        return inventory.countInTransitTransfersByBranch(branchId);
    }

    @Override
    public long countOpenStockCountsByBranch(Long branchId) {
        return inventory.countOpenStockCountsByBranch(branchId);
    }
}
