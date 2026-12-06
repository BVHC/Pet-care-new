package com.petcare.module.identity.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.identity.repository.RefreshTokenRepository;
import com.petcare.module.identity.repository.SessionRepository;
import com.petcare.platform.cache.VersionedCache;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.security.JwtTokenService;

/**
 * docs/adr/0173 G5: các câu UPDATE hàng loạt trên {@code sessions} không qua entity listener, nên {@link SessionService}
 * tự làm mới cache tra phiên của tài khoản — sau câu ghi, trong cùng transaction (tăng thật sự chạy sau commit).
 */
class SessionCacheInvalidationTest {

    private static final Instant NOW = Instant.parse("2026-10-06T03:00:00Z");

    private final SessionRepository sessions = mock(SessionRepository.class);
    private final VersionedCache cache = mock(VersionedCache.class);
    private final SessionService service = new SessionService(sessions, mock(RefreshTokenRepository.class),
            mock(SystemConfigApi.class), mock(JwtTokenService.class), Clock.fixed(NOW, TimeConfig.BUSINESS_ZONE),
            cache);

    @Test
    void logoutBumpsTheOwnerAfterRevoking() {
        when(sessions.findAccountIdById(9L)).thenReturn(Optional.of(5L));

        service.revoke(9L);

        InOrder order = inOrder(sessions, cache);
        order.verify(sessions).revokeById(9L, NOW);
        order.verify(cache).bumpAfterCommit("acct:5");
    }

    @Test
    void logoutOfAnUnknownSessionBumpsNothing() {
        when(sessions.findAccountIdById(9L)).thenReturn(Optional.empty());

        service.revoke(9L);

        verify(cache, never()).bumpAfterCommit(any());
    }

    @Test
    void revokeAllAndRevokeOthersBumpTheAccount() {
        service.revokeAll(5L);
        service.revokeOthers(6L, 9L);

        verify(sessions).revokeAllByAccount(5L, NOW);
        verify(cache).bumpAfterCommit("acct:5");
        verify(sessions).revokeAllByAccountExcept(anyLong(), anyLong(), any());
        verify(cache).bumpAfterCommit("acct:6");
    }
}
