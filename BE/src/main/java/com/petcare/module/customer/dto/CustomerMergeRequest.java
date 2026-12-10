package com.petcare.module.customer.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** custmerge-v1 #2 {@code CustomerMergeRequest}. */
public record CustomerMergeRequest(
        @NotNull(message = "Vui lòng chọn hồ sơ nguồn") @Positive Long sourceCustomerId,
        @NotNull(message = "Vui lòng chọn hồ sơ đích") @Positive Long targetCustomerId,
        @NotNull(message = "Thiếu xác nhận gộp") Boolean confirm) {
}

