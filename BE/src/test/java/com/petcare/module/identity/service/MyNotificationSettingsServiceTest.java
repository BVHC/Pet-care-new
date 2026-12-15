package com.petcare.module.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.petcare.module.identity.dto.NotificationSettingsDto;
import com.petcare.module.identity.dto.NotificationSettingsDto.ChannelToggle;
import com.petcare.module.identity.entity.Account;
import com.petcare.module.identity.repository.AccountRepository;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

class MyNotificationSettingsServiceTest {

    private static final long ACCOUNT_ID = 42L;

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final BranchScope branchScope = mock(BranchScope.class);
    private final MyNotificationSettingsService service = new MyNotificationSettingsService(accounts, branchScope);

    @BeforeEach
    void setUp() {
        SecurityPrincipal principal = mock(SecurityPrincipal.class);
        when(principal.accountId()).thenReturn(ACCOUNT_ID);
        when(branchScope.current()).thenReturn(principal);
    }

    @Test
    void defaultsAllTogglesToTrueWhenEmpty() {
        Account account = Account.registerCustomer("a@test.vn", "hash", Instant.now());
        when(accounts.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

        NotificationSettingsDto result = service.getMySettings();

        assertThat(result).isEqualTo(new NotificationSettingsDto(
                new ChannelToggle(true, true),
                new ChannelToggle(true, true),
                new ChannelToggle(true, true)));
    }

    @Test
    void fillsMissingBooleansWithTrueOnPartialMap() {
        Account account = Account.registerCustomer("a@test.vn", "hash", Instant.now());
        account.updateNotificationSettings(Map.of(
                "appointmentReminder", Map.of("email", false),
                "vaccineReminder", Map.of("inApp", false)));
        when(accounts.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

        NotificationSettingsDto result = service.getMySettings();

        assertThat(result.appointmentReminder()).isEqualTo(new ChannelToggle(false, true));
        assertThat(result.vaccineReminder()).isEqualTo(new ChannelToggle(true, false));
        assertThat(result.followUpReminder()).isEqualTo(new ChannelToggle(true, true));
    }

    @Test
    void updateMySettingsLocksAccountAndPersistsMap() {
        Account account = Account.registerCustomer("a@test.vn", "hash", Instant.now());
        when(accounts.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        NotificationSettingsDto req = new NotificationSettingsDto(
                new ChannelToggle(false, true),
                new ChannelToggle(true, false),
                new ChannelToggle(false, false));

        NotificationSettingsDto saved = service.updateMySettings(req);

        assertThat(saved).isEqualTo(req);
        assertThat(account.getNotificationSettings()).containsEntry("appointmentReminder", Map.of("email", false, "inApp", true));
        assertThat(account.getNotificationSettings()).containsEntry("vaccineReminder", Map.of("email", true, "inApp", false));
        assertThat(account.getNotificationSettings()).containsEntry("followUpReminder", Map.of("email", false, "inApp", false));
        verify(accounts).saveAndFlush(account);
    }
}

