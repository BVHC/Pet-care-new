package com.petcare.module.identity.service;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.identity.dto.NotificationSettingsDto;
import com.petcare.module.identity.dto.NotificationSettingsDto.ChannelToggle;
import com.petcare.module.identity.entity.Account;
import com.petcare.module.identity.repository.AccountRepository;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.BranchScope;

/**
 * Đọc và lưu cài đặt nhận thông báo nhắc của khách vào cột JSONB {@code accounts.notification_settings}.
 * Mọi giá trị thiếu mặc định là {@code true}.
 */
@Service
public class MyNotificationSettingsService {

    private static final String KEY_APPOINTMENT = "appointmentReminder";
    private static final String KEY_VACCINE = "vaccineReminder";
    private static final String KEY_FOLLOW_UP = "followUpReminder";

    private final AccountRepository accounts;
    private final BranchScope branchScope;

    public MyNotificationSettingsService(AccountRepository accounts, BranchScope branchScope) {
        this.accounts = accounts;
        this.branchScope = branchScope;
    }

    @Transactional(readOnly = true)
    public NotificationSettingsDto getMySettings() {
        Long accountId = branchScope.current().accountId();
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("tài khoản", accountId));
        return fromMap(account.getNotificationSettings());
    }

    @Transactional
    public NotificationSettingsDto updateMySettings(NotificationSettingsDto request) {
        Long accountId = branchScope.current().accountId();
        Account account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("tài khoản", accountId));
        account.updateNotificationSettings(toMap(request));
        accounts.saveAndFlush(account);
        return request;
    }

    private static NotificationSettingsDto fromMap(Map<String, Object> raw) {
        Map<String, Object> safe = raw == null ? Map.of() : raw;
        return new NotificationSettingsDto(
                readToggle(safe.get(KEY_APPOINTMENT)),
                readToggle(safe.get(KEY_VACCINE)),
                readToggle(safe.get(KEY_FOLLOW_UP)));
    }

    private static ChannelToggle readToggle(Object entry) {
        if (!(entry instanceof Map<?, ?> map)) {
            return new ChannelToggle(true, true);
        }
        return new ChannelToggle(boolOrDefault(map.get("email")), boolOrDefault(map.get("inApp")));
    }

    private static boolean boolOrDefault(Object value) {
        return value instanceof Boolean b ? b : true;
    }

    private static Map<String, Object> toMap(NotificationSettingsDto req) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(KEY_APPOINTMENT, Map.of("email", req.appointmentReminder().email(), "inApp", req.appointmentReminder().inApp()));
        result.put(KEY_VACCINE, Map.of("email", req.vaccineReminder().email(), "inApp", req.vaccineReminder().inApp()));
        result.put(KEY_FOLLOW_UP, Map.of("email", req.followUpReminder().email(), "inApp", req.followUpReminder().inApp()));
        return result;
    }
}

