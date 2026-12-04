package com.petcare.module.ai.dto;

import java.time.LocalDate;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/** Một thẻ nhắc chăm sóc đúng thời điểm, không điểm, không cache (UC92, BR-AI-39, docs/adr/0168). */
public record CareReminder(
        @Schema(example = "VACCINE_OVERDUE", requiredMode = Schema.RequiredMode.REQUIRED)
        CareReminderType type,

        @Schema(example = "HIGH", requiredMode = Schema.RequiredMode.REQUIRED)
        CareReminderUrgency urgency,

        @Schema(example = "Lịch tiêm Dại đã quá hạn từ 01/12/2026", requiredMode = Schema.RequiredMode.REQUIRED)
        String title,

        @Schema(example = "2026-12-01", nullable = true)
        LocalDate dueDate,

        @Schema(example = "/booking", requiredMode = Schema.RequiredMode.REQUIRED)
        String actionPath,

        @Schema(example = "Đặt lịch tiêm", requiredMode = Schema.RequiredMode.REQUIRED)
        String actionLabel,

        @Schema(example = "{\"dueDate\":\"2026-12-01\"}",
                description = "Tham số dữ kiện dựng thẻ nhắc (BR-AI-39)", requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, String> params) {
}

