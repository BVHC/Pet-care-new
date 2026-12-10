package com.petcare.module.ai.controller;

import java.util.List;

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

import com.petcare.module.ai.dto.RecoGroup;
import com.petcare.module.ai.dto.RecommendationResponse;
import com.petcare.module.ai.dto.RecordRecoEventsRequest;
import com.petcare.module.ai.dto.RelatedProductItem;
import com.petcare.module.ai.dto.VaccinationSummary;
import com.petcare.module.ai.service.RecoEventService;
import com.petcare.module.ai.service.RecommendationService;
import com.petcare.module.ai.service.RelatedProductService;
import com.petcare.module.ai.service.VaccinationSummaryService;
import com.petcare.platform.config.ApiErrorDoc;
import com.petcare.platform.model.ApiResponse;
import com.petcare.platform.security.BranchScope;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Trợ lý theo thú của khách — ai-v1 #3 (UC91, BR-AI-11; docs/adr/0142), #4 (UC92, BR-AI-18…23; docs/adr/0133) và #15
 * (BR-AI-38; docs/adr/0167). Khách lấy từ token; {@code petId} chỉ từ đường dẫn / body. Thú của người khác hoặc chủ cũ là
 * 404 (kiểm lại mỗi lần gọi), thú đã mất là 400 {@code BR-KH-05}. Không chứa logic: {@link VaccinationSummaryService},
 * {@link RecommendationService} và {@link RecoEventService} xử lý. {@code limit} ngoài 1–12 do Spring MVC kiểm
 * ({@code HandlerMethodValidationException} → 400 {@code VALIDATION_FAILED}, không đặt {@code @Validated} ở lớp). Bean
 * Validation (kiểu của {@code petId}) chạy trước {@code @PreAuthorize} (docs/adr/0028).
 */
@RestController
@RequestMapping("/api")
public class PetAssistantController {

    private static final String OWNER_ONLY = "hasRole('CUSTOMER')";

    private final VaccinationSummaryService vaccinations;
    private final RecommendationService recommendations;
    private final RecoEventService recoEvents;
    private final RelatedProductService relatedProducts;
    private final BranchScope scope;

    public PetAssistantController(VaccinationSummaryService vaccinations, RecommendationService recommendations,
            RecoEventService recoEvents, RelatedProductService relatedProducts, BranchScope scope) {
        this.vaccinations = vaccinations;
        this.recommendations = recommendations;
        this.recoEvents = recoEvents;
        this.relatedProducts = relatedProducts;
        this.scope = scope;
    }

