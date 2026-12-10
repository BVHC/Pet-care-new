package com.petcare.module.branch.dto;

import java.util.List;

/** branchlife-v1 #1 {@code ClosureImpact}. */
public record ClosureImpactResponse(
        int bookedAppointments,
        int activeBoardingStays,
        int openVisits,
        int openCashierShifts,
        int openOrders,
        int unfinishedOnlineOrders,
        int openCareTasks,
        int inTransitTransfers,
        int openStockCounts,
        int stockItemCount,
        int stockTotalQuantity,
        int activeStaff,
        List<String> suspendBlockers,
        List<String> closeBlockers) {
}

