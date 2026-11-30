package com.petcare.module.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.payment.api.PaymentTransactionApi;
import com.petcare.module.payment.repository.PaymentTransactionDao;

/** {@link PaymentTransactionApi} thật (task 125, docs/adr/0145): chạy trong transaction của shop, sau khóa đơn và Order. */
@Service
public class PaymentTransactionService implements PaymentTransactionApi {

    private final PaymentTransactionDao transactions;
    private final Clock clock;

    public PaymentTransactionService(PaymentTransactionDao transactions, Clock clock) {
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int cancelPendingForOnlineOrder(Long onlineOrderId) {
        require(onlineOrderId);
        return transactions.cancelPending(onlineOrderId, Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hasSucceededForOnlineOrder(Long onlineOrderId) {
        require(onlineOrderId);
        return transactions.existsSucceeded(onlineOrderId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hasPendingForOnlineOrder(Long onlineOrderId) {
        require(onlineOrderId);
        return transactions.existsPending(onlineOrderId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markSucceeded(String transactionCode, String gatewayTxnId, Instant paidAt) {
        if (transactionCode == null || paidAt == null) {
            throw new IllegalArgumentException("transactionCode và paidAt là bắt buộc");
        }
        int rows = transactions.markSucceeded(transactionCode, gatewayTxnId, paidAt.truncatedTo(ChronoUnit.MICROS));
        if (rows != 1) {
            throw new IllegalStateException("Giao dịch " + transactionCode + " không còn PENDING (trúng " + rows
                    + " dòng) dù đã đọc dưới khóa đơn");
        }
    }

    private static void require(Long onlineOrderId) {
        if (onlineOrderId == null) {
            throw new IllegalArgumentException("onlineOrderId is required");
        }
    }
}
