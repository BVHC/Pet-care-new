package com.petcare.module.branch.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.petcare.module.branch.entity.BranchStatus;

/** branchlife-v1 #2–4 {@code BranchLifecycle}. */
public record BranchLifecycleResponse(
        Long branchId,
        BranchStatus status,
        Instant suspendedAt,
        LocalDate expectedResumeOn,
        Instant closedAt,
        String reason) {
}

