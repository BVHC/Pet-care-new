package com.petcare.module.inventory.dto;

/** Loại sự kiện trong đường đi của lô (stockops-v1 {@code LotTraceEvent.kind}). */
public enum LotTraceEventKind {
    RECEIPT,
    TRANSFER_IN,
    TRANSFER_OUT,
    TRANSFER_CANCEL,
    ORDER_ISSUE,
    VACCINATION,
    ADJUSTMENT
}

