package com.petcare.module.inventory.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** Một biến động trên đường đi của lô (stockops-v1 {@code LotTraceEvent}, UC79, BR-KO-13). */
public record LotTraceEventResponse(
        @Schema(example = "2026-12-09T10:20:35Z") Instant occurredAt,
        @Schema(example = "VACCINATION") LotTraceEventKind kind,
        @Schema(description = "Dương = nhập, âm = xuất", example = "-1") int quantity,
        @Schema(example = "TN-2612-00010") String documentCode,
        @Schema(example = "1") Long branchId,
        @Schema(description = "Chỉ với lô thuốc, vaccine (BR-KO-13)", example = "Lu") String petName,
        @Schema(description = "Chỉ với lô thuốc, vaccine (BR-KO-13)", example = "Nguyễn Minh Anh") String customerName) {
}