    /** ai-v1 #3. */
    @Operation(operationId = "getPetVaccinationSummary", tags = "Pet assistant", summary = "Tra lịch tiêm của thú",
            description = "UC91 · BR-AI-11, 12. Actor: A02. Quyền: CUSTOMER, chỉ thú hiện thuộc về mình. Chuyển trạng thái: —. "
                + "Tất định, không qua LLM, chỉ mũi tiêm ghi nhận tại hệ thống (04 nguyên tắc 9); mỗi loại vaccine lấy mũi "
                + "mới nhất chưa bị thay thế. Không ghi nội dung vào nhật ký. Giao diện gọi sau `NEED_PET_CHOICE` hoặc khi "
                + "đã biết thú.",
            parameters = {@Parameter(name = "petId", in = ParameterIn.PATH, example = "12")})
    @ApiErrorDoc(status = 400, description = "`BR-KH-05` thú đã mất · `MALFORMED_REQUEST` `petId` sai kiểu")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404, description = "Không tìm thấy thú — cả khi thú thuộc người khác hoặc chủ cũ (ADR-0006)")
    @GetMapping("/me/ai/pets/{petId}/vaccination-summary")
    @PreAuthorize(OWNER_ONLY)
    public ApiResponse<VaccinationSummary> getPetVaccinationSummary(@PathVariable Long petId) {
        return ApiResponse.ok(vaccinations.summarizeForAccount(scope.current().accountId(), petId));
    }

    /** ai-v1 #4. */
    @Operation(operationId = "getPetRecommendations", tags = "Pet assistant", summary = "Gợi ý cá nhân hóa cho thú",
            description = "UC92 · BR-AI-18…23, 36…40. Actor: A02. Quyền: CUSTOMER, chỉ thú hiện thuộc về mình. Chuyển trạng thái: —. "
                + "Không bao giờ có thuốc, vaccine, sản phẩm kê đơn, dịch vụ khám / tiêm (BR-SP-01, BR-AI-18). Mỗi lần tính "
                + "từ dữ liệu thú hiện tại (BR-AI-23).",
            parameters = {
                    @Parameter(name = "petId", in = ParameterIn.PATH, example = "12"),
                    @Parameter(name = "group", in = ParameterIn.QUERY, example = "GROOMING",
                            description = "Vắng = cả ba nhóm"),
                    @Parameter(name = "limit", in = ParameterIn.QUERY, example = "6",
                            description = "1–12, vắng = 6 mỗi nhóm [CFG]")})
    @ApiErrorDoc(status = 400, description = "`BR-KH-05` thú đã mất · `VALIDATION_FAILED` `limit` ngoài 1–12")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404, description = "Không tìm thấy thú (kể cả thú của người khác)")
    @GetMapping("/me/ai/pets/{petId}/recommendations")
    @PreAuthorize(OWNER_ONLY)
    public ApiResponse<RecommendationResponse> getPetRecommendations(@PathVariable Long petId,
            @RequestParam(required = false) RecoGroup group,
            @RequestParam(required = false) @Min(value = 1, message = "limit phải từ 1 tới 12")
            @Max(value = 12, message = "limit phải từ 1 tới 12") Integer limit) {
        return ApiResponse.ok(recommendations.recommend(scope.current().accountId(), petId, group, limit));
    }

    /** ai-v1 #15. */
    @Operation(operationId = "recordRecommendationEvents", tags = "Pet assistant",
            summary = "Ghi nhận sự kiện phản hồi gợi ý",
            description = "UC92 · BR-AI-38. Actor: A02. Quyền: CUSTOMER, chỉ thú hiện thuộc về mình. Chuyển trạng thái: —. "
                + "Ghi lô tối đa 18 sự kiện; SHOWN khử trùng lặp mỗi ngày theo (thú, mục); DISMISSED ẩn mục cho riêng thú "
                + "trong [CFG] `ai.reco.dismiss_days` ngày; ADDED_TO_CART chỉ cho PRODUCT.")
    @ApiErrorDoc(status = 400, description = "`BR-KH-05` thú đã mất · `BR-AI-38` `ADDED_TO_CART` cho dịch vụ · "
            + "`VALIDATION_FAILED` lô rỗng / quá 18 mục / điểm ngoài 0–100")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404, description = "Không tìm thấy thú (kể cả thú của người khác)")
    @PostMapping("/me/ai/recommendations/events")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(OWNER_ONLY)
    public void recordRecommendationEvents(@Valid @RequestBody RecordRecoEventsRequest request) {
        recoEvents.recordEvents(scope.current().accountId(), request);
    }

    @Operation(operationId = "getRelatedProducts", tags = "Pet assistant",
            summary = "Sản phẩm thường mua kèm và tương tự",
            description = "UC92 · BR-AI-18, 40. Actor: A01. Quyền: Public. Chuyển trạng thái: —. Công khai cho trang chi tiết sản phẩm (/shop/:id). Ưu tiên đồng xuất hiện (co-purchase) rồi bổ sung sản phẩm cùng danh mục/loài còn hàng; không bao giờ trả thuốc kê đơn.",
            parameters = {
                    @Parameter(name = "productId", in = ParameterIn.PATH, example = "1"),
                    @Parameter(name = "limit", in = ParameterIn.QUERY, example = "4",
                            description = "Số lượng gợi ý tối đa, từ 1 tới 8")})
    @ApiErrorDoc(status = 400, description = "`VALIDATION_FAILED` `limit` ngoài 1–8")
    @GetMapping("/public/ai/products/{productId}/related")
    public ApiResponse<List<RelatedProductItem>> getRelatedProducts(@PathVariable Long productId,
            @RequestParam(defaultValue = "4") @Min(value = 1, message = "limit phải từ 1 tới 8")
            @Max(value = 8, message = "limit phải từ 1 tới 8") int limit) {
        return ApiResponse.ok(relatedProducts.findRelated(productId, limit));
    }
}
