package com.petcare.module.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.dao.PessimisticLockingFailureException;

import com.petcare.module.payment.api.PaymentGatewayClient;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayTransaction;
import com.petcare.module.payment.dto.VnpayIpnAck;
import com.petcare.module.payment.service.PaymentCallbackService.Outcome;

/** IPN ngoài transaction (docs/adr/0159): chữ ký sai không chạm DB; mỗi kết quả ra đúng RspCode; exception → 99. */
class PaymentCallbackFacadeTest {

    private static final Map<String, String> PARAMS = Map.of("vnp_TxnRef", "TT1", "vnp_SecureHash", "abc");
    private static final GatewayTransaction REPORTED = new GatewayTransaction("TT1", "N1", 1_000, GatewayStatus.SUCCEEDED);

    private final PaymentGatewayClient gateway = mock(PaymentGatewayClient.class);
    private final PaymentCallbackService callbacks = mock(PaymentCallbackService.class);
    private final PaymentCallbackFacade facade = new PaymentCallbackFacade(gateway, callbacks);

    @Test
    void badSignatureIs97AndNeverReachesTheDatabase() {
        when(gateway.verifyCallback(PARAMS)).thenReturn(Optional.empty());

        assertThat(facade.receive(PARAMS)).isEqualTo(VnpayIpnAck.INVALID_SIGNATURE);
        verifyNoInteractions(callbacks);
    }

    @Test
    void eachOutcomeMapsToItsVnpayCode() {
        when(gateway.verifyCallback(PARAMS)).thenReturn(Optional.of(REPORTED));
        Map<Outcome, String> expected = Map.of(Outcome.CONFIRMED, "00", Outcome.ORDER_NOT_FOUND, "01",
                Outcome.ALREADY_CONFIRMED, "02", Outcome.INVALID_AMOUNT, "04", Outcome.NOT_FINAL, "99");

        expected.forEach((outcome, code) -> {
            when(callbacks.handle(REPORTED)).thenReturn(outcome);
            assertThat(facade.receive(PARAMS).rspCode()).as(outcome.name()).isEqualTo(code);
        });
    }

    @Test
    void anyExceptionAfterRollbackIs99SoVnpayRetries() {
        when(gateway.verifyCallback(PARAMS)).thenReturn(Optional.of(REPORTED));
        doThrow(new PessimisticLockingFailureException("deadlock")).when(callbacks).handle(any());

        assertThat(facade.receive(PARAMS)).isEqualTo(VnpayIpnAck.UNKNOWN_ERROR);
    }
}
