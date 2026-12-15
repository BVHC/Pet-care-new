package com.petcare.module.identity.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.identity.dto.NotificationSettingsDto;
import com.petcare.module.identity.service.MyNotificationSettingsService;
import com.petcare.platform.model.ApiResponse;

import jakarta.validation.Valid;

/**
 * Cài đặt nhận thông báo nhắc của khách ({@code /api/me/notification-settings}). Chỉ role {@code CUSTOMER}.
 */
@RestController
@RequestMapping("/api/me/notification-settings")
@PreAuthorize("hasRole('CUSTOMER')")
public class MyNotificationSettingsController {

    private final MyNotificationSettingsService service;

    public MyNotificationSettingsController(MyNotificationSettingsService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<NotificationSettingsDto> getSettings() {
        return ApiResponse.ok(service.getMySettings());
    }

    @PutMapping
    public ApiResponse<NotificationSettingsDto> updateSettings(@Valid @RequestBody NotificationSettingsDto request) {
        return ApiResponse.ok(service.updateMySettings(request), "Đã cập nhật cài đặt nhận thông báo");
    }
}

