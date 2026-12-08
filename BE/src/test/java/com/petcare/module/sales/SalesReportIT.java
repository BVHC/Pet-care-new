package com.petcare.module.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.petcare.TestcontainersConfiguration;
import com.petcare.module.catalog.api.ServiceGroup;
import com.petcare.module.sales.api.OrderSource;
import com.petcare.module.sales.api.SalesReportApi;
import com.petcare.module.sales.api.SalesReportApi.LostRevenueRow;
import com.petcare.module.sales.api.SalesReportApi.RevenueRow;
import com.petcare.module.sales.api.SalesReportApi.ServiceCountRow;

/**
 * {@code SalesReportApi} (BR-BC-02, BR-BC-03 (2); docs/adr/0087) trên Postgres 17 thật: doanh thu theo chi nhánh và nguồn,
 * ranh giới kỳ nửa mở theo giờ Việt Nam, thất thu chỉ gồm hủy {@code UNPAID}, lượt dịch vụ theo {@code pending_at}.
 * Dữ liệu chèn bằng SQL trên chi nhánh / khách riêng nên không đụng IT khác.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, CashierClockConfig.class})
class SalesReportIT extends CashierItSupport {

    private static final LocalDate FROM = LocalDate.parse("2005-03-01");
    private static final LocalDate TO = LocalDate.parse("2005-03-31");
    /** 12:00 giờ Việt Nam ngày 15/03/2005, trong kỳ. */
    private static final Instant IN_PERIOD = Instant.parse("2005-03-15T05:00:00Z");

    @Autowired
    private SalesReportApi api;

    private long b1;
    private long b2;
    private long cashier1;
    private long cashier2;
    private final Map<Long, Long> shifts = new HashMap<>();

    @BeforeEach
    void setUp() {
        b1 = newBranch();
        b2 = newBranch();
        cashier1 = receptionist(b1);
        cashier2 = receptionist(b2);
    }

    private long shiftOf(long branch) {
        return shifts.computeIfAbsent(branch, b -> openShiftSql(b, b == b1 ? cashier1 : cashier2, false,
                LocalDate.parse("2005-03-15"), IN_PERIOD));
    }

    private long visitOf(long branch, long customer) {
        long pet = newPet(customer);
        return newVisit(branch, customer, pet, "MEDICAL", "WAITING", null, branch == b1 ? cashier1 : cashier2);
    }

    private long insertOrder(long branch, String source, String status, long amount, Instant pendingAt, Instant paidAt,
            Long paymentId, Instant cancelledAt, String cancelType, String cancelReason) {
        long customer = newCustomer();
        Long visit = source.equals("VISIT") ? visitOf(branch, customer) : null;
        long owner = branch == b1 ? cashier1 : cashier2;
        return jdbc.queryForObject("""
                INSERT INTO orders (code, source, customer_id, branch_id, visit_id, status, total_amount, created_by,
                                    pending_at, paid_at, payment_id, cancelled_at, cancel_type, cancel_reason)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, "DH-IT-" + UUID.randomUUID().toString().substring(0, 12), source, customer, branch,
                visit, status, amount, owner, ts(pendingAt), ts(paidAt), paymentId, ts(cancelledAt), cancelType,
                cancelReason);
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private long paidOrderOf(long branch, String source, long amount, Instant paidAt) {
        long owner = branch == b1 ? cashier1 : cashier2;
        long customer = newCustomer();
        long payment = paymentSql(branch, customer, shiftOf(branch), "CASH", amount, owner);
        jdbc.update("UPDATE payments SET paid_at = ? WHERE id = ?", ts(paidAt), payment);
        Long visit = source.equals("VISIT") ? visitOf(branch, customer) : null;
        return jdbc.queryForObject("""
                INSERT INTO orders (code, source, customer_id, branch_id, visit_id, status, total_amount, created_by,
                                    pending_at, paid_at, payment_id)
                VALUES (?, ?, ?, ?, ?, 'PAID', ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, "DH-IT-" + UUID.randomUUID().toString().substring(0, 12), source, customer, branch,
                visit, amount, owner, ts(paidAt), ts(paidAt), payment);
    }

    private void serviceLine(long orderId, long serviceId, long owner) {
        jdbc.update("""
                INSERT INTO order_lines (order_id, line_type, service_id, description, quantity, unit_price, line_total,
                                         added_by, owner_account_id)
                VALUES (?, 'SERVICE', ?, 'Dịch vụ IT', 1, 100000, 100000, ?, ?)""", orderId, serviceId, owner, owner);
    }

    /** Order VISIT hủy do khách không trả ({@code UNPAID}) của {@code branch}, hủy lúc {@code cancelledAt}. */
    private long unpaidOrderOf(long branch, long amount, String reason, Instant cancelledAt) {
        return insertOrder(branch, "VISIT", "CANCELLED", amount, IN_PERIOD, null, null, cancelledAt, "UNPAID", reason);
    }

    /** Order VISIT {@code PENDING} lúc {@code pendingAt} của {@code branch}, có {@code lines} dòng SERVICE {@code serviceId}. */
    private long pendingVisitOrderOf(long branch, Instant pendingAt, long serviceId, int lines) {
        long order = insertOrder(branch, "VISIT", "PENDING", lines * 100_000L, pendingAt, null, null, null, null, null);
        long owner = branch == b1 ? cashier1 : cashier2;
        for (int i = 0; i < lines; i++) {
            serviceLine(order, serviceId, owner);
        }
        return order;
    }

    @Test
    void revenueGroupsPaidOrdersByBranchAndSourceUsingTotalAmount() {
        paidOrderOf(b1, "VISIT", 100_000, IN_PERIOD);
        paidOrderOf(b1, "VISIT", 50_000, IN_PERIOD);
        paidOrderOf(b1, "RETAIL", 30_000, IN_PERIOD);
        insertOrder(b1, "RETAIL", "PENDING", 999, IN_PERIOD, null, null, null, null, null);
        paidOrderOf(b2, "RETAIL", 70_000, IN_PERIOD);

        assertThat(api.revenue(b1, FROM, TO)).containsExactly(
                new RevenueRow(b1, OrderSource.VISIT, 2, 150_000L),
                new RevenueRow(b1, OrderSource.RETAIL, 1, 30_000L));
        assertThat(api.revenue(null, FROM, TO)).contains(new RevenueRow(b2, OrderSource.RETAIL, 1, 70_000L));
    }

    /**
     * ADR-0164 E2 (BR-BC-02, ADR-0116 §3): Order ONLINE {@code PAID} (không có phiếu thu, {@code payment_id} NULL) vào doanh
     * thu theo {@code paid_at} với nguồn ONLINE, đúng {@code total_amount} = tiền hàng (phí vận chuyển không nằm trong
     * Order, D092); Order ONLINE chưa thanh toán không tính.
     */
    @Test
    void onlinePaidOrdersCountAsOnlineRevenueWithTheGoodsAmountOnly() {
        insertOrder(b1, "ONLINE", "PAID", 200_000, IN_PERIOD, IN_PERIOD, null, null, null, null);
        insertOrder(b1, "ONLINE", "PAID", 50_000, IN_PERIOD, IN_PERIOD, null, null, null, null);
        insertOrder(b1, "ONLINE", "PENDING", 999, IN_PERIOD, null, null, null, null, null);
        paidOrderOf(b1, "RETAIL", 30_000, IN_PERIOD);

        assertThat(api.revenue(b1, FROM, TO)).containsExactlyInAnyOrder(
                new RevenueRow(b1, OrderSource.RETAIL, 1, 30_000L),
                new RevenueRow(b1, OrderSource.ONLINE, 2, 250_000L));
    }

    /** ADR-0164 E2: đơn online bị khách hủy hoặc quá hạn thanh toán (ST10) không phải thất thu (chỉ {@code UNPAID}, BR-BH-05). */
    @Test
    void cancelledOnlineOrdersAreNotLostRevenue() {
        insertOrder(b1, "ONLINE", "CANCELLED", 10, IN_PERIOD, null, null, IN_PERIOD, "ONLINE_CUSTOMER", "Khách đổi ý");
        insertOrder(b1, "ONLINE", "CANCELLED", 20, IN_PERIOD, null, null, IN_PERIOD, "ONLINE_EXPIRED",
                "Quá hạn thanh toán");

        assertThat(api.lostRevenue(b1, FROM, TO)).isEmpty();
        assertThat(api.revenue(b1, FROM, TO)).isEmpty();
    }

    @Test
    void paidAtBoundaryIsHalfOpenInVietnamTime() {
        paidOrderOf(b1, "RETAIL", 1, Instant.parse("2005-03-31T16:59:59.999999Z"));   // 23:59:59.999999 VN 31/03
        paidOrderOf(b1, "RETAIL", 10, Instant.parse("2005-03-31T17:00:00Z"));          // 00:00 VN 01/04
        paidOrderOf(b1, "RETAIL", 100, Instant.parse("2005-02-28T17:00:00Z"));         // 00:00 VN 01/03

        assertThat(api.revenue(b1, FROM, TO)).containsExactly(new RevenueRow(b1, OrderSource.RETAIL, 2, 101L));
    }

    @Test
    void lostRevenueCountsOnlyUnpaidCancellations() {
        insertOrder(b1, "VISIT", "CANCELLED", 40_000, IN_PERIOD, null, null, IN_PERIOD, "UNPAID", "Khách bỏ về");
        insertOrder(b1, "VISIT", "CANCELLED", 1, null, null, null,
                IN_PERIOD, "VISIT_CANCELLED", "Hủy lượt");
        insertOrder(b1, "RETAIL", "CANCELLED", 2, null, null, null, IN_PERIOD, "RETAIL_UNCLOSED", "Bỏ giỏ");
        insertOrder(b1, "VISIT", "CANCELLED", 3, null, null, null, IN_PERIOD, "CHECKOUT_ABORTED", "Hủy phiên trả");
        insertOrder(b1, "VISIT", "CANCELLED", 4, IN_PERIOD, null, null, Instant.parse("2005-04-01T00:00:00Z"), "UNPAID",
                "Ngoài kỳ");

        assertThat(api.lostRevenue(b1, FROM, TO)).singleElement().satisfies((LostRevenueRow row) -> {
            assertThat(row.amount()).isEqualTo(40_000L);
            assertThat(row.reason()).isEqualTo("Khách bỏ về");
            assertThat(row.source()).isEqualTo(OrderSource.VISIT);
            assertThat(row.branchId()).isEqualTo(b1);
            assertThat(row.cancelledAt()).isEqualTo(IN_PERIOD);
        });
    }

    @Test
    void completedServicesCountsServiceLinesOfVisitOrdersByPendingAt() {
        long s1 = newService("MEDICAL", 100_000);
        long pending = insertOrder(b1, "VISIT", "PENDING", 200_000, IN_PERIOD, null, null, null, null, null);
        serviceLine(pending, s1, cashier1);
        serviceLine(pending, s1, cashier1);
        long unpaid = insertOrder(b1, "VISIT", "CANCELLED", 100_000, IN_PERIOD, null, null, IN_PERIOD, "UNPAID", "x");
        serviceLine(unpaid, s1, cashier1);
        long cancelledVisit = insertOrder(b1, "VISIT", "CANCELLED", 100_000, null, null, null, IN_PERIOD,
                "VISIT_CANCELLED", "x");
        serviceLine(cancelledVisit, s1, cashier1);
        long outside = insertOrder(b1, "VISIT", "PENDING", 100_000, Instant.parse("2005-04-02T00:00:00Z"), null, null,
                null, null, null);
        serviceLine(outside, s1, cashier1);

        assertThat(api.completedServiceCounts(b1, FROM, TO))
                .containsExactly(new ServiceCountRow(b1, ServiceGroup.MEDICAL, s1, 3));
    }

    @Test
    void cancelledAtBoundaryIsHalfOpenInVietnamTime() {
        long last = unpaidOrderOf(b1, 1, "Cuối kỳ", Instant.parse("2005-03-31T16:59:59.999999Z"));     // 23:59:59.999999 VN 31/03
        unpaidOrderOf(b1, 10, "Sau kỳ", Instant.parse("2005-03-31T17:00:00Z"));                         // 00:00 VN 01/04
        unpaidOrderOf(b1, 100, "Trước kỳ", Instant.parse("2005-02-28T16:59:59.999999Z"));               // 23:59:59.999999 VN 28/02
        long first = unpaidOrderOf(b1, 1_000, "Đầu kỳ", Instant.parse("2005-02-28T17:00:00Z"));         // 00:00 VN 01/03

        assertThat(api.lostRevenue(b1, FROM, TO))
                .extracting(LostRevenueRow::orderId, LostRevenueRow::amount, LostRevenueRow::reason,
                        LostRevenueRow::cancelledAt)
                .containsExactly(
                        tuple(first, 1_000L, "Đầu kỳ", Instant.parse("2005-02-28T17:00:00Z")),
                        tuple(last, 1L, "Cuối kỳ", Instant.parse("2005-03-31T16:59:59.999999Z")));
    }

    @Test
    void pendingAtBoundaryIsHalfOpenInVietnamTime() {
        long atStart = newService("MEDICAL", 100_000);
        long atEnd = newService("MEDICAL", 100_000);
        long beforeStart = newService("MEDICAL", 100_000);
        long afterEnd = newService("MEDICAL", 100_000);
        pendingVisitOrderOf(b1, Instant.parse("2005-02-28T17:00:00Z"), atStart, 1);                  // 00:00 VN 01/03
        pendingVisitOrderOf(b1, Instant.parse("2005-03-31T16:59:59.999999Z"), atEnd, 2);             // 23:59:59.999999 VN 31/03
        pendingVisitOrderOf(b1, Instant.parse("2005-02-28T16:59:59.999999Z"), beforeStart, 1);       // 23:59:59.999999 VN 28/02
        pendingVisitOrderOf(b1, Instant.parse("2005-03-31T17:00:00Z"), afterEnd, 1);                 // 00:00 VN 01/04

        assertThat(api.completedServiceCounts(b1, FROM, TO)).containsExactly(
                new ServiceCountRow(b1, ServiceGroup.MEDICAL, atStart, 1),
                new ServiceCountRow(b1, ServiceGroup.MEDICAL, atEnd, 2));
    }

    @Test
    void lostRevenueFiltersByBranchAndChainIncludesBoth() {
        long order1 = unpaidOrderOf(b1, 40_000, "Khách bỏ về b1", IN_PERIOD);
        long order2 = unpaidOrderOf(b2, 70_000, "Khách bỏ về b2", IN_PERIOD);

        assertThat(api.lostRevenue(b1, FROM, TO))
                .extracting(LostRevenueRow::orderId, LostRevenueRow::branchId, LostRevenueRow::amount,
                        LostRevenueRow::reason)
                .containsExactly(tuple(order1, b1, 40_000L, "Khách bỏ về b1"));
        assertThat(api.lostRevenue(b2, FROM, TO))
                .extracting(LostRevenueRow::orderId, LostRevenueRow::branchId, LostRevenueRow::amount,
                        LostRevenueRow::reason)
                .containsExactly(tuple(order2, b2, 70_000L, "Khách bỏ về b2"));
        assertThat(api.lostRevenue(null, FROM, TO))
                .filteredOn(row -> row.branchId() == b1 || row.branchId() == b2)
                .extracting(LostRevenueRow::orderId, LostRevenueRow::branchId, LostRevenueRow::amount,
                        LostRevenueRow::reason)
                .containsExactly(
                        tuple(order1, b1, 40_000L, "Khách bỏ về b1"),
                        tuple(order2, b2, 70_000L, "Khách bỏ về b2"));
    }

    @Test
    void completedServicesFiltersByBranchAndChainIncludesBoth() {
        long s1 = newService("MEDICAL", 100_000);
        long s2 = newService("GROOMING", 100_000);
        pendingVisitOrderOf(b1, IN_PERIOD, s1, 2);
        pendingVisitOrderOf(b2, IN_PERIOD, s1, 3);
        pendingVisitOrderOf(b2, IN_PERIOD, s2, 1);
        ServiceCountRow b1Medical = new ServiceCountRow(b1, ServiceGroup.MEDICAL, s1, 2);
        ServiceCountRow b2Medical = new ServiceCountRow(b2, ServiceGroup.MEDICAL, s1, 3);
        ServiceCountRow b2Grooming = new ServiceCountRow(b2, ServiceGroup.GROOMING, s2, 1);

        assertThat(api.completedServiceCounts(b1, FROM, TO)).containsExactly(b1Medical);
        assertThat(api.completedServiceCounts(b2, FROM, TO)).containsExactly(b2Medical, b2Grooming);
        assertThat(api.completedServiceCounts(null, FROM, TO))
                .filteredOn(row -> row.serviceId() == s1 || row.serviceId() == s2)
                .containsExactly(b1Medical, b2Medical, b2Grooming);
    }
}
