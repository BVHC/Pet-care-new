package com.petcare.module.content.entity;

/** BR-BV-02 và 03 #21: {@code DRAFT → PUBLISHED ⇄ HIDDEN} (quản lý) và {@code DRAFT → PENDING_REVIEW → PUBLISHED | REJECTED} (bác sĩ). */
public enum ArticleStatus { DRAFT, PENDING_REVIEW, REJECTED, PUBLISHED, HIDDEN }

