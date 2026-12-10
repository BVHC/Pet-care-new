package com.petcare.module.inventory.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.inventory.dto.LotSummaryResponse;
import com.petcare.module.inventory.dto.LotTraceResponse;
import com.petcare.module.inventory.service.LotTraceService;
import com.petcare.platform.config.ApiErrorDoc;
import com.petcare.platform.model.ApiResponse;
import com.petcare.platform.model.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;

/**
 * {@code /api/stock-lots} của stockops-v1 (UC79, #12–13; BR-KO-13). BRANCH_MANAGER xem lô của chi nhánh mình; VET
 * chỉ xem lô thuốc và vaccine.
 */
@RestController
@RequestMapping("/api/stock-lots")
public class StockLotController {

    static final String LOT_TRACE_ROLES = "hasAnyRole('BRANCH_MANAGER','VET')";

    private final LotTraceService lotTrace;

    public StockLotController(LotTraceService lotTrace) {
        this.lotTrace = lotTrace;
    }

    /** stockops-v1 #12. */
    @Operation(operationId = "searchStockLots", tags = "Lot trace",
            summary = "Tìm lô hàng",
            description = "UC79 · BR-KO-13. Actor: A05, A07. Quyền: A05 lô của chi nhánh mình; A07 lô thuốc / vaccine. "
                    + "Chuyển trạng thái: —. Lọc tùy chọn theo `lotNumber` hoặc `productId`. Mới nhập trước.",
            parameters = {
                    @Parameter(name = "lotNumber", in = ParameterIn.QUERY, example = "AMX2405",
                            description = "Khớp một phần, không phân biệt hoa thường"),
                    @Parameter(name = "productId", in = ParameterIn.QUERY, example = "6"),
                    @Parameter(name = "page", in = ParameterIn.QUERY, example = "0"),
                    @Parameter(name = "size", in = ParameterIn.QUERY, example = "20")})
    @ApiErrorDoc(status = 400)
    @ApiErrorDoc(status = 403)
    @GetMapping
    @PreAuthorize(LOT_TRACE_ROLES)
    public ApiResponse<PageResponse<LotSummaryResponse>> searchLots(
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(lotTrace.searchLots(lotNumber, productId, page, size));
    }

    /** stockops-v1 #13. */
    @Operation(operationId = "traceStockLot", tags = "Lot trace",
            summary = "Truy vết đường đi của lô",
            description = "UC79 · BR-KO-13. Actor: A05, A07. Quyền: A05 lô của chi nhánh mình; A07 lô thuốc / vaccine. "
                    + "Chuyển trạng thái: —. Tên thú / khách chỉ có với lô thuốc, vaccine. Mỗi lượt xem ghi audit (BR-KO-13).",
            parameters = {
                    @Parameter(name = "lotId", in = ParameterIn.PATH, example = "8")})
    @ApiErrorDoc(status = 400)
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @GetMapping("/{lotId}/trace")
    @PreAuthorize(LOT_TRACE_ROLES)
    public ApiResponse<LotTraceResponse> traceLot(@PathVariable Long lotId) {
        return ApiResponse.ok(lotTrace.traceLot(lotId));
    }
}

