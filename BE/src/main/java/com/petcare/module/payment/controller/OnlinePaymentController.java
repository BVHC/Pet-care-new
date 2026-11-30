package com.petcare.module.payment.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.petcare.module.payment.dto.PaymentSessionResponse;
import com.petcare.module.payment.dto.PaymentTransactionResponse;
import com.petcare.module.payment.service.OnlinePaymentService;
import com.petcare.platform.config.ApiErrorDoc;
import com.petcare.platform.model.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Positive;

/** Thanh toán online của khách (payment-v1 #1, #2; UC63; docs/adr/0159). */
@Validated
@RestController
@RequestMapping("/api/me")
public class OnlinePaymentController {

    private static final String CUSTOMER = "hasRole('CUSTOMER')";

    private final OnlinePaymentService payments;

    public OnlinePaymentController(OnlinePaymentService payments) {
        this.payments = payments;
    }

    @Operation(operationId = "payOnlineOrder", tags = "Online payment", summary = "Bắt đầu thanh toán đơn online",
            description = "UC63 · BR-TG-06, 09, 11. Actor: A02. Quyền: CUSTOMER, chỉ đơn của mình. "
                    + "Chuyển trạng thái: — → PENDING (Giao dịch#1). Giao diện chuyển khách tới `redirectUrl`. "
                    + "Kết quả chỉ tin từ callback đã ký (A3).")
    @ApiErrorDoc(status = 400, description = "`BR-TG-06` đơn đã quá hạn thanh toán (`BR-BH-12`)")
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404)
    @ApiErrorDoc(status = 409, description = "Đơn không ở `PENDING_PAYMENT` · đã có giao dịch `PENDING`")
    @PostMapping("/online-orders/{onlineOrderId}/pay")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CUSTOMER)
    public ApiResponse<PaymentSessionResponse> payOnlineOrder(
            @Parameter(in = ParameterIn.PATH, description = "Mã đơn hàng online", example = "12")
            @PathVariable @Positive Long onlineOrderId,
            HttpServletRequest request) {
        return ApiResponse.created(payments.startPayment(onlineOrderId, request.getRemoteAddr()),
                "Đã tạo giao dịch thanh toán");
    }

    @Operation(operationId = "getMyPaymentTransaction", tags = "Online payment", summary = "Trạng thái giao dịch của tôi",
            description = "UC63 · BR-TG-06. Actor: A02. Quyền: CUSTOMER, chỉ đơn của mình. Chuyển trạng thái: —. "
                    + "Trang kết quả sau khi quay lại từ cổng hỏi endpoint này.")
    @ApiErrorDoc(status = 400)
    @ApiErrorDoc(status = 403)
    @ApiErrorDoc(status = 404, description = "Không tìm thấy giao dịch — cả khi thuộc người khác")
    @GetMapping("/payment-transactions/{transactionId}")
    @PreAuthorize(CUSTOMER)
    public ApiResponse<PaymentTransactionResponse> getMyPaymentTransaction(
            @Parameter(in = ParameterIn.PATH, description = "Mã giao dịch", example = "41")
            @PathVariable @Positive Long transactionId) {
        return ApiResponse.ok(payments.getMine(transactionId));
    }
}
