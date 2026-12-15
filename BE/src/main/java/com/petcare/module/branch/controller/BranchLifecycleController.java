package com.petcare.module.branch.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.branch.dto.BranchLifecycleResponse;
import com.petcare.module.branch.dto.CloseBranchRequest;
import com.petcare.module.branch.dto.ClosureImpactResponse;
import com.petcare.module.branch.dto.SuspendBranchRequest;
import com.petcare.module.branch.service.BranchLifecycleService;
import com.petcare.platform.model.ApiResponse;

import jakarta.validation.Valid;

/**
 * {@code /api/branches/{branchId}/*} của branchlife-v1 (UC13, #1–4). Chỉ {@code SUPER_MANAGER}.
 */
@RestController
@RequestMapping("/api/branches/{branchId}")
@PreAuthorize(BranchAccess.SUPER_MANAGER_WRITE)
public class BranchLifecycleController {

    private final BranchLifecycleService lifecycle;

    public BranchLifecycleController(BranchLifecycleService lifecycle) {
        this.lifecycle = lifecycle;
    }

    @GetMapping("/closure-impact")
    public ApiResponse<ClosureImpactResponse> closureImpact(@PathVariable Long branchId) {
        return ApiResponse.ok(lifecycle.getClosureImpact(branchId));
    }

    @PostMapping("/suspend")
    public ApiResponse<BranchLifecycleResponse> suspend(@PathVariable Long branchId,
            @Valid @RequestBody SuspendBranchRequest request) {
        return ApiResponse.ok(lifecycle.suspendBranch(branchId, request), "Đã tạm ngừng chi nhánh");
    }

    @PostMapping("/resume")
    public ApiResponse<BranchLifecycleResponse> resume(@PathVariable Long branchId) {
        return ApiResponse.ok(lifecycle.resumeBranch(branchId), "Đã mở lại chi nhánh");
    }

    @PostMapping("/close")
    public ApiResponse<BranchLifecycleResponse> close(@PathVariable Long branchId,
            @Valid @RequestBody CloseBranchRequest request) {
        return ApiResponse.ok(lifecycle.closeBranch(branchId, request), "Đã đóng cửa chi nhánh");
    }
}

