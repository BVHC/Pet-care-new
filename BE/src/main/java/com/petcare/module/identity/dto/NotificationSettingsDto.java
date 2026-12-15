package com.petcare.module.identity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Cài đặt nhận thông báo của khách ({@code GET/PUT /api/me/notification-settings}).
 * Ba loại nhắc (lịch hẹn, tái chủng, tái khám) × hai kênh ({@code email}, {@code inApp}).
 */
public record NotificationSettingsDto(
        @NotNull @Valid ChannelToggle appointmentReminder,
        @NotNull @Valid ChannelToggle vaccineReminder,
        @NotNull @Valid ChannelToggle followUpReminder) {

    public record ChannelToggle(@NotNull Boolean email, @NotNull Boolean inApp) {
    }
}

