package com.petcare.module.ai.dto;

/** Mã lý do có cấu trúc cho từng mục gợi ý (BR-AI-37, docs/adr/0166). */
public enum ReasonCode {
    GENERIC,
    SPECIES_MATCH,
    AGE_RANGE,
    WEIGHT_RANGE,
    BREED_MATCH,
    KENNEL_MAX_WEIGHT,
    SERVICE_DUE,
    SERVICE_RECENT,
    USED_OTHER_GROOMING,
    STAYED_SAME_KENNEL,
    STAYED_BEFORE,
    PRODUCT_DUE,
    SAME_CATEGORY,
    CO_PURCHASE,
    COHORT_POPULAR,
    RECENTLY_POPULAR
}

