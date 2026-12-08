package com.petcare.module.ai.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.ai.dto.RecoStatsResponse;
import com.petcare.module.ai.service.RecoEventService;
import com.petcare.platform.config.ApiErrorDoc;
import com.petcare.platform.model.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Thống kê hiệu quả gợi ý UC92 — ai-v1 #16 (BR-AI-38, docs/adr/0167). Chỉ SUPER_MANAGER. */
@RestController
@RequestMapping("/api/ai/reco-stats")
public class RecoStatsController {

    private final RecoEventService events;

    public RecoStatsController(RecoEventService events) {
        this.events = events;
    }

    /** ai-v1 #16. */
    @Operation(operationId = "getRecommendationStats", tags = "Pet assistant",
            summary = "Thống kê tương tác gợi ý",
            description = "UC92 · BR-AI-38. Actor: A04. Quyền: Chỉ SUPER_MANAGER. Chuyển trạng thái: —. Tổng hợp SHOWN, "
                + "CLICKED, DISMISSED, ADDED_TO_CART, CTR, tỉ lệ ẩn và tỉ lệ thêm giỏ theo nhóm và phiên bản thuật toán.",
            parameters = {
                    @Parameter(name = "days", in = ParameterIn.QUERY, example = "30",
                            description = "Số ngày gần nhất, 1–365, vắng = 30")})
    @ApiErrorDoc(status = 400, description = "`VALIDATION_FAILED` `days` ngoài 1–365")
    @ApiErrorDoc(status = 403)
    @GetMapping
    @PreAuthorize(KnowledgeController.SUPER_MANAGER)
    public ApiResponse<RecoStatsResponse> getRecommendationStats(
            @RequestParam(defaultValue = "30") @Min(value = 1, message = "days phải từ 1 tới 365")
            @Max(value = 365, message = "days phải từ 1 tới 365") int days) {
        return ApiResponse.ok(events.stats(days));
    }
}

