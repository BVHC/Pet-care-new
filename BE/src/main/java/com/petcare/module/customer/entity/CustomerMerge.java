package com.petcare.module.customer.entity;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Bảng log {@code customer_merges} (V48, UC27, BR-KH-13). Không kế thừa {@code TimestampedEntity} vì bảng chỉ có
 * {@code created_at}.
 */
@Getter
@Entity
@Table(name = "customer_merges")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerMerge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_customer_id", nullable = false, updatable = false)
    private Long sourceCustomerId;

    @Column(name = "target_customer_id", nullable = false, updatable = false)
    private Long targetCustomerId;

    @Column(name = "executed_by", nullable = false, updatable = false)
    private Long executedBy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "moved", nullable = false, updatable = false)
    private Map<String, Integer> moved = new LinkedHashMap<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static CustomerMerge record(Long sourceCustomerId, Long targetCustomerId, Long executedBy,
            Map<String, Integer> moved, Instant createdAt) {
        CustomerMerge entity = new CustomerMerge();
        entity.sourceCustomerId = sourceCustomerId;
        entity.targetCustomerId = targetCustomerId;
        entity.executedBy = executedBy;
        entity.moved = new LinkedHashMap<>(moved);
        entity.createdAt = createdAt;
        return entity;
    }
}

