package com.petcare.module.inventory.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Đường đi đầy đủ của một lô hàng (stockops-v1 {@code LotTrace}, UC79). */
public record LotTraceResponse(
        LotSummaryResponse lot,
        List<LotTraceEventResponse> events,
        @Schema(example = "9") int remaining) {
}

