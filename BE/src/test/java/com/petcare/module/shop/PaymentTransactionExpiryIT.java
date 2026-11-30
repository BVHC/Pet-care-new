package com.petcare.module.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.payment.api.PaymentGatewayClient.GatewayStatus;
import com.petcare.module.payment.dto.VnpayIpnAck;
import com.petcare.module.payment.gateway.FakeGatewayClient;
import com.petcare.module.payment.job.PaymentTransactionExpiryJob;
import com.petcare.module.payment.service.PaymentCallbackFacade;
import com.petcare.module.shop.job.OnlineOrderPaymentExpiryJob;
import com.petcare.support.MutableClock;

/**
 * ST11 (docs/adr/0161 D2) trên Postgres 17 thật: giao dịch {@code PENDING} quá {@code expires_at + grace} →
 * {@code EXPIRED}, đơn vẫn chờ, giữ hàng nguyên, không thông báo, khách trả lại được; chưa qua {@code grace} (P1) không
 * đụng; đơn đang bị khóa → bỏ qua (SKIP LOCKED); IPN thành công về sau trên giao dịch {@code EXPIRED} không đổi gì (D5).
 * Thêm D0: hai IPN hủy với {@code vnp_TransactionNo=0} đều {@code 00}. Package {@code shop} để dùng
 * {@link OnlineOrderJobItSupport}. Era <b>năm 1978</b>: job quét không có cận dưới, cũ hơn era 1979 của ST10 / ST12.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, PaymentTransactionExpiryIT.TestBeans.class})
class PaymentTransactionExpiryIT extends OnlineOrderJobItSupport {

    private static final Instant START = Instant.parse("1978-06-15T03:00:00Z");
    /** [CFG] payment.txn_ttl_minutes = 15. */
    private static final Instant EXPIRES = START.plusSeconds(15 * 60);
    /** Quá expires_at + grace 10 phút (P1). */
    private static final Instant RUN = EXPIRES.plusSeconds(11 * 60);
    private static final long TOTAL = 2 * 100_000 + 30_000;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(START);
        }
    }

    @Autowired
    private PaymentTransactionExpiryJob job;
    @Autowired
    private OnlineOrderPaymentExpiryJob orderExpiry;
    @Autowired
    private FakeGatewayClient gateway;
    @Autowired
    private PaymentCallbackFacade callbacks;

    @Override
    protected Instant start() {
        return START;
    }

    private String pending(Placed order) {
        String code = "TT-IT-" + UUID.randomUUID().toString().substring(0, 10);
        jdbc.update("""
                INSERT INTO payment_transactions (code, online_order_id, gateway, amount, status, expires_at,
                                                  created_at, updated_at)
                VALUES (?, ?, 'FAKE', ?, 'PENDING', ?, ?, ?)""", code, order.id(), TOTAL, Timestamp.from(EXPIRES),
                Timestamp.from(START), Timestamp.from(START));
        return code;
    }

    private Map<String, Object> txn(String code) {
        return jdbc.queryForMap("SELECT * FROM payment_transactions WHERE code = ?", code);
    }

    @Test
    void anOverdueTransactionExpiresTheOrderKeepsWaitingAndTheCustomerCanPayAgain() {
        Placed order = place(a, 2);
        String code = pending(order);
        clock.set(RUN);

        job.run();

        assertThat(txn(code)).containsEntry("status", "EXPIRED");
        assertThat(onlineStatus(order.id())).as("đơn vẫn chờ thanh toán (BR-TG-09)").isEqualTo("PENDING_PAYMENT");
        assertThat(salesStatus(order.orderId())).isEqualTo("PENDING");
        assertThat(reservationStatus(order.id())).isEqualTo("HELD");
        assertThat(notices(a.accountId(), "PAYMENT_FAILED")).as("ST11 không gửi thông báo (D3)").isZero();
        assertThat(call(HttpMethod.POST, "/api/me/online-orders/" + order.id() + "/pay", token(a.accountId()), null)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);

        job.run();
        assertThat(txn(code)).as("chạy lại không đổi gì").containsEntry("status", "EXPIRED");
    }

    @Test
    void st10WaitsForTheOpenTransactionThenCancelsTheOrderOnceST11HasExpiredIt() {
        // D4 (docs/adr/0161) với hai job thật: ST10 bỏ qua đơn còn giao dịch PENDING → ST11 đóng → lượt ST10 sau hủy đơn
        Placed order = place(a, 2);
        String code = pending(order);
        clock.set(START.plusSeconds(25 * 3600)); // quá payment_due_at (24 giờ) và quá expires_at + grace

        orderExpiry.run();
        assertThat(onlineStatus(order.id())).as("ST10 chờ giao dịch đang mở").isEqualTo("PENDING_PAYMENT");
        assertThat(txn(code)).containsEntry("status", "PENDING");

        job.run();
        assertThat(txn(code)).containsEntry("status", "EXPIRED");
        assertThat(onlineStatus(order.id())).as("ST11 không hủy đơn").isEqualTo("PENDING_PAYMENT");

        orderExpiry.run();
        assertThat(onlineStatus(order.id())).isEqualTo("CANCELLED");
        assertThat(salesStatus(order.orderId())).isEqualTo("CANCELLED");
        assertThat(reservationStatus(order.id())).isEqualTo("RELEASED");
        assertThat(txn(code)).as("giao dịch FINAL giữ nguyên").containsEntry("status", "EXPIRED");
    }

    @Test
    void manyOverdueTransactionsWithTheSameExpiryAreAllClosedInOneRun() {
        Placed one = place(a, 1);
        Placed two = place(b, 1);
        Placed three = place(a, 1);
        String c1 = pending(one);
        String c2 = pending(two);
        String c3 = pending(three); // cùng expires_at: keyset phải phân biệt bằng id
        clock.set(RUN);

        job.run();

        assertThat(java.util.List.of(c1, c2, c3)).allSatisfy(c -> assertThat(txn(c)).containsEntry("status", "EXPIRED"));
    }

    @Test
    void aTransactionStillInsideTheGraceWindowIsNotTouched() {
        Placed order = place(a, 2);
        String code = pending(order);
        clock.set(EXPIRES.plusSeconds(5 * 60)); // quá expires_at nhưng chưa quá grace 10 phút (P1)

        job.run();

        assertThat(txn(code)).containsEntry("status", "PENDING");
    }

    @Test
    void anOrderLockedByAnotherFlowIsSkippedWithoutWaiting() throws Exception {
        Placed order = place(a, 2);
        String code = pending(order);
        clock.set(RUN);

        whileHeld(order.id(), () -> { }, job::run);

        assertThat(txn(code)).as("đơn đang bị khóa: lượt này bỏ qua").containsEntry("status", "PENDING");
        job.run();
        assertThat(txn(code)).containsEntry("status", "EXPIRED");
    }

    @Test
    void aLateSuccessfulCallbackOnAnExpiredTransactionChangesNothing() {
        Placed order = place(a, 2);
        String code = pending(order);
        clock.set(RUN);
        job.run();

        VnpayIpnAck ack = callbacks.receive(gateway.signedCallback(code, TOTAL, GatewayStatus.SUCCEEDED, "GW-LATE"));

        assertThat(ack).isEqualTo(VnpayIpnAck.ALREADY_CONFIRMED); // D5: chỉ log, ST14 / xử lý tay
        assertThat(txn(code)).containsEntry("status", "EXPIRED");
        assertThat(onlineStatus(order.id())).isEqualTo("PENDING_PAYMENT");
        assertThat(reservationStatus(order.id())).isEqualTo("HELD");
    }

    @Test
    void twoCancelledCallbacksWithTransactionNumberZeroAreBothRecorded() {
        Placed first = place(a, 2);
        Placed second = place(b, 2);
        String one = pending(first);
        String two = pending(second);

        VnpayIpnAck ackOne = callbacks.receive(gateway.signedCallback(one, TOTAL, GatewayStatus.FAILED, "0"));
        VnpayIpnAck ackTwo = callbacks.receive(gateway.signedCallback(two, TOTAL, GatewayStatus.FAILED, "0"));

        // D0: "0" là không có mã; lưu "0" thì lần hai đụng uq_payment_transactions_gateway_txn → 99 mãi
        assertThat(ackOne).isEqualTo(VnpayIpnAck.CONFIRMED);
        assertThat(ackTwo).isEqualTo(VnpayIpnAck.CONFIRMED);
        assertThat(txn(one)).containsEntry("status", "FAILED").containsEntry("gateway_txn_id", null);
        assertThat(txn(two)).containsEntry("status", "FAILED").containsEntry("gateway_txn_id", null);
    }
}
