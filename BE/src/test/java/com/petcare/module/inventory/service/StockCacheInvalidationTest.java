package com.petcare.module.inventory.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import com.petcare.module.inventory.entity.LockedLot;
import com.petcare.module.inventory.entity.MovementType;
import com.petcare.module.inventory.repository.StockLotDao;
import com.petcare.module.inventory.repository.StockReservationDao;
import com.petcare.platform.cache.CacheVersions;
import com.petcare.platform.cache.VersionedCache;

/**
 * docs/adr/0173 D8: mọi lần đổi số dư lô hoặc hàng giữ online làm mới nhóm cache {@code stock} ("chi nhánh còn hàng"
 * của API sản phẩm công khai); lần ghi bị từ chối hoặc không đổi dòng nào thì không.
 */
class StockCacheInvalidationTest {

    private static final Instant NOW = Instant.parse("2026-10-16T03:00:00Z");

    private final VersionedCache cache = mock(VersionedCache.class);
    private final StockLotDao lots = mock(StockLotDao.class);
    private final StockLedger ledger = new StockLedger(lots, Clock.fixed(NOW, ZoneOffset.UTC), cache);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final StockReservationDao reservations = new StockReservationDao(jdbc, cache);

    private static LockedLot lot(int quantity) {
        return new LockedLot(5L, 2L, 1L, 9L, "L1", LocalDate.of(2027, 1, 1), quantity, false);
    }

    @Test
    void ledgerWriteBumpsStock() {
        ledger.apply(lot(10), -4, MovementType.SALE, "orders", 77L, 3L);

        verify(cache).bumpAfterCommit(CacheVersions.STOCK);
    }

    @Test
    void refusedLedgerWriteDoesNotBump() {
        assertThatThrownBy(() -> ledger.apply(lot(3), -4, MovementType.SALE, "orders", 1L, 3L));

        verify(cache, never()).bumpAfterCommit(anyString());
    }

    @Test
    void holdReleaseAndConsumeBumpStockOnlyWhenARowChanged() {
        when(jdbc.update(anyString(), any(SqlParameterSource.class))).thenReturn(1, 0, 0);

        reservations.insertHeld(1L, 2L, 3L, 4, NOW);
        verify(cache).bumpAfterCommit(CacheVersions.STOCK);

        reservations.releaseHeld(1L, NOW);
        reservations.consumeHeld(1L, NOW);
        verify(cache).bumpAfterCommit(CacheVersions.STOCK); // vẫn một lần: hai lệnh sau không đổi dòng nào
    }
}
