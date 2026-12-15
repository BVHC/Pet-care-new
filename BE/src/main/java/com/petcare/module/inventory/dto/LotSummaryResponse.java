package com.petcare.module.inventory.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/** Thông tin tóm tắt của một lô hàng (stockops-v1 {@code LotSummary}, UC79). */
public record LotSummaryResponse(
        @Schema(example = "8") Long lotId,
        @Schema(example = "6") Long productId,
        @Schema(example = "Vaccine Dại Rabisin") String productName,
        @Schema(example = "VG2402") String lotNumber,
        @Schema(example = "2027-04-08") LocalDate expiryDate,
        @Schema(example = "1") Long branchId,
        @Schema(example = "40") int quantity) {
}

