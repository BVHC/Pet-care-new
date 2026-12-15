package com.petcare.module.customer.dto;

import java.time.Instant;
import java.util.Map;

/** custmerge-v1 #2 {@code CustomerMergeResult}. */
public record CustomerMergeResultResponse(
        Long mergeId,
        Long sourceCustomerId,
        Long targetCustomerId,
        Map<String, Integer> moved,
        Instant createdAt) {
}

