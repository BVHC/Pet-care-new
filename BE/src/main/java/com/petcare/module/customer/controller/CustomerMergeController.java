package com.petcare.module.customer.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.customer.dto.CustomerMergeRequest;
import com.petcare.module.customer.dto.CustomerMergeResultResponse;
import com.petcare.module.customer.dto.MergePreviewResponse;
import com.petcare.module.customer.service.CustomerMergeService;
import com.petcare.platform.model.ApiResponse;

import jakarta.validation.Valid;

/** {@code custmerge-v1} #1–2 (UC27, BR-KH-11…14). Chỉ {@code BRANCH_MANAGER}. */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('BRANCH_MANAGER')")
public class CustomerMergeController {

    private final CustomerMergeService merges;

    public CustomerMergeController(CustomerMergeService merges) {
        this.merges = merges;
    }

    @GetMapping("/customers/{customerId}/merge-preview")
    public ApiResponse<MergePreviewResponse> preview(@PathVariable Long customerId,
            @RequestParam Long sourceCustomerId) {
        return ApiResponse.ok(merges.preview(customerId, sourceCustomerId));
    }

    @PostMapping("/customer-merges")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomerMergeResultResponse> merge(@Valid @RequestBody CustomerMergeRequest request) {
        return ApiResponse.created(merges.merge(request), "Đã gộp hồ sơ khách");
    }
}

