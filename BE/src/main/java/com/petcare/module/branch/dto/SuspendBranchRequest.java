package com.petcare.module.branch.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** branchlife-v1 #2 {@code SuspendBranchRequest}. */
public record SuspendBranchRequest(
        @NotBlank(message = "Vui lòng nhập lý do") @Size(max = 300, message = "Lý do tối đa 300 ký tự") String reason,
        LocalDate expectedResumeOn,
        @NotNull(message = "Vui lòng chọn có hủy hàng loạt lịch đặt trước hay không") Boolean cancelBookings,
        Long careTaskTargetBranchId) {
}

