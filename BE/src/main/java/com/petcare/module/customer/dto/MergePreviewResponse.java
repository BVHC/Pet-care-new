package com.petcare.module.customer.dto;

import java.util.List;

/** custmerge-v1 #1 {@code MergePreview}. */
public record MergePreviewResponse(
        Long targetCustomerId,
        Long sourceCustomerId,
        int petCount,
        int addressCount,
        int duplicateAddressCount,
        int appointmentCount,
        int boardingCount,
        int orderCount,
        int onlineOrderCount,
        int feedbackCount,
        int careTaskCount,
        List<String> warnings,
        List<String> blockers) {
}

