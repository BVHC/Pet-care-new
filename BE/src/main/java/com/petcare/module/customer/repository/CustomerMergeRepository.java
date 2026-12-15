package com.petcare.module.customer.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.petcare.module.customer.entity.CustomerMerge;

public interface CustomerMergeRepository extends JpaRepository<CustomerMerge, Long> {
}

